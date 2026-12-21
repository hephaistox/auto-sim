(ns auto-sim.engine.model-generators
  "test.check generators of coherent simulation models (#19), shared by the property tests of the engine.

  `gen-model-data` generates a model as data, so a failure is readable and shrinks; `->model` turns it into a model the
  engine executes. References are valid by construction: the resources and event types used are drawn among the
  generated ones. Every draw comes from test.check, so a seed replays the same model.

  The data of a model are:

  - `:resources` capacity and unqueueing policy of each resource, zero capacity included
  - `:priorities` the event types ordered by priority; the types absent of it are executed last
  - `:events` the initial events, trees described below; the trees are finite, so is the simulation
  - `:criterion` the stopping criterion, `[:iteration n]` or `[:bucket n]`

  An event is executed `:delay` after the one planning it (0 gives simultaneous events). It plans its `:children`, then:

  - `:capacity`, if any, is the resource to update and its new capacity
  - `:steps`, if any, is the life of a new entity: for each step, seize `:quantity` items of `:resource`, hold them for
    `:duration`, then dispose them. The entity is disposed after the last step."
  (:require
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.event-ordering          :as sim-ordering]
   [auto-sim.engine.event-queue             :as sim-queue]
   [auto-sim.engine.rc                      :as sim-rc]
   [auto-sim.engine.rc.preemption-policy    :refer [no-preemption]]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo lifo]]
   [auto-sim.engine.scheduler               :as sim-engine]
   [auto-sim.engine.stopping-criteria       :as sim-sc]
   [clojure.test.check.generators           :as gen]))

;; *********************************************
;; Generators
;; *********************************************

(def default-size
  "Small models; give bigger values to `gen-model-data` for long campaigns"
  {:max-resources 3
   :max-capacity 3
   :max-types 4
   :max-events 5
   :max-children 2
   :max-steps 3
   :max-delay 5
   :max-iteration 60
   :max-bucket 40})

(def ^:private consumption-priorities [:high :low])

(defn- gen-names
  "Between 1 and `n` names starting with `prefix`"
  [prefix n]
  (gen/fmap (fn [n] (mapv #(keyword (str prefix %)) (range n))) (gen/choose 1 n)))

(defn- gen-delay
  "Zero is favored to get simultaneous events"
  [max-delay]
  (gen/frequency [[1 (gen/return 0)] [2 (gen/choose 0 max-delay)]]))

(defn- gen-step
  [{:keys [max-delay max-capacity]} resource-names types]
  (gen/hash-map :resource (gen/elements resource-names)
                :quantity (gen/frequency [[3 (gen/return 1)]
                                          [1 (gen/choose 1 (max 1 max-capacity))]])
                :priority (gen/elements consumption-priorities)
                :duration (gen-delay max-delay)
                :type (gen/elements types)))

(defn- gen-event
  [{:keys [max-delay max-capacity max-steps max-children]
    :as size}
   resource-names
   types]
  (let [gen-event-of (fn [gen-children]
                       (gen/hash-map
                        :type (gen/elements types)
                        :delay (gen-delay max-delay)
                        :steps (gen/vector (gen-step size resource-names types) 0 max-steps)
                        :capacity (gen/frequency [[4 (gen/return nil)]
                                                  [1
                                                   (gen/tuple (gen/elements resource-names)
                                                              (gen/choose 0 max-capacity))]])
                        :children gen-children))]
    (gen/recursive-gen (fn [inner] (gen-event-of (gen/vector inner 0 max-children)))
                       (gen-event-of (gen/return [])))))

(defn gen-model-data
  "Generates the data of a model, `size` overrides `default-size`."
  ([] (gen-model-data {}))
  ([size]
   (let [{:keys [max-resources max-capacity max-types max-events max-iteration max-bucket]
          :as size}
         (merge default-size size)]
     (gen/let [resource-names (gen-names "r" max-resources)
               types (gen-names "t" max-types)
               resources (gen/vector (gen/hash-map :capacity (gen/choose 0 max-capacity)
                                                   :policy (gen/elements [:fifo :lifo]))
                                     (count resource-names))
               priorities (gen/shuffle types)
               nb-listed (gen/choose 0 (count types))
               events (gen/vector (gen-event size resource-names types) 0 max-events)
               criterion (gen/one-of [(gen/tuple (gen/return :iteration)
                                                 (gen/choose 0 max-iteration))
                                      (gen/tuple (gen/return :bucket) (gen/choose 0 max-bucket))])]
       {:resources (zipmap resource-names resources)
        :types types
        :priorities (vec (take nb-listed priorities))
        :events events
        :criterion criterion}))))

;; *********************************************
;; Model execution
;; *********************************************

(defn- plan
  "The simulation event executing `event`, planned at `bucket`"
  [bucket event]
  #::sim{:type (:type event)
         :bucket (+ bucket (:delay event))
         :phase :start
         :event event})

(defn- policy
  [event-return resource-name]
  (case (get-in event-return [::sim/state ::sim/resource resource-name :policy])
    :fifo fifo
    :lifo lifo))

(defn- next-step
  "Plans the seizing of the first step of `steps`, or the end of the entity. `schedule-fn` chooses the entity."
  [event-return event bucket schedule-fn steps]
  (schedule-fn event-return
               event
               bucket
               #::sim{:type (or (:type (first steps)) (::sim/type event))
                      :phase (if (seq steps) :seize :sink)
                      :steps steps}
               bucket))

(defn- start
  [event-return
   {::sim/keys [event]
    :as sim-event}
   bucket]
  (let [{:keys [children capacity steps]} event
        [resource-name new-capacity] capacity]
    (cond-> (update event-return
                    ::sim/future-events
                    #(reduce sim-queue/plan % (map (partial plan bucket) children)))
      capacity (sim-rc/update-capacity sim-event
                                       bucket
                                       resource-name
                                       new-capacity
                                       no-preemption
                                       (policy event-return resource-name))
      (seq steps) (-> (sim-entity/schedule-entity-every sim-event bucket ::product {:nb-seized 0})
                      (next-step sim-event bucket sim-entity/schedule-new-entity steps)))))

(defn- execute
  "Executes any event of a generated model, only its data decide what is done."
  [event-return
   {::sim/keys [phase steps]
    :as event}
   bucket]
  (let [[{:keys [resource quantity priority duration]} & rsteps] steps]
    (case phase
      :start (start event-return event bucket)
      :seize (sim-rc/seize event-return
                           event
                           bucket
                           resource
                           quantity
                           #::sim{:type (::sim/type event)
                                  :phase :hold
                                  :steps steps}
                           priority)
      :hold (-> event-return
                (update ::sim/state sim-entity/update event bucket update :nb-seized inc)
                (sim-entity/schedule event
                                     bucket
                                     #::sim{:type (::sim/type event)
                                            :phase :release
                                            :steps steps}
                                     (+ bucket duration)))
      :release (-> event-return
                   (sim-rc/dispose event
                                   bucket
                                   resource
                                   quantity
                                   (policy event-return resource)
                                   (sim-rc-consumption/compare-by-order consumption-priorities))
                   (next-step event bucket sim-entity/schedule (vec rsteps)))
      :sink (sim-entity/evt-sink event-return event bucket))))

(defn ->model
  "The model described by the data `model-data`, without its stopping criterion: the simulation being finite, it stops
  when there is no more future events."
  [{:keys [resources types priorities events]}]
  (reduce-kv (fn [model resource-name {:keys [capacity policy]}]
               (sim-rc/define-resource model
                                       nil
                                       nil
                                       resource-name
                                       {::sim/capacity capacity
                                        :policy policy}))
             (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter
                                                          (sim-ordering/fields ::sim/bucket)
                                                          (sim-ordering/types priorities))
                                                 :event-registry (zipmap types (repeat execute))}
                                          0
                                          {}
                                          (map #(plan 0 %) events))
             resources))

(defn add-criterion
  "Adds to `model` the stopping criterion of `model-data`"
  [model {:keys [criterion]}]
  (let [[kind arg] criterion]
    (case kind
      :iteration (sim-sc/stop-iteration model arg)
      :bucket (sim-sc/stop-bucket model arg))))

;; *********************************************
;; Helpers
;; *********************************************

(defn stopping-ids [snapshot] (mapv ::sim/id (::sim/stopping-criteria snapshot)))

(defn trajectory
  "The snapshots of the execution of `model`, event by event, from the one before the first event."
  [model]
  (loop [snapshot (sim-engine/run-iteration model 1)
         snapshots []]
    (let [snapshots (conj snapshots snapshot)]
      (if (= [::sim/iteration-stopping] (stopping-ids snapshot))
        (recur (sim-engine/run-iteration snapshot (inc (::sim/iteration snapshot))) snapshots)
        snapshots))))

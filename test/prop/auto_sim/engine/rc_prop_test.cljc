(ns auto-sim.engine.rc-prop-test
  "Property tests of the resources (REQ-RC-001, 002, 004, 005, 007 to 014; #22): any sequence of operations on a resource,
  then the resources of complete simulations.

  The unqueueing policy orders the waiting events only: a seizing that fits in the available items is served at once,
  even if others are waiting for a bigger quantity (REQ-RC-001)."
  (:require
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.model-generators        :as sim-gen]
   [auto-sim.engine.rc                      :as sut]
   [auto-sim.engine.rc.preemption-policy    :refer [no-preemption]]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo lifo]]
   [auto-sim.engine.scheduler               :as sim-engine]
   [clojure.test.check.clojure-test         :refer [defspec]]
   [clojure.test.check.generators           :as gen]
   [clojure.test.check.properties           :as prop]))

;; *********************************************
;; Generators
;; *********************************************

(def ^:private entities [:e1 :e2 :e3])

(def ^:private priorities [:high :low])

(def ^:private gen-seize
  (gen/tuple (gen/return :seize)
             (gen/elements entities)
             (gen/choose 1 4)
             (gen/elements priorities)))

(def ^:private gen-dispose
  (gen/tuple (gen/return :dispose) (gen/elements entities) (gen/choose 0 4)))

(def ^:private gen-capacity (gen/tuple (gen/return :capacity) (gen/choose 0 6)))

(def ^:private gen-scenario
  (gen/hash-map :capacity (gen/choose 0 6)
                :policy (gen/elements [:fifo :lifo])
                :operations
                (gen/vector (gen/frequency [[5 gen-seize] [4 gen-dispose] [1 gen-capacity]]) 0 30)))

(def ^:private gen-scenario-constant-capacity
  (gen/fmap (fn [scenario]
              (update scenario :operations (partial filterv #(not= :capacity (first %)))))
            gen-scenario))

;; *********************************************
;; Execution
;; *********************************************

(defn- operate
  "Applies an operation, its index `idx` is its date and the id of the event waiting for the resource."
  [event-return policy idx [kind arg quantity priority]]
  (let [policy-fn (case policy
                    :fifo fifo
                    :lifo lifo)
        event {::sim/entity-id arg}]
    (case kind
      :seize (sut/seize event-return event idx ::r quantity {:id idx} priority)
      :dispose (sut/dispose event-return
                            event
                            idx
                            ::r
                            quantity
                            policy-fn
                            (sim-rc-consumption/compare-by-order priorities))
      ;; The event updating the capacity has its own entity, not concerned by the resource
      :capacity (sut/update-capacity event-return
                                     {::sim/entity-id :operator}
                                     idx
                                     ::r
                                     arg
                                     no-preemption
                                     policy-fn))))

(defn- observe
  "What is to be known of the resource after an operation"
  [event-return]
  (let [{::sim/keys [capacity consumption queue]} (get-in event-return
                                                          [::sim/state ::sim/resource ::r])]
    {:capacity capacity
     :consumption consumption
     :consumed (sut/nb-consumed-resources event-return nil nil ::r)
     :available (sut/nb-available-resources event-return nil nil ::r)
     :queue (mapv (juxt (comp :id ::sim/event)
                        (comp ::sim/entity-id ::sim/event)
                        ::sim/consumption-quantity)
                  queue)
     :planned (mapv (juxt :id ::sim/entity-id ::sim/bucket) (::sim/future-events event-return))
     :errors (mapv ::sim/why (::sim/errors event-return))}))

(defn- observations
  "Observations before the first operation, then after each one"
  [{:keys [capacity policy operations renewable?]
    :or {renewable? true}}]
  (->> (map-indexed vector operations)
       (reductions (fn [event-return [idx operation]] (operate event-return policy idx operation))
                   (sut/define-resource {}
                                        nil
                                        nil
                                        ::r
                                        #::sim{:capacity capacity
                                               :renewable? renewable?}))
       (mapv observe)))

(defn- steps
  "For each operation: the operation, the observations before and after"
  [{:keys [operations]
    :as scenario}]
  (let [observed (observations scenario)] (map vector operations observed (rest observed))))

(defn- added [coll-key before after] (subvec (coll-key after) (count (coll-key before))))

;; *********************************************
;; Operations on a resource
;; *********************************************

(defspec consumed-and-available-are-the-capacity-test
         1000
         (prop/for-all [scenario gen-scenario]
                       (every? (fn [{:keys [capacity consumed available]}]
                                 (and (<= 0 available)
                                      ;; More is consumed than the capacity after a decrease only
                                      (= (max capacity consumed) (+ consumed available))))
                               (observations scenario))))

(defspec consumed-never-exceeds-a-constant-capacity-test
         1000
         (prop/for-all [scenario gen-scenario-constant-capacity]
                       (every? (fn [{:keys [capacity consumed]}]
                                 (and (= (:capacity scenario) capacity) (<= consumed capacity)))
                               (observations scenario))))

(defspec capacity-is-the-last-one-asked-test
         500
         (prop/for-all [scenario gen-scenario]
                       (= (reductions (fn [capacity [kind arg]]
                                        (if (= :capacity kind) arg capacity))
                                      (:capacity scenario)
                                      (:operations scenario))
                          (map :capacity (observations scenario)))))

(defspec a-non-renewable-resource-consumes-the-disposed-items-test
         1000
         (prop/for-all
          [scenario gen-scenario-constant-capacity]
          (every? (fn [[[kind _ quantity] before after]]
                    (let [disposed (if (and (= :dispose kind) (= (:errors before) (:errors after)))
                                     quantity
                                     0)]
                      (and (= (- (:capacity before) disposed) (:capacity after))
                           ;; Nothing is given back, so no waiting event is unqueued
                           (<= (:available after) (:available before))
                           (or (= :seize kind) (= (:planned before) (:planned after))))))
                  (steps (assoc scenario :renewable? false)))))

(defspec no-consumption-starts-beyond-the-capacity-test
         1000
         (prop/for-all [scenario gen-scenario]
                       (every? (fn [[_ before after]]
                                 (or (= (:planned before) (:planned after))
                                     (<= (:consumed after) (:capacity after))))
                               (steps scenario))))

(defspec no-request-is-lost-test
         1000
         (prop/for-all
          [scenario gen-scenario]
          (let [requests (keep-indexed (fn [idx [kind entity]] (when (= :seize kind) [idx entity]))
                                       (:operations scenario))]
            (every? (fn [[nb-operations {:keys [queue planned]}]]
                      (= (take-while (fn [[idx]] (< idx nb-operations)) requests)
                         ;; Each one is there once, with its own entity
                         (sort (map (fn [[idx entity]] [idx entity]) (concat queue planned)))))
                    (map-indexed vector (observations scenario))))))

(defspec each-planned-event-has-its-consumption-test
         1000
         (prop/for-all
          [scenario gen-scenario]
          (every?
           (fn [[idx [operation before after]]]
             (let [new-consumptions
                   (->> (apply dissoc (:consumption after) (keys (:consumption before)))
                        (sort-by key)
                        (mapv (comp (juxt ::sim/entity-id ::sim/consumption-quantity) val)))
                   quantity-of (fn [[id]]
                                 (let [[_ _ quantity] (nth (:operations scenario) id)] quantity))
                   planned (added :planned before after)]
               (and (= (mapv (juxt second quantity-of) planned) new-consumptions)
                    (every? (fn [[_ _ bucket]] (= idx bucket)) planned)
                    (or (= [] (added :errors before after)) (= :dispose (first operation))))))
           (map-indexed vector (steps scenario)))))

(defspec disposing-gives-back-the-items-of-the-entity-only-test
         1000
         (prop/for-all
          [scenario gen-scenario]
          (every? (fn [[[kind entity quantity] before after]]
                    (let [of-entity
                          (fn [consumption pred]
                            (into {} (filter #(pred entity (::sim/entity-id (val %)))) consumption))
                          total #(transduce (map ::sim/consumption-quantity) + 0 (vals %))
                          ;; Consumptions started by the unqueueing are left aside
                          remaining (select-keys (:consumption after) (keys (:consumption before)))
                          consumed-by-entity (total (of-entity (:consumption before) =))]
                      (cond
                        (not= :dispose kind) (= (:consumption before) remaining)
                        ;; More than what the entity has: an error, nothing is done
                        (< consumed-by-entity quantity)
                        (= (update before :errors conj :cant-dispose-quantity) after)
                        :else
                        (and (= (:errors before) (:errors after))
                             (= (of-entity (:consumption before) not=) (of-entity remaining not=))
                             (= (- consumed-by-entity quantity) (total (of-entity remaining =)))))))
                  (steps scenario))))

(defspec
 disposing-follows-the-priorities-test
 1000
 (prop/for-all
  [scenario gen-scenario]
  (every?
   (fn [[[kind entity] before after]]
     (or (not= :dispose kind)
         (let [quantities
               (->> (:consumption before)
                    (filter #(= entity (::sim/entity-id (val %))))
                    (sort-by (fn [[id {::sim/keys [priority]}]] [(if (= :high priority) 0 1) id]))
                    (map (fn [[id {::sim/keys [consumption-quantity]}]]
                           [consumption-quantity
                            (get-in after [:consumption id ::sim/consumption-quantity] 0)])))]
           ;; Emptied ones, then one partially disposed at most, then untouched ones
           (->> quantities
                (drop-while (fn [[_ after]] (zero? after)))
                rest
                (every? (fn [[before after]] (= before after)))))))
   (steps scenario))))

(defspec waiting-events-are-served-in-the-order-of-the-policy-test
         1000
         (prop/for-all [{:keys [policy]
                         :as scenario}
                        gen-scenario]
                       (every? (fn [[[kind] before after]]
                                 (or (= :seize kind)
                                     (let [served (map first (added :planned before after))
                                           n (count served)
                                           waiting (map first (:queue before))]
                                       (if (= :fifo policy)
                                         (and (= served (take n waiting))
                                              (= (drop n waiting) (map first (:queue after))))
                                         (and (= served (take n (reverse waiting)))
                                              (= (drop-last n waiting)
                                                 (map first (:queue after))))))))
                               (steps scenario))))

(defspec no-event-waits-for-nothing-test
         1000
         (prop/for-all [{:keys [policy]
                         :as scenario}
                        gen-scenario]
                       (every? (fn [{:keys [queue available]}]
                                 (let [[_ _ quantity]
                                       (if (= :fifo policy) (first queue) (peek queue))]
                                   (or (nil? quantity) (< available quantity))))
                               (observations scenario))))

(defspec unknown-resource-changes-nothing-but-the-errors-test
         500
         (prop/for-all [{:keys [capacity policy]}
                        gen-scenario
                        operation
                        (gen/one-of [gen-seize gen-dispose gen-capacity])]
                       (let [event-return
                             (sut/define-resource {} nil nil ::other {::sim/capacity capacity})
                             res (operate event-return policy 0 operation)]
                         (and (= event-return (dissoc res ::sim/errors))
                              (= [:resource-not-found] (mapv ::sim/why (::sim/errors res)))))))

(defspec
 malformed-operation-changes-nothing-but-the-errors-test
 500
 (prop/for-all
  [{:keys [operations]
    :as scenario}
   gen-scenario
   [operation why]
   (gen/one-of
    [(gen/tuple (gen/tuple (gen/return :seize)
                           (gen/elements entities)
                           (gen/elements [0 -1 -3 1.5])
                           (gen/return :high))
                (gen/return :consumption-quantity-wrong))
     (gen/tuple (gen/tuple (gen/return :seize) (gen/return nil) (gen/choose 1 4) (gen/return :high))
                (gen/return :event-miss-entity-id))
     (gen/tuple (gen/tuple (gen/return :dispose) (gen/elements entities) (gen/elements [-1 -3 1.5]))
                (gen/return :disposed-quantity-wrong))])]
  (let [observed (observations (update scenario :operations conj operation))]
    (= (update (nth observed (count operations)) :errors conj why) (peek observed)))))

;; *********************************************
;; Resources in a simulation
;; *********************************************

(defspec simulated-resources-are-never-overloaded-test
         300
         (prop/for-all
          [model-data (sim-gen/gen-model-data)]
          (->> (sim-gen/trajectory (sim-gen/->model model-data))
               (partition 2 1)
               (every?
                (fn [[before after]]
                  (every?
                   (fn [resource-name]
                     (let [consumed #(sut/nb-consumed-resources % nil nil resource-name)
                           capacity
                           (get-in after [::sim/state ::sim/resource resource-name ::sim/capacity])]
                       (or (<= (consumed after) capacity) (<= (consumed after) (consumed before)))))
                   (keys (:resources model-data))))))))

(defspec simulated-entities-end-disposed-or-waiting-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [{::sim/keys [state]} (sim-engine/continue (sim-gen/->model model-data))
                             resources (vals (::sim/resource state))
                             waiting (->> resources
                                          (mapcat ::sim/queue)
                                          (map (comp ::sim/entity-id ::sim/event)))]
                         (and (every? (comp empty? ::sim/consumption) resources)
                              (= (sort waiting)
                                 (->> (keys (::sim/entity state))
                                      (filter #(sim-entity/is-living? state {::sim/entity-id %}))
                                      sort))))))

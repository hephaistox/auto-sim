(ns auto-sim.engine.entity-prop-test
  "Property tests of the lifecycle of the entities (REQ-ENT-001 to 006, 008 to 010, 013, 014; #23, #80): any sequence of
  operations, valid or not, on a few entities."
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.discrete-event    :as sim-engine]
   [auto-sim.engine.entity            :as sut]
   [auto-sim.engine.event-ordering    :as sim-ordering]
   [auto-sim.engine.model-generators  :as sim-gen]
   [auto-sim.engine.stopping-criteria :as sim-sc]
   [clojure.test.check.clojure-test   :refer [defspec]]
   [clojure.test.check.generators     :as gen]
   [clojure.test.check.properties     :as prop]))

;; *********************************************
;; Generators
;; *********************************************

(def ^:private entities [:e1 :e2 :e3])

(def ^:private gen-operation
  "`:wait` is the time since the previous operation, `:data` the data to create or update the entity"
  (gen/hash-map :kind (gen/frequency [[3 (gen/return :create)]
                                      [4 (gen/return :update)]
                                      [1 (gen/return :failing-update)]
                                      [1 (gen/return :dispose)]
                                      [1 (gen/return :dispose-with-history)]])
                :entity-id (gen/elements entities)
                :wait (gen/choose 0 3)
                :data gen/nat))

(def ^:private gen-operations (gen/vector gen-operation 0 25))

;; *********************************************
;; Execution
;; *********************************************

(defn- operate
  [state bucket {:keys [kind entity-id data]}]
  (let [event {::sim/entity-id entity-id}]
    (case kind
      :create (sut/create state bucket :product entity-id [data])
      :update (sut/update state event bucket conj data)
      :failing-update
      (sut/update state event bucket (fn [& _] (throw (ex-info "Failing update" {}))))
      :dispose (sut/dispose state event bucket)
      :dispose-with-history (sut/dispose-with-history state event bucket))))

(defn- steps
  "For each operation: the operation, its date, the states before and after"
  [operations]
  (let [buckets (rest (reductions + 0 (map :wait operations)))
        states (reductions (fn [state [bucket operation]] (operate state bucket operation))
                           {}
                           (map vector buckets operations))]
    (map vector operations buckets states (rest states))))

(defn- entity [state {:keys [entity-id]}] (get-in state [::sim/entity entity-id]))

(defn- expected-error
  "The error expected for an operation on the entity `old-entity`, `nil` when the operation is valid"
  [{:keys [kind]} {::sim/keys [created disposed]}]
  (case kind
    :create (when created ::sim/already-created)
    :update (cond
              disposed ::sim/updating-a-disposed-entity
              (not created) ::sim/updating-a-not-created-entity)
    :failing-update ::sim/exception-during-update
    (:dispose :dispose-with-history) (cond
                                       (not created) ::sim/disposing-a-not-created-entity
                                       disposed ::sim/already-disposed)))

(defn- keep-valid
  "The valid operations only"
  [operations]
  (->> operations
       (reduce (fn [[acc state] operation]
                 (if (expected-error operation (entity state operation))
                   [acc state]
                   [(conj acc operation) (operate state 0 operation)]))
               [[] {}])
       first))

(defn- for-each-step
  "Is `(pred operation bucket old-entity new-entity)` true for each operation of these `kinds`?"
  [operations kinds pred]
  (every? (fn [[operation bucket before after]]
            (or (not (contains? kinds (:kind operation)))
                (pred operation bucket (entity before operation) (entity after operation))))
          (steps operations)))

;; *********************************************
;; Lifecycle
;; *********************************************

(defspec lifecycle-is-ordered-test
         1000
         (prop/for-all [operations gen-operations]
                       (every? (fn [[_ _ _ state]]
                                 (every?
                                  (fn [{::sim/keys [created living disposed errors]}]
                                    (if created
                                      (and (<= created living)
                                           (or (nil? disposed) (<= created disposed))
                                           ;; An update after the disposal is an error, but is applied
                                           (or (nil? disposed) (seq errors) (<= living disposed)))
                                      ;; Only failing updates so far
                                      (and (nil? living) (nil? disposed) (seq errors))))
                                  (vals (::sim/entity state))))
                               (steps operations))))

(defspec created-entities-are-living-or-disposed-for-ever-test
         1000
         (prop/for-all [operations gen-operations]
                       (every? (fn [[_ _ before after]]
                                 (every? (fn [entity-id]
                                           (let [event {::sim/entity-id entity-id}
                                                 created (sut/is-created? before event)
                                                 was-disposed? (some? (sut/is-disposed? before
                                                                                        event))
                                                 living? (some? (sut/is-living? after event))
                                                 disposed? (some? (sut/is-disposed? after event))]
                                             (or (nil? created)
                                                 (and (= created (sut/is-created? after event))
                                                      (not= living? disposed?)
                                                      (or disposed? (not was-disposed?))))))
                                         entities))
                               (steps operations))))

(defspec operations-change-their-entity-only-test
         500
         (prop/for-all [operations gen-operations]
                       (every? (fn [[{:keys [entity-id]} _ before after]]
                                 (= (dissoc (::sim/entity before {}) entity-id)
                                    (dissoc (::sim/entity after) entity-id)))
                               (steps operations))))

;; *********************************************
;; Anomalies
;; *********************************************

(defspec each-anomaly-adds-its-error-test
         1000
         (prop/for-all [operations gen-operations]
                       (every? (fn [[operation _ before after]]
                                 (let [errors #(mapv ::sim/why (::sim/errors (entity % operation)))
                                       error (expected-error operation (entity before operation))]
                                   (= (cond-> (errors before)
                                        error (conj error))
                                      (errors after))))
                               (steps operations))))

(defspec valid-operations-add-no-error-test
         1000
         (prop/for-all [operations (gen/fmap keep-valid gen-operations)]
                       (every? (fn [[_ _ _ state]] (empty? (sut/errors state)))
                               (steps operations))))

;; *********************************************
;; Operations
;; *********************************************

(defspec creating-twice-keeps-the-first-one-test
         1000
         (prop/for-all [operations gen-operations]
                       (for-each-step operations
                                      #{:create}
                                      (fn [{:keys [data]} bucket old-entity new-entity]
                                        (if (::sim/created old-entity)
                                          (= (dissoc old-entity ::sim/errors)
                                             (dissoc new-entity ::sim/errors))
                                          (= #::sim{:created bucket
                                                    :living bucket
                                                    :entity-state [data]}
                                             (dissoc new-entity ::sim/errors)))))))

(defspec update-is-always-applied-test
         1000
         (prop/for-all [operations gen-operations]
                       ;; Even if the entity is disposed or is not created: there is an error, but the update is done (#23)
                       (for-each-step operations
                                      #{:update}
                                      (fn [{:keys [data]} bucket old-entity new-entity]
                                        (= (-> old-entity
                                               (update ::sim/created #(or % bucket))
                                               (update ::sim/entity-state conj data)
                                               (assoc ::sim/living bucket)
                                               (dissoc ::sim/errors))
                                           (dissoc new-entity ::sim/errors))))))

(defspec failing-update-adds-an-error-only-test
         500
         (prop/for-all [operations gen-operations]
                       (for-each-step operations
                                      #{:failing-update}
                                      (fn [_ _ old-entity new-entity]
                                        (= (into {} (dissoc old-entity ::sim/errors))
                                           (dissoc new-entity ::sim/errors))))))

(defspec dispose-removes-the-data-unless-history-is-kept-test
         1000
         (prop/for-all [operations gen-operations]
                       (for-each-step operations
                                      #{:dispose :dispose-with-history}
                                      (fn [{:keys [kind]} bucket old-entity new-entity]
                                        (and (= bucket (::sim/disposed new-entity))
                                             (if (= :dispose kind)
                                               (not (contains? new-entity ::sim/entity-state))
                                               (= (find old-entity ::sim/entity-state)
                                                  (find new-entity ::sim/entity-state))))))))

(defspec sink-events-dispose-without-planning-test
         500
         (prop/for-all [operations gen-operations entity-id (gen/elements entities)]
                       (let [state (last (peek (into [[{}]] (steps operations))))
                             bucket (reduce + (map :wait operations))
                             event {::sim/entity-id entity-id}
                             event-return #::sim{:state state
                                                 :future-events [{::sim/type :other}]}]
                         (and
                          (= (update event-return ::sim/state sut/dispose event bucket)
                             (sut/evt-sink event-return event bucket))
                          (= (update event-return ::sim/state sut/dispose-with-history event bucket)
                             (sut/evt-sink-with-history event-return event bucket))))))

;; *********************************************
;; Creation of entities in a simulation
;; *********************************************

(defspec
 entities-are-created-regularly-test
 500
 (prop/for-all
  [bucket (gen/choose 0 10) nb-entities (gen/choose 1 10) waiting-time (gen/choose 0 5)]
  (let [model-data {:types [:create]
                    :priorities [:create]
                    :events []
                    :resources {}}
        model (-> (sim-gen/->model model-data)
                  (assoc ::sim/future-events
                         [(sut/create-entities-evt bucket nb-entities waiting-time :create)]
                         ::sim/event-registry
                         {:create
                          (fn [event-return event bucket]
                            (sut/schedule-entity-every event-return event bucket :product {}))}))
        {::sim/keys [state]} (sim-engine/continue model)]
    (= (into {} (map (fn [idx] [(inc idx) (+ bucket (* idx waiting-time))])) (range nb-entities))
       (update-vals (::sim/entity state) ::sim/created)))))

(defspec
 stop-entity-error-stops-after-the-first-error-test
 500
 (prop/for-all
  [operations gen-operations]
  (let [events (map-indexed (fn [i operation]
                              #::sim{:type :operate
                                     :bucket i
                                     :operation operation})
                            operations)
        model (sim-engine/initial-snapshot
               #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                      :event-registry
                      {:operate
                       (fn [event-return event bucket]
                         (update event-return ::sim/state operate bucket (::sim/operation event)))}}
               0
               {}
               events)
        free (sim-engine/continue model)
        nb-before-error (->> (sim-gen/trajectory model)
                             (take-while #(empty? (sut/errors (::sim/state %))))
                             count)
        stopped (sim-engine/continue (sim-sc/stop-entity-error model))
        last-event? (>= nb-before-error (count operations))]
    (and (= [::sim/no-future-events] (sim-gen/stopping-ids free))
         (= (set (keys (sut/errors (::sim/state free))))
            (set (::sim/entities-in-error (::sim/state free))))
         (if last-event?
           ;; No error, or an error in the last event: nothing is left to stop
           (= [::sim/no-future-events] (sim-gen/stopping-ids stopped))
           (and (= [::sim/entity-error] (sim-gen/stopping-ids stopped))
                (= nb-before-error (count (::sim/past-events stopped)))
                (= (sut/errors (::sim/state stopped))
                   (::sim/errors (first (::sim/stopping-criteria stopped))))))))))

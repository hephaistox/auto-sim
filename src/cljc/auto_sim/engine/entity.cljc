(ns auto-sim.engine.entity
  "An entity is a part of the model that lives in the `state` with its lifecycle managed.

  Entities created by `schedule-entity-every` are identified by a counter kept in the `state` (`::sim/last-entity-id`),
  so ids are the same from one execution to the other and on every platform (#63)."
  (:refer-clojure :exclude [update])
  (:require
   [auto-core.error             :as auto-error]
   [auto-sim                    :as-alias sim]
   [auto-sim.engine.anomalies   :as sim-anomalies]
   [auto-sim.engine.event-queue :as sim-queue]))

;; ********************************************************************************
;; Internals
;; ********************************************************************************

(defn- next-id
  "Returns `[entity-id state]`: the next entity id from the counter of `state`, and `state` with that counter updated."
  [state]
  (let [entity-id (inc (get state ::sim/last-entity-id 0))]
    [entity-id (assoc state ::sim/last-entity-id entity-id)]))

(defn create
  "Updates the `state` with a new entity added.

  - The creation event happens at `bucket` time,
  - The entity is one instance of `entity-name`,
  - The entity is called `entity-id`,
  - The entity contains `entity-data`

  An error is documented if this entity (same `entity-id`) is created already.

  Returns `state` updated."
  [state bucket entity-name entity-id entity-data]
  (->
    state
    (update-in
     [::sim/entity entity-id]
     (fn [entity]
       (if (some? (::sim/created entity))
         (clojure.core/update entity
                              ::sim/errors
                              (fnil conj [])
                              #::sim{:why ::sim/already-created
                                     :entity-id entity-id
                                     :entity-name entity-name
                                     :entity-state entity-data
                                     :bucket bucket})
         ;; The errors already documented, e.g. a failing update before the creation, are kept
         (assoc entity ::sim/created bucket ::sim/living bucket ::sim/entity-state entity-data))))))

(defn assign-event
  "Assign `entity-id` to `event`.

  It means that - during the event - the entity `entity-id` is acting."
  [entity-id event]
  (assoc event ::sim/entity-id entity-id))

(defn copy-entity-id
  "Copy `source-event`'s entity-id to `event`.

  Useful to create a new event for the same `entity-id`."
  [source-event event]
  (assoc event ::sim/entity-id (::sim/entity-id source-event)))

(defn errors
  "Returns `entity` stored in the `state` that has at least one error."
  [{::sim/keys [entity]
    :as _state}]
  (->> entity
       (mapv (fn [[entity-id entity]]
               (when-let [errors (get entity ::sim/errors)] [entity-id errors])))
       (filter (comp not empty? second))
       (into {})))

(defn entity-errors
  "Returns `errors` from current entity in `event`.

  Returns `nil` otherwise."
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (get-in state [::sim/entity entity-id ::sim/errors]))

(defn- update-error
  [entity-id old-entity f args bucket why]
  #::sim{:args args
         :bucket bucket
         :entity-id entity-id
         :function f
         :old-entity old-entity
         :why why})

(defn update
  "In the context of `state`, `event` and `bucket`.

  Returns `state` updated with entity `entity-id` updated with `(apply f entity args)` where entity is the entity with `entity-id`.

  An entity error will be logged if:
  - An exception is raised during `f` execution. 
  - `::sim/updating-a-disposed-entity` - the `event`'s entity is disposed already
  - `::sim/updating-a-not-created-entity` - the `event`'s entity does not exist already"
  [state event bucket f & args]
  (let [{::sim/keys [entity-id]} event]
    (auto-error/try-all
     (update-in
      state
      [::sim/entity entity-id]
      (fn [old-entity]
        (let [updated-entity (-> old-entity
                                 (assoc ::sim/living bucket)
                                 (clojure.core/update ::sim/entity-state (partial apply f) args))]
          (cond
            (::sim/disposed old-entity)
            (clojure.core/update
             updated-entity
             ::sim/errors
             (fnil conj [])
             (update-error entity-id old-entity f args bucket ::sim/updating-a-disposed-entity))
            (not (::sim/created old-entity))
            (-> updated-entity
                (assoc ::sim/created bucket)
                (clojure.core/update ::sim/errors
                                     (fnil conj [])
                                     (update-error entity-id
                                                   old-entity
                                                   f
                                                   args
                                                   bucket
                                                   ::sim/updating-a-not-created-entity)))
            :else updated-entity))))
     (fn [e]
       (-> state
           (update-in [::sim/entity entity-id ::sim/errors]
                      (fnil conj [])
                      #::sim{:args args
                             :bucket bucket
                             :entity-id entity-id
                             :exception e
                             :function f
                             :old-entity (get-in state [::sim/entity entity-id])
                             :why ::sim/exception-during-update}))))))

(defn state
  "Returns the `state` value of the entity called `entity-id`."
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (get-in state [::sim/entity entity-id ::sim/entity-state]))

(defn- dispose*
  [state bucket event dissoc-state?]
  (let [{::sim/keys [entity-id]} event]
    (-> state
        (update-in [::sim/entity entity-id]
                   (fn [old-entity]
                     (let [updated-entity (cond-> old-entity
                                            true (assoc ::sim/disposed bucket)
                                            dissoc-state? (dissoc ::sim/entity-state))]
                       (cond
                         (nil? (::sim/created old-entity))
                         (-> updated-entity
                             (assoc ::sim/created bucket)
                             (assoc ::sim/living bucket)
                             (clojure.core/update ::sim/errors
                                                  (fnil conj [])
                                                  #::sim{:bucket bucket
                                                         :entity-id entity-id
                                                         :old-entity old-entity
                                                         :why
                                                         ::sim/disposing-a-not-created-entity}))
                         (some? (::sim/disposed old-entity))
                         (-> updated-entity
                             (clojure.core/update ::sim/errors
                                                  (fnil conj [])
                                                  #::sim{:bucket bucket
                                                         :entity-id entity-id
                                                         :old-entity old-entity
                                                         :why ::sim/already-disposed}))
                         :else updated-entity)))))))

(defn dispose
  "Disposing the `event`'s entity, its lifecycle will mark `::sim/disposed` at the current `bucket`.

  An entity error will be logged if:
  - `::sim/already-disposed` : the `event`'s entity is disposed already
  - `::sim/disposing-a-not-created-entity`: the `event`'s entity does not exist"
  [state event bucket]
  (dispose* state bucket event true))

(defn dispose-with-history
  "Disposing the `event` entity, its lifecycle will mark `::sim/disposed` at the current `bucket`.

  History is kept, so `::sim/entity-state` is not removed.

  An entity error will be logged if:
  - `::sim/already-disposed` : the `event`'s entity is disposed already
  - `::sim/disposing-a-not-created-entity`: the `event`'s entity does not exist"
  [state event bucket]
  (dispose* state bucket event false))

(defn lifecycle-status
  "The lifecycle has three possible fields `::sim/created`, `::sim/living` or `::sim/disposed` depending on the position of the entity in its lifecycle."
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (-> state
      (get-in [::sim/entity entity-id])
      (select-keys [::sim/created ::sim/living ::sim/disposed])))

(defn is-created?
  "Is the entity called `:entity-id` living?"
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (-> state
      (get-in [::sim/entity entity-id])
      ::sim/created))

(defn is-living?
  "Is the entity called `:entity-id` living?"
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (let [{::sim/keys [living disposed]} (get-in state [::sim/entity entity-id])]
    (when (and living (not disposed)) living)))

(defn is-disposed?
  "Is the entity called `:entity-id` disposed?"
  [state
   {::sim/keys [entity-id]
    :as _event}]
  (-> state
      (get-in [::sim/entity entity-id])
      ::sim/disposed))

(defn create-entities-evt
  "Event to create `n` entities separated with `waiting-time` buckets.

  Returns `nil` and logs a warning when one of these numbers is not an integer, or is negative."
  [bucket n waiting-time type]
  (when (sim-anomalies/none? (sim-anomalies/periodic-creation bucket n waiting-time)
                             `create-entities-evt)
    {::sim/type type
     ::sim/bucket bucket
     ::sim/waiting-time waiting-time
     ::sim/nb-entity 0
     ::sim/max-nb-entity n}))

;; ********************************************************************************
;; Public API
;; ********************************************************************************

;; Schedule events
;; ********************************************************************************

(defn schedule-entity-every
  "Schedule an entity creation of entities `entity-name` every `waiting-time` buckets.

  The event is created only `max-nb-entity` times.

  Returns an event-return with:
  * `::sim/entity-id` 
  * `::sim/state` with a new entity created named `entity-name`
  * `::sim/future-events` with events to create next entities in `waiting-time` buckets"
  [event-return event bucket entity-name entity-data]
  (let [{::sim/keys [state future-events]} event-return
        [entity-id state-with-id] (next-id state)
        {::sim/keys [nb-entity max-nb-entity waiting-time]
         :or {nb-entity 0
              max-nb-entity 1}}
        event]
    (if (< nb-entity max-nb-entity)
      (let [nb-entity (inc nb-entity)]
        (assoc event-return
               ::sim/entity-id entity-id
               ::sim/state (create state-with-id bucket entity-name entity-id entity-data)
               ::sim/future-events (cond-> future-events
                                     (< nb-entity max-nb-entity)
                                     (sim-queue/plan (assoc event
                                                            ::sim/bucket (+ bucket waiting-time)
                                                            ::sim/nb-entity nb-entity)))))
      event-return)))

(defn- schedule*
  "In the context of `event-return`, `event` and `bucket`. Schedule the `new-event` at `new-bucket` time. The entity `entity-id` is there.

  Returns an updated `event-return` with this event scheduled. Errors describes potential errors:
  - `new-bucket-missing` if no bucket time is set
  - `entity-id` if no id is set"
  [event-return _event _bucket new-event entity-id new-bucket]
  (cond
    (nil? new-bucket) (clojure.core/update event-return
                                           ::sim/errors
                                           (fnil conj [])
                                           #::sim{:why :new-bucket-missing
                                                  :entity-id entity-id
                                                  :event-return event-return})
    (nil? entity-id) (clojure.core/update event-return
                                          ::sim/errors
                                          (fnil conj [])
                                          #::sim{:why :no-entity-id-to-pick
                                                 :entity-id entity-id
                                                 :event-return event-return})
    :else (let [scheduled-event (-> new-event
                                    (assoc ::sim/entity-id entity-id ::sim/bucket new-bucket))]
            (-> event-return
                (clojure.core/update ::sim/future-events sim-queue/plan scheduled-event)))))

(defn schedule-new-entity
  "In the context of `event-return`, `event` and `bucket`,
  schedule the `new-event` at `new-bucket` time. This event will concern a newly created entity `entity-id` as defined in the `event-return`.

  Returns an updated `event-return` with this event scheduled. Errors describes potential errors:
  - `new-bucket-missing` if no bucket time is set
  - `entity-id` if no id is set"
  [event-return event bucket new-event new-bucket]
  (let [event-id (::sim/entity-id event-return)]
    (schedule* event-return event bucket new-event event-id new-bucket)))

(defn schedule
  "In the context of `event-return`, `event` and `bucket`,
  schedule the `new-event` at `new-bucket` time. This event will concern the entity of `event`.

  Returns an updated `event-return` with this event scheduled. Errors describes potential errors:
  - `new-bucket-missing` if no bucket time is set
  - `entity-id` if no id is set"
  [event-return event bucket new-event new-bucket]
  (schedule* event-return event bucket new-event (::sim/entity-id event) new-bucket))

(defn schedule-events
  "In the context of `event-return`, `event` and `bucket`,
  schedule all `new-events` at `new-bucket` time. This event will concern the entity of `event`.

  Returns an updated `event-return` with this event scheduled. Errors describes potential errors:
  - `new-bucket-missing` if no bucket time is set
  - `entity-id` if no id is set"
  [event-return event bucket new-events new-bucket]
  (reduce #(schedule* %1 event bucket %2 (::sim/entity-id event) new-bucket)
          event-return
          new-events))

;; Events
;; ********************************************************************************

(defn evt-sink
  "Dispose the `entity` in the `event`, its data are removed, see [[evt-sink-with-history]] to keep them.

  Returns an updated `event-return`."
  [event-return event bucket]
  (clojure.core/update event-return ::sim/state dispose event bucket))

(defn evt-sink-with-history
  "Dispose the `entity` in the `event`, its data are kept.

  Returns an updated `event-return`."
  [event-return event bucket]
  (clojure.core/update event-return ::sim/state dispose-with-history event bucket))

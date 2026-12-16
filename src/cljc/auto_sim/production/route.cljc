(ns auto-sim.production.route
  "Executes routes: a predefined list of operations that entities will proceed. Routes are described and drawn by
  `auto-sim.production.routings` (decision D-39).

  `routes` is based on entity to store the route to execute. It contains:
  * `route-id`
  * `route` the rest of route elements to be executed.
  * `current-operation` the operation currently executed"
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.entity         :as sim-entity]
   [auto-sim.production.operations :as sim-operations]))

(def fixed-sequence
  "Implementation of the port « possible operations » for a fixed sequence (D-46): the only possible operation is the
  first of the remaining `::sim/route`; starting it makes it the current operation and removes it from the route; its
  end changes nothing, the next one being already possible."
  (reify
   sim-operations/PossibleOperations
     (possible [_ entity-state] (vec (take 1 (::sim/route entity-state))))
     (started [_ entity-state operation]
       (assoc entity-state
              ::sim/route (vec (rest (::sim/route entity-state)))
              ::sim/current-operation operation))
     (ended [_ entity-state _operation] entity-state)))

(defn entity-data
  "Returns the data to initialize an entity that will execute the route `route-id`, made of `operations`, typically
  drawn by `auto-sim.production.routings/draw`."
  [route-id operations]
  #::sim{:route-id route-id
         :route (vec operations)})
(defn get-route
  "Returns the `route` for the current entity.

  Returns `nil` if none."
  [event-return event _]
  (when (seq (sim-operations/possible-operations event-return event fixed-sequence))
    (::sim/route (sim-entity/state (::sim/state event-return) event))))

(defn next-op
  "Update the entity data to the next operation in the `route`.
  * `current-operation` is moved to the next one.
  * `route` has the next one removed.

  Returns `event-return` with `route` updated in the entity"
  [event-return event bucket route]
  (sim-operations/start-operation event-return event bucket fixed-sequence (first route)))

(defn current-operation
  "Returns the `current-operation` of the current entity - as defined in the `event`."
  [event-return event _bucket]
  (let [{::sim/keys [state]} event-return]
    (-> (sim-entity/state state event)
        ::sim/current-operation)))

(defn add-current-operation
  "Adds the `current-operation` to `new-event"
  [event-return event _bucket new-event]
  (let [{::sim/keys [state]} event-return]
    (merge new-event
           (select-keys (sim-entity/state state event) [::sim/route-id ::sim/current-operation]))))

(defn schedule
  "In the context of `event-return`, `event` and `bucket`, schedules the execution of `new-event` at `new-bucket`, with the same entity and current operation than `event`.

  Returns `event-return` with `future-events` updated."
  [event-return event bucket new-event new-bucket]
  (let [new-event (add-current-operation event-return event bucket new-event)]
    (sim-entity/schedule event-return event bucket new-event new-bucket)))

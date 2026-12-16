(ns auto-sim.production.route
  "Routes are a predefined list of operations that entities will proceed.

  `routes` is based on entity to store the route to execute. It contains:
  * `route-id`
  * `route` the rest of route elements to be executed.
  * `current-operation` the operation currently executed"
  (:require
   [auto-sim               :as-alias sim]
   [auto-sim.engine.entity :as sim-entity]))

(defn entity-data
  "Returns the data to initialize an entity that will execute routes."
  [routes route-id]
  (let [route (get routes route-id)]
    #::sim{:route-id route-id
           :route route}))
(defn get-route
  "Returns the `route` for the current entity.

  Returns `nil` if none."
  [event-return event _]
  (let [{::sim/keys [state]} event-return
        route (->> (sim-entity/state state event)
                   ::sim/route)]
    (when-not (empty? route) route)))

(defn next-op
  "Update the entity data to the next operation in the `route`.
  * `current-operation` is moved to the next one.
  * `route` has the next one removed.

  Returns `event-return` with `route` updated in the entity"
  [event-return event bucket route]
  (let [{::sim/keys [state]} event-return
        [current-operation rroute] ((juxt first (comp vec rest)) route)]
    (-> event-return
        (assoc ::sim/state
               (sim-entity/update state
                                  event
                                  bucket
                                  assoc
                                  ::sim/route rroute
                                  ::sim/current-operation current-operation)))))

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

(defn machines
  [model-data]
  (->> (::sim/routes model-data)
       (mapcat second)
       (map :m)
       distinct))

(ns auto-sim.production.operations
  "Port « possible operations » (decision D-46): the model asks which operations an entity may start now, without
  the engine nor this port knowing how operations are described.

  An implementation of `PossibleOperations` reads and updates the data of an entity (its `entity-state`):
  * a fixed sequence of operations (`auto-sim.production.route/fixed-sequence`), where one operation is possible at a
    time,
  * or another family of problems (open shop, alternative routes, precedence graph), where several may be.

  The port does not choose between several possible operations: the choice belongs to the decision (priority rule,
  optimisation), plugged in by the model.

  The current operation of an entity is stored under `::sim/current-operation`."
  (:require
   [auto-sim               :as-alias sim]
   [auto-sim.engine.entity :as sim-entity]))

(defprotocol PossibleOperations
  (possible [this entity-state]
   "Operations the entity may start now, in a stable order; empty when the entity has nothing left to do.")
  (started [this entity-state operation]
   "Returns `entity-state` once `operation`, one of the possible ones, is started: it is the current operation and is
  not possible anymore.")
  (ended [this entity-state operation]
   "Returns `entity-state` once `operation` is ended, e.g. to make possible the operations that were waiting for it."))

(defn possible-operations
  "Operations the entity of `event` may start now, according to `port`."
  [event-return event port]
  (possible port (sim-entity/state (::sim/state event-return) event)))

(defn start-operation
  "Starts `operation` for the entity of `event`, according to `port`.

  Returns `event-return` with the entity data updated."
  [event-return event bucket port operation]
  (update event-return ::sim/state sim-entity/update event bucket #(started port % operation)))

(defn end-operation
  "Notifies `port` that `operation` of the entity of `event` is ended.

  Returns `event-return` with the entity data updated."
  [event-return event bucket port operation]
  (update event-return ::sim/state sim-entity/update event bucket #(ended port % operation)))

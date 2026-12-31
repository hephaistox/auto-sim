(ns auto-sim.engine.scheduler
  "The simulation engine is a `scheduler` working with a `model` describing the problem to solve.

  The `initial-snapshot` function updates the model with a snapshot to start with.
  Then, `continue` allows to execute this `model`. It is starting with a snapshot that can be coming from an `initial-snapshot` or another `continue` execution.

  An event execution is a function `(f event-return event bucket)`:

  - `event-return` is a map with `::sim/state`, the state before the execution, `::sim/future-events`, the
    queue of the future events without the current one, to read and change with `auto-sim.engine.event-queue`, and
    `::sim/prng`, the generator of the simulation, see `initial-snapshot`
  - `event` is the current event to execute
  - `bucket` is the date of that event


  Some `stopping-definition` are built-in:

  - `::sim/missing-sorter` when a user forget to set a valid `sorter`
  - `::sim/causality-broken` when an event try to execute in the past
  - `::sim/execution-not-found` when no execution found for this `event-type`
  - `::sim/failed-event-execution` when an exception is raised during event-execution, or when the event has no date
  - `::sim/no-future-events` when simulation stops due to lack of future-events
  - `::sim/error-happens` when an event execution has returned an error

  Events return a map with
     - `::sim/errors` if an error occur. This will generate `::sim/error-happens`. The documentation of that error is the responsability of the event designer.
     - `::sim/future-events` with the updated future-events
     - `::sim/state` with the updated state
     - `::sim/stopping-criteria` if a stopping criteria is met
  
  Each event entering the queue gets a sequence number `::sim/seq`; the sorter uses it last, so simultaneous events run
  in the order they were queued (#63). The queue is never sorted again (`auto-sim.engine.event-queue`, #8). An executed
  event always advances the current bucket to its own, even when it returns errors or a stopping criteria (#63). Each
  `continue`
  starts with no stopping cause; `run-to` and `run-iteration` leave no stopping criterion behind them.

  Specification: `specs/auto_sim.sysreq` (REQ-SIM-*)."
  (:require
   [auto-core.error                   :as auto-error]
   [auto-core.log                     :as core-log]
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.anomalies         :as sim-anomalies]
   [auto-sim.engine.event-queue       :as sim-queue]
   [auto-sim.engine.stopping-criteria :as sim-sc]))

;; ********************************************************************************
;; Private API
;; ********************************************************************************

(defn run-snapshot
  [model sorter stopping-definition event-registry]
  (let [{::sim/keys [bucket future-events iteration state past-events prng]} model]
    (loop [queue (sim-queue/queue sorter future-events)
           bucket bucket
           iteration-offset 0
           state state
           past-events past-events]
      (let [current-event (sim-queue/next-event queue)
            on-previous-model (fn [stopping-criteria]
                                (-> model
                                    (assoc ::sim/bucket bucket
                                           ::sim/state state
                                           ::sim/iteration (+ iteration-offset iteration)
                                           ::sim/past-events past-events
                                           ::sim/future-events queue)
                                    (update ::sim/stopping-criteria concat stopping-criteria)))
            on-next-event (fn [stopping-criteria]
                            (assoc (on-previous-model stopping-criteria)
                                   ::sim/past-events (conj past-events current-event)
                                   ::sim/future-events (sim-queue/without-next queue)))
            stopping-criteria (and stopping-definition
                                   (sim-sc/eval stopping-definition (on-previous-model nil)))]
        (cond
          (nil? current-event) (-> [#::sim{:id ::sim/no-future-events
                                           :doc ["No more future events to execute"]}]
                                   on-previous-model)
          (seq stopping-criteria) (on-previous-model stopping-criteria)
          :else
          (let [{event-bucket ::sim/bucket
                 event-type ::sim/type}
                current-event
                event-execution (get event-registry event-type)]
            (cond
              (not (fn? event-execution))
              (let
                [cause
                 #::sim{:id ::sim/execution-not-found
                        :doc
                        ["Event has an unknown event type `%s` (event is `%s`, possible values are `%s`)"
                         event-type
                         current-event
                         (vec (keys event-registry))]
                        :event current-event
                        :possible-types (vec (keys event-registry))
                        :not-found-type (::sim/type current-event)}]
                ;; A configuration error discovered during the execution (#61)
                (core-log/warn-data cause "event type not found in the event registry")
                (on-next-event [cause]))
              ;; Compared to the current date, it would raise on the JVM but not in JavaScript
              (nil? event-bucket)
              (-> (on-next-event [#::sim{:id ::sim/failed-event-execution
                                         :doc ["Event has no date (event is `%s`)" current-event]
                                         :current-event current-event}])
                  (update ::sim/iteration inc))
              (< event-bucket bucket)
              (on-next-event
               [#::sim{:id ::sim/causality-broken
                       :doc
                       ["Internal error - causality-broken: bucket is %d, next-event bucket is %d (event is `%s`)"
                        bucket
                        event-bucket
                        current-event]
                       :current-bucket bucket
                       :event-bucket event-bucket}])
              :else
              (let [iteration-offset (inc iteration-offset)
                    rfuture-events (sim-queue/without-next queue)
                    event-return
                    (auto-error/try-all
                     (sim-queue/returned (event-execution (if (some? prng)
                                                            #::sim{:state state
                                                                   :future-events rfuture-events
                                                                   :prng prng}
                                                            #::sim{:state state
                                                                   :future-events rfuture-events})
                                                          current-event
                                                          event-bucket)
                                         rfuture-events)
                     (fn [e]
                       #::sim{:state state
                              :future-events rfuture-events
                              :stopping-criteria
                              [#::sim{:id ::sim/failed-event-execution
                                      :doc ["Internal error - failed execution of event"]
                                      :current-event current-event
                                      :exception e}]}))
                    {new-future-events ::sim/future-events
                     new-state ::sim/state
                     new-stopping-criteria ::sim/stopping-criteria
                     new-errors ::sim/errors}
                    event-return
                    stop (fn [stopping-criteria]
                           ;; #63: an executed event always advances the current bucket
                           (-> model
                               (assoc ::sim/bucket event-bucket
                                      ::sim/state new-state
                                      ::sim/iteration (+ iteration-offset iteration)
                                      ::sim/past-events (conj past-events current-event)
                                      ::sim/future-events new-future-events)
                               (update ::sim/stopping-criteria concat stopping-criteria)))
                    errors-doc (when new-errors
                                 [#::sim{:id ::sim/error-happens
                                         :doc
                                         ["Errors has been documented during event execution: %s"
                                          new-errors]
                                         :current-event current-event
                                         :errors new-errors}])]
                (if (or new-stopping-criteria new-errors)
                  ;; #63: errors are kept along with the stopping criteria
                  (stop (concat new-stopping-criteria errors-doc))
                  (recur new-future-events
                         event-bucket
                         iteration-offset
                         new-state
                         (conj past-events current-event)))))))))))

(defn- continue*
  "Prepare run-snapshot execution: the stopping causes of a previous run are cleared."
  [model]
  (let [{::sim/keys [event-registry sorter stopping-definition]} model
        model (-> model
                  (update ::sim/iteration (fnil identity 0))
                  (assoc ::sim/stopping-criteria []))]
    (cond
      (not (fn? sorter)) (-> model
                             (update ::sim/stopping-criteria
                                     conj
                                     #::sim{:id ::sim/missing-sorter
                                            :doc ["Event sorter is not defined"]}))
      :else (run-snapshot model sorter stopping-definition event-registry))))

;; ********************************************************************************
;; Public API
;; ********************************************************************************

(defn initial-snapshot
  "Returns the initial snapshot for a scheduler.

  It is initialiazed with `future-events` (will be turned into a vec to maintain proper order) and `state`.

  Starts at `iteration` `1` and date `bucket`, with no `past-events`.

  A model whose events draw gives its generator, `::sim/prng`, built from a seed by `auto-sim.alea/prng`, one per model:
  kept in the snapshot, beside the state, it is given to each event in its `event-return`.

  The generator is used as it is and advances at each draw, so running the same snapshot twice does not draw the same
  values. To simulate again, build the model again from its seed; to run again from a former snapshot, see
  `auto-sim.engine.pilot`:

  ```clojure
  (run-to snapshot 2)                                  ;; draws 49 12 67
  (run-to snapshot 2)                                  ;; draws 23 28 70, the generator has advanced
  (-> (pilot/start snapshot) (pilot/advance-to-bucket 2) pilot/rewind (pilot/advance-to-bucket 2)) ;; the same draws before and after `rewind`
  ```

  Returns `nil` and logs a warning naming each wrong parameter: a date which is not an integer, a state which is not a
  map or holds a wrong resource, future events which are not a vector of maps. To check the whole model, see
  `auto-sim.engine.anomalies/model`."
  [model bucket state future-events]
  (when (sim-anomalies/none? (sim-anomalies/snapshot bucket state future-events) `initial-snapshot)
    (assoc model
           ::sim/bucket bucket
           ::sim/future-events (vec future-events)
           ::sim/iteration 1
           ::sim/state (if (empty? state) {} state)
           ::sim/past-events [])))

(defn continue
  "Continue execution of model, starts with `snapshot`.

  The scheduler executes the `model` until a `stopping-criteria` is met.

  Model should contain:

  - `#::sim/sorter` the comparator of events returned by `auto-sim.engine.event-ordering/sorter`
  - `#::sim/event-registry` a map associating the `::sim/type` to a function: `(f event-return event bucket)`

  Note that users can enrich its execution by:

  - `model` with augmented registries entry in `model`.
  - supplementary middlewares and stopping criteria that don't affect the model

  Note that particular attention has been paid to leverage model's preparation, e.g. stopping-criteria and middlewares aren't translated again, just their `scheduler` version is.

  Returns last snapshot and the `stopping-criteria`. Its `::sim/future-events` are a queue, see
  `auto-sim.engine.event-queue/events` to read them. `nil` for a `nil` model, which a constructor has refused to build
  (#61)."
  [model]
  (some-> model
          continue*
          (update ::sim/past-events vec)
          (update ::sim/stopping-criteria vec)))

(defn clear-stopping-definition
  "Clear existing stopping definition"
  [model]
  (dissoc model ::sim/stopping-definition))

(defn run
  "Starts a model execution; `nil` for a `nil` model, as [[continue]]."
  [{::sim/keys [bucket iteration future-events state past-events]
    :as model}]
  (when (some? model)
    (cond-> model
      (nil? bucket) (assoc ::sim/bucket 0)
      (nil? future-events) (assoc ::sim/future-events [])
      (nil? iteration) (assoc ::sim/iteration 1)
      (nil? state) (assoc ::sim/state {})
      (nil? past-events) (assoc ::sim/past-events [])
      :else continue)))

(defn- pause
  "The stopping definition `sd`, its causes marked `::sim/pause`: a stop asked by who runs the simulation, not the end
  of the simulation."
  [sd]
  (fn [snapshot]
    (some-> (sd snapshot)
            (assoc ::sim/pause true))))

(defn- with-temporary-stop
  "Continues `model` with the stopping definition added by `add-stop`, then gives back its own stopping definition:
  the temporary criterion is not left in the returned snapshot (#63). Its cause is marked `::sim/pause`, so it is told
  apart from the same criterion declared by the model, which ends the simulation."
  [model add-stop]
  (let [stopping-definition (::sim/stopping-definition model)]
    (when-let [snapshot (some-> (add-stop model)
                                (update ::sim/stopping-definition #(conj (pop %) (pause (peek %))))
                                continue)]
      (cond-> snapshot
        (nil? stopping-definition) (dissoc ::sim/stopping-definition)
        (some? stopping-definition) (assoc ::sim/stopping-definition stopping-definition)))))

(defn run-to
  "Runs until bucket `bucket`: every event dated up to `bucket` is executed, none after (#63). The stopping
  criterion is temporary, it is not left in the returned snapshot.

  See [[continue]] for more informations on `model`."
  [model bucket]
  (with-temporary-stop model #(sim-sc/stop-bucket % bucket)))

(defn run-iteration
  "Runs until iteration `iteration`. The stopping criterion is temporary, it is not left in the returned snapshot."
  [model iteration]
  (with-temporary-stop model #(sim-sc/stop-iteration % iteration)))

(defn clear-stopping-criteria
  "To start with a clean model."
  [model]
  (dissoc model ::sim/stopping-criteria))

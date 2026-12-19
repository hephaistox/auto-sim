(ns auto-sim.engine.discrete-event
  "The simulation engine is a `scheduler` working with a `model` describing the problem to solve.

  The `initial-snapshot` function updates the model with a snapshot to start with.
  Then, `continue` allows to execute this `model`. It is starting with a snapshot that can be coming from an `initial-snapshot` or another `continue` execution.

  An event execution is a function `(f event-return event bucket)`:

  - `event-return` is a map with `::sim/state`, the state before the execution, and `::sim/future-events`, the
    future events without the current one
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
  
  Each event entering the queue gets a sequence number `::sim/seq` from the counter `::sim/next-seq` of the snapshot;
  the sorter uses it last, so simultaneous events run in the order they were queued (#63). An executed event always
  advances the current bucket to its own, even when it returns errors or a stopping criteria (#63). Each `continue`
  starts with no stopping cause; `run-to` and `run-iteration` leave no stopping criterion behind them.

  Specification: `specs/auto_sim.sysreq` (REQ-SIM-*)."
  (:require
   [auto-core.error                   :as auto-error]
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.stopping-criteria :as sim-sc]))

;; ********************************************************************************
;; Private API
;; ********************************************************************************

(defn number-events
  "Gives a sequence number `::sim/seq` to the `events` entering the queue (#63).

  An event keeps its number if it is identical to the event of that number in `previous-by-seq`, the queue given to
  the execution; any other event (new, changed or rescheduled) gets the next number, in the order of `events`.

  Returns `[numbered-events next-seq]`."
  [events previous-by-seq next-seq]
  (reduce (fn [[acc next-seq] event]
            (let [n (::sim/seq event)]
              (if (and (some? n) (= event (get previous-by-seq n)))
                [(conj acc event) next-seq]
                [(conj acc (assoc event ::sim/seq next-seq)) (inc next-seq)])))
          [[] next-seq]
          events))

(defn- by-seq [events] (into {} (map (juxt ::sim/seq identity)) events))

(defn run-snapshot
  [model sorter stopping-definition event-registry]
  (let [{::sim/keys [bucket future-events iteration state past-events next-seq]} model]
    (loop [future-events (sorter future-events)
           bucket bucket
           iteration-offset 0
           state state
           past-events past-events
           next-seq next-seq]
      (let [[current-event & rfuture-events] future-events
            on-previous-model (fn [stopping-criteria]
                                (-> model
                                    (assoc ::sim/bucket bucket
                                           ::sim/state state
                                           ::sim/iteration (+ iteration-offset iteration)
                                           ::sim/past-events past-events
                                           ::sim/future-events future-events
                                           ::sim/next-seq next-seq)
                                    (update ::sim/stopping-criteria concat stopping-criteria)))
            on-next-event (fn [stopping-criteria]
                            (assoc (on-previous-model stopping-criteria)
                                   ::sim/past-events (conj past-events current-event)
                                   ::sim/future-events rfuture-events))
            stopping-criteria (and stopping-definition
                                   (sim-sc/eval stopping-definition (on-previous-model nil)))]
        (cond
          (empty? future-events) (-> [#::sim{:id ::sim/no-future-events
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
              (on-next-event
               [#::sim{:id ::sim/execution-not-found
                       :doc
                       ["Event has an unknown event type `%s` (event is `%s`, possible values are `%s`)"
                        event-type
                        current-event
                        (vec (keys event-registry))]
                       :event current-event
                       :possible-types (vec (keys event-registry))
                       :not-found-type (::sim/type current-event)}])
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
                    rfuture-events (vec rfuture-events)
                    event-return (auto-error/try-all
                                  (event-execution #::sim{:state state
                                                          :future-events rfuture-events}
                                                   current-event
                                                   event-bucket)
                                  (fn [e]
                                    #::sim{:state state
                                           :future-events rfuture-events
                                           :stopping-criteria
                                           [#::sim{:id ::sim/failed-event-execution
                                                   :doc
                                                   ["Internal error - failed execution of event"]
                                                   :current-event current-event
                                                   :exception e}]}))
                    {new-future-events ::sim/future-events
                     new-state ::sim/state
                     new-stopping-criteria ::sim/stopping-criteria
                     new-errors ::sim/errors}
                    event-return
                    [new-future-events next-seq]
                    (number-events new-future-events (by-seq rfuture-events) next-seq)
                    stop (fn [stopping-criteria]
                           ;; #63: an executed event always advances the current bucket
                           (-> model
                               (assoc ::sim/bucket event-bucket
                                      ::sim/state new-state
                                      ::sim/iteration (+ iteration-offset iteration)
                                      ::sim/past-events (conj past-events current-event)
                                      ::sim/future-events (sorter new-future-events)
                                      ::sim/next-seq next-seq)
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
                  (recur (sorter new-future-events)
                         event-bucket
                         iteration-offset
                         new-state
                         (conj past-events current-event)
                         next-seq))))))))))

(defn- continue*
  "Prepare run-snapshot execution: the stopping causes of a previous run are cleared, events without a sequence
  number get one."
  [model]
  (let [{::sim/keys [event-registry sorter stopping-definition]} model
        [future-events next-seq] (number-events (::sim/future-events model)
                                                (by-seq (::sim/future-events model))
                                                (or (::sim/next-seq model) 1))
        model (-> model
                  (update ::sim/iteration (fnil identity 0))
                  (assoc ::sim/stopping-criteria []
                         ::sim/future-events future-events
                         ::sim/next-seq next-seq))]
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

  Starts at `iteration` `1` and date `bucket`, with no `past-events`."
  [model bucket state future-events]
  (assoc model
         ::sim/bucket bucket
         ::sim/future-events (vec future-events)
         ::sim/iteration 1
         ::sim/state (if (empty? state) {} state)
         ::sim/past-events []))

(defn continue
  "Continue execution of model, starts with `snapshot`.

  The scheduler executes the `model` until a `stopping-criteria` is met.

  Model should contain:

  - `#::sim/sorter` the result of an execution of function `auto-sim.event-ordering/sorter`
  - `#::sim/event-registry` a map associating the `::sim/type` to a function: `(f event-return event bucket)`

  Note that users can enrich its execution by:

  - `model` with augmented registries entry in `model`.
  - supplementary middlewares and stopping criteria that don't affect the model

  Note that particular attention has been paid to leverage model's preparation, e.g. stopping-criteria and middlewares aren't translated again, just their `scheduler` version is.

  Returns last snapshot and the `stopping-criteria`."
  [model]
  (-> model
      continue*
      (update ::sim/future-events vec)
      (update ::sim/past-events vec)
      (update ::sim/stopping-criteria vec)))

(defn clear-stopping-definition
  "Clear existing stopping definition"
  [model]
  (dissoc model ::sim/stopping-definition))

(defn run
  "Starts a model execution."
  [{::sim/keys [bucket iteration future-events state past-events]
    :as model}]
  (cond-> model
    (nil? bucket) (assoc ::sim/bucket 0)
    (nil? future-events) (assoc ::sim/future-events [])
    (nil? iteration) (assoc ::sim/iteration 1)
    (nil? state) (assoc ::sim/state {})
    (nil? past-events) (assoc ::sim/past-events [])
    :else continue))

(defn- with-temporary-stop
  "Continues `model` with the stopping definition added by `add-stop`, then gives back its own stopping definition:
  the temporary criterion is not left in the returned snapshot (#63)."
  [model add-stop]
  (let [stopping-definition (::sim/stopping-definition model)]
    (cond-> (-> model
                add-stop
                continue)
      (nil? stopping-definition) (dissoc ::sim/stopping-definition)
      (some? stopping-definition) (assoc ::sim/stopping-definition stopping-definition))))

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

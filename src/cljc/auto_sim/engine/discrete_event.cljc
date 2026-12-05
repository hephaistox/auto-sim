(ns auto-sim.engine.discrete-event
  "The simulation engine is a `scheduler` working with a `model` describing the problem to solve.

  The `initial-snapshot` function updates the model with a snapshot to start with.
  Then, `continue` allows to execute this `model`. It is starting with a snapshot that can be coming from an `initial-snapshot` or another `continue` execution.

  An event execution has three parameters `(event-execution current-event event-bucket state new-future-events)`:

  - `current-event` which is the current event to execute
  - `state` which is the state value before the event execution
  - `new-future-events` which is the list of future events without the current event


  Some `stopping-definition` are built-in:

  - `::sim/missing-sorter` when a user forget to set a valid `sorter`
  - `::sim/causality-broken` when an event try to execute in the past
  - `::sim/execution-not-found` when no execution found for this `event-type`
  - `::sim/failed-event-execution` when an exception is raised during event-execution
  - `::sim/no-future-events` when simulation stops due to lack of future-events
  - `::sim/error-happens` when an event execution has returned an error

  Events are functions 

  - with `(fn [event-return event bucket])`
  - returning a map with 
     - `::sim/errors` if an error occur. This will generate `::sim/error-happens`. The documentation of that error is the responsability of the event designer.
     - `::sim/future-events` with the updated future-events
     - `::sim/state` with the updated state
     - `::sim/stopping-criteria` if a stopping criteria is met
  
  The returned value is a map with `state` and `future-events` keys.

  "
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.stopping-criteria :as sim-sc]))

;; ********************************************************************************
;; Private API
;; ********************************************************************************

(defn run-snapshot
  [model sorter stopping-definition event-registry]
  (let [{::sim/keys [bucket future-events iteration state past-events]} model]
    (loop [future-events (sorter future-events)
           bucket bucket
           iteration-offset 0
           state state
           past-events past-events]
      (let [[current-event & rfuture-events] future-events
            on-previous-model (fn [stopping-criteria]
                                (-> model
                                    (assoc ::sim/bucket bucket
                                           ::sim/state state
                                           ::sim/iteration (+ iteration-offset iteration)
                                           ::sim/past-events past-events
                                           ::sim/future-events future-events)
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
              :else (let [iteration-offset (inc iteration-offset)
                          event-return
                          (try (event-execution #::sim{:state state
                                                       :future-events rfuture-events}
                                                current-event
                                                event-bucket)
                               (catch #?(:clj Exception
                                         :cljs :default)
                                 e
                                 (on-next-event
                                  [#::sim{:id ::sim/failed-event-execution
                                          :doc ["Internal error - failed execution of event"]
                                          :current-event current-event
                                          :exception e}])))
                          {new-future-events ::sim/future-events
                           new-state ::sim/state
                           new-stopping-criteria ::sim/stopping-criteria
                           new-errors ::sim/errors}
                          event-return
                          new-model-fn (fn [errors]
                                         (-> (on-next-event (cond-> new-stopping-criteria
                                                              errors (concat errors)))
                                             (assoc ::sim/state new-state
                                                    ::sim/iteration (+ iteration-offset iteration)
                                                    ::sim/future-events new-future-events)))]
                      (cond
                        new-stopping-criteria (new-model-fn nil)
                        new-errors
                        (-> [#::sim{:id ::sim/error-happens
                                    :doc ["Errors has been documented during event execution: %s"
                                          new-errors]
                                    :current-event current-event
                                    :errors new-errors}]
                            new-model-fn)
                        :else (recur (sorter new-future-events)
                                     event-bucket
                                     iteration-offset
                                     new-state
                                     (conj past-events current-event)))))))))))

(defn- continue*
  "Prepare run-snapshot execution."
  [model]
  (let [{::sim/keys [event-registry sorter stopping-definition]} model
        model (-> model
                  (update ::sim/iteration (fnil identity 0)))]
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

  Starts at `iteration` and `id` `1`, `bucket` 0, with no `past-events`."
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
  - `#::sim/event-registry` a map associating the `::sim/type` to a function: `(f current-event state future-events)`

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

(defn run-to
  "Run until time bucket `bucket`.

  See [[continue]] for more informations on `model`."
  [model bucket]
  (-> model
      (sim-sc/stop-bucket bucket)
      continue))

(defn run-iteration
  "Run until iteration `iteration`"
  [model iteration]
  (-> model
      (sim-sc/stop-iteration iteration)
      continue))

(defn clear-stopping-criteria
  "To start with a clean model."
  [model]
  (dissoc model ::sim/stopping-criteria))

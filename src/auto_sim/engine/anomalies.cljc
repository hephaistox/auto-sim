(ns auto-sim.engine.anomalies
  "Checks of what the developer gives to auto-sim, on demand: each function returns the anomalies as data, a vector,
  empty when there is none (#59, REQ-SIM-002). No exception is raised, no event is executed, no schema library is needed.

  An anomaly is a map of the same shape as a stopping cause: `::sim/id` its kind, `::sim/doc` what is wrong and what is
  expected, and the faulty values.

  [[model]] checks a whole model before running it; the engine never calls it by itself. The others check what is given
  to a constructor. A constructor of auto-sim given wrong parameters builds nothing: it returns `nil` and logs a
  warning holding these anomalies (option C of auto-opti, #61); given a `nil` model, it returns `nil` too, so that the
  failure goes through the next steps of a pipeline."
  (:refer-clojure :exclude [iteration])
  (:require
   [auto-core.log               :as core-log]
   [auto-sim                    :as-alias sim]
   [auto-sim.engine.event-queue :as sim-queue]))

;; ********************************************************************************
;; Helpers
;; ********************************************************************************

(defn anomaly
  "An anomaly `id`, documented by `doc`, a format and its arguments, as in a stopping cause; `context` is a map of the
  faulty values."
  [id doc context]
  (merge #::sim{:id id
                :doc doc}
         context))

(defn none?
  "True when there is no anomaly; otherwise logs the warning that `constructor` builds nothing, with the `anomalies`."
  [anomalies constructor]
  (or (empty? anomalies)
      (do (core-log/warn-data {:constructor constructor
                               :anomalies anomalies}
                              "nothing built, wrong configuration, see `auto-sim.engine.anomalies`")
          false)))

(defn- natural? [x] (and (integer? x) (not (neg? x))))

;; ********************************************************************************
;; What is given to a constructor
;; ********************************************************************************

(defn bucket
  "The anomalies of the date `x`."
  [x]
  (cond-> []
    (not (integer? x)) (conj (anomaly ::sim/bucket-wrong
                                      ["The date should be an integer, not `%s`" x]
                                      {::sim/bucket x}))))

(defn iteration
  "The anomalies of the iteration number `x`."
  [x]
  (cond-> []
    (not (integer? x)) (conj (anomaly ::sim/iteration-wrong
                                      ["The iteration should be an integer, not `%s`" x]
                                      {::sim/iteration x}))))

(defn state-path
  "The anomalies of the path `x` in a state."
  [x]
  (cond-> []
    (not (sequential? x)) (conj (anomaly
                                 ::sim/state-path-wrong
                                 ["The path in the state should be a vector of keys, not `%s`" x]
                                 {::sim/state-path x}))))

(defn order
  "The anomalies of `x`, the list giving the order of event types or priorities."
  [x]
  (cond-> []
    (not (sequential? x))
    (conj (anomaly ::sim/order-wrong
                   ["The order should be a list of values, the first one first, not `%s`" x]
                   {::sim/order x}))))

(defn order-fns
  "The anomalies of the comparators `fns` of a sorter."
  [fns]
  (into []
        (keep-indexed
         (fn [i f]
           (when-not (fn? f)
             (anomaly ::sim/comparator-wrong
                      ["The comparator number %d of the sorter should be a function, not `%s`" i f]
                      {::sim/position i}))))
        fns))

(defn periodic-creation
  "The anomalies of the parameters of a periodic creation of entities: its date, the number of entities, the time between
  two of them."
  [start-bucket nb-entities waiting-time]
  (cond-> (bucket start-bucket)
    (not (natural? nb-entities))
    (conj (anomaly ::sim/max-nb-entity-wrong
                   ["The number of entities should be a natural integer, not `%s`" nb-entities]
                   {::sim/max-nb-entity nb-entities}))
    (not (natural? waiting-time))
    (conj (anomaly ::sim/waiting-time-wrong
                   ["The time between two entities should be a natural integer, not `%s`"
                    waiting-time]
                   {::sim/waiting-time waiting-time}))))

(defn resource
  "The anomalies of the definition `definition` of the resource `resource-name`. Every field is optional."
  [resource-name definition]
  (if-not (or (nil? definition) (map? definition))
    [(anomaly ::sim/resource-wrong
              ["The resource `%s` should be a map, not `%s`" resource-name definition]
              {::sim/resource-name resource-name})]
    (into
     []
     (keep
      (fn [[field valid? expected]]
        (when-let [[_ v] (find definition field)]
          (when-not (valid? v)
            (anomaly
             ::sim/resource-wrong
             ["The `%s` of the resource `%s` should be %s, not `%s`" field resource-name expected v]
             {::sim/resource-name resource-name
              ::sim/field field})))))
     [[::sim/capacity natural? "a natural integer"]
      [::sim/consumption map? "a map"]
      [::sim/queue sequential? "a vector"]
      [::sim/renewable? boolean? "a boolean"]])))

;; ********************************************************************************
;; Model
;; ********************************************************************************

(defn- event-registry
  [registry]
  (if-not (map? registry)
    [(anomaly ::sim/event-registry-wrong
              ["The event registry should be a map from an event type to its execution, not `%s`"
               registry]
              nil)]
    (for [[event-type execution] registry
          :when (not (fn? execution))]
      (anomaly
       ::sim/execution-wrong
       ["The execution of the event type `%s` should be a function, not `%s`" event-type execution]
       {::sim/type event-type}))))

(defn- future-event
  [{::sim/keys [event-registry state]
    model-bucket ::sim/bucket}
   {::sim/keys [type bucket entity-id]
    :as event}]
  (let [context {::sim/event event}]
    (cond-> []
      (and (map? event-registry) (not (contains? event-registry type)))
      (conj
       (anomaly
        ::sim/execution-not-found
        ["The type `%s` of the event `%s` is not in the event registry, the known ones are `%s`"
         type
         event
         (vec (keys event-registry))]
        context))
      (not (integer? bucket))
      (conj (anomaly ::sim/bucket-wrong
                     ["The date of the event `%s` should be an integer, not `%s`" event bucket]
                     context))
      (and (integer? bucket) (integer? model-bucket) (< bucket model-bucket))
      (conj
       (anomaly
        ::sim/causality-broken
        ["The event `%s` is dated %d, before the date %d of the model" event bucket model-bucket]
        context))
      (and (some? entity-id) (nil? (get-in state [::sim/entity entity-id ::sim/created])))
      (conj (anomaly
             ::sim/entity-not-found
             ["The entity `%s` of the event `%s` is not created in the state" entity-id event]
             context)))))

(defn- events-anomalies
  "The anomalies of `future-events`; `(event-anomalies event)` gives the ones of an event which is a map."
  [future-events event-anomalies]
  (if-not (or (nil? future-events) (sequential? future-events) (sim-queue/queue? future-events))
    [(anomaly ::sim/future-events-wrong
              ["The future events should be a vector, or the queue of a snapshot, not `%s`"
               future-events]
              nil)]
    (mapcat #(if (map? %)
               (event-anomalies %)
               [(anomaly ::sim/event-wrong
                         ["An event should be a map, not `%s`" %]
                         {::sim/event %})])
     (sim-queue/events future-events))))

(defn- future-events
  [{::sim/keys [future-events]
    :as model}]
  (events-anomalies future-events (partial future-event model)))

(defn- stopping-definition-anomalies
  [stopping-definition]
  (if-not (or (nil? stopping-definition) (sequential? stopping-definition))
    [(anomaly ::sim/stopping-definition-wrong
              ["The stopping definition should be a vector of functions, not `%s`"
               stopping-definition]
              nil)]
    (for [criterion stopping-definition
          :when (not (fn? criterion))]
      (anomaly ::sim/stopping-definition-wrong
               ["A stopping criterion should be a function, not `%s`" criterion]
               nil))))

(defn- state-anomalies
  "The state is free, but a map; the resources are the only part checked."
  [state]
  (let [resources (when (map? state) (::sim/resource state))]
    (cond
      (not (or (nil? state) (map? state)))
      [(anomaly ::sim/state-wrong ["The state should be a map, not `%s`" state] nil)]
      (not (or (nil? resources) (map? resources)))
      [(anomaly ::sim/resource-wrong
                ["The resources should be a map from a name to its definition, not `%s`" resources]
                nil)]
      :else (mapcat (fn [[resource-name definition]] (resource resource-name definition))
             resources))))

(defn snapshot
  "The anomalies of the parameters of `auto-sim.engine.scheduler/initial-snapshot`: the date, the state and the shape of
  the future events. Their types and dates are checked by [[model]], once the event registry is there."
  [date state future-events]
  (vec (concat (bucket date)
               (state-anomalies state)
               (events-anomalies future-events (constantly nil)))))

(defn model
  "The anomalies of `model`, the map given to `auto-sim.engine.scheduler/continue`: its event registry, its sorter,
  its date, its stopping definition, its future events and its resources."
  [model]
  (if-not (map? model)
    [(anomaly ::sim/model-wrong ["The model should be a map, not `%s`" model] nil)]
    ;; Destructured once known to be a map: destructuring a list throws
    (let [{model-bucket ::sim/bucket
           registry ::sim/event-registry
           ::sim/keys [sorter stopping-definition state]}
          model]
      (vec
       (concat
        (event-registry registry)
        (when-not (fn? sorter)
          [(anomaly
            ::sim/missing-sorter
            ["The event sorter should be a function, see `auto-sim.engine.event-ordering/sorter`, not `%s`"
             sorter]
            nil)])
        ;; `auto-sim.engine.scheduler/run` defaults a missing date
        (when (some? model-bucket) (bucket model-bucket))
        (stopping-definition-anomalies stopping-definition)
        (future-events model)
        (state-anomalies state))))))

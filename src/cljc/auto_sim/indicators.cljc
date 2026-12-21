(ns auto-sim.indicators
  "Indicators of a simulation, measured while it runs (REQ-STAT-001, #14): number of passages, occupation of a resource,
  length of a queue, level of a stock, waiting and sojourn times.

  An indicator is held by time-based variables of auto-opti (`auto-opti.tb-var`), the dates of the simulation being their
  buckets: auto-sim only tells when to measure what. Three kinds of definitions:

  * a [[counter]] adds up what each event counts, in a cumulative tb-var;
  * a [[level]] is a number lasting until it changes, in a latest value tb-var;
  * a [[stay]] measures how long something stays somewhere, e.g. an entity in a queue.

  [[track]] adds definitions to a model: they are measured after each event, in the state under `::sim/indicators`, so
  that events and stopping criteria can read them. [[recompute]] measures the same definitions afterwards, from the
  snapshots of a trajectory.

  The readings take a period `[from;to]`. Giving the end of the warm-up as `from` ignores all that came before. [[summary]]
  gives one number per indicator, the map of criteria compared by `auto-opti.crit-comp`.

  The sojourn times need no definition, the lifecycle of the entities holds them already: see [[sojourns]]."
  (:require
   [auto-opti.sample            :as opt-sample]
   [auto-opti.tb-var            :as opt-tb-var]
   [auto-sim                    :as-alias sim]
   [auto-sim.engine.anomalies   :as sim-anomalies]
   [auto-sim.engine.middleware  :as sim-middleware]
   [auto-sim.engine.rc.resource :as sim-rc-resource]))

;; ********************************************************************************
;; Definitions
;; ********************************************************************************

(defn counter
  "Counts `(f event state-before state-after)` at each event, a number, `nil` for nothing to count."
  [f]
  {:kind :counter
   :f f})

(defn level
  "The number `(f value)`, where `value` is found at `path` in the state. It is computed again only when the value has
  changed."
  [path f]
  {:kind :level
   :path path
   :f f})

(defn stay
  "The time spent by each of the keys `(f value)`, where `value` is found at `path` in the state: from the event after
  which the key is there to the one after which it is not. A key there twice has two stays, the first one begun is the
  first one ended."
  [path f]
  {:kind :stay
   :path path
   :f f})

(defn passages
  "Counts the executed events of type `event-type`."
  [event-type]
  (counter (fn [event _ _] (when (= event-type (::sim/type event)) 1))))

(defn seizures
  "Counts the consumptions started on the resource `resource-name`, after waiting or not."
  [resource-name]
  (let [path [::sim/resource resource-name ::sim/last-consumption-id]]
    (counter (fn [_ before after] (- (get-in after path 0) (get-in before path 0))))))

(defn consumed-items
  "The number of items of the resource `resource-name` that are consumed, its occupation."
  [resource-name]
  (level [::sim/resource resource-name] sim-rc-resource/nb-consumed-resources))

(defn available-items
  "The number of items of the resource `resource-name` that are available, the level of a stock."
  [resource-name]
  (level [::sim/resource resource-name] sim-rc-resource/nb-available-resources))

(defn occupation-rate
  "The part of the capacity of the resource `resource-name` that is consumed; `0` without capacity."
  [resource-name]
  (level [::sim/resource resource-name]
         (fn [{::sim/keys [capacity]
               :as resource}]
           (if (and capacity (pos? capacity))
             (double (/ (sim-rc-resource/nb-consumed-resources resource) capacity))
             0))))

(defn queue-length
  "The number of events waiting for the resource `resource-name`."
  [resource-name]
  (level [::sim/resource resource-name ::sim/queue] count))

(defn waits
  "The stays of the entities in the queue of the resource `resource-name`. An entity served at once has not waited and has
  no stay: the mean waiting time of all of them is the sum of the stays divided by the number of [[seizures]]."
  [resource-name]
  (stay [::sim/resource resource-name ::sim/queue]
        (partial map (comp ::sim/entity-id ::sim/event))))

;; ********************************************************************************
;; Measures
;; ********************************************************************************

(def ^:private no-change
  "The change of a level before its first measure: `0` since date `0`."
  {:value 0
   :bucket 0
   :area 0})

(defn- set-level
  "Each change of a level is kept at its date, with the `:area` under the level before it: one measure per change, the
  area up to any date is computed from the last change before it, see `area`."
  [{{:keys [value]
     :as change}
    :change
    :as indicator}
   bucket
   new-value]
  (if (= value new-value)
    indicator
    (let [new-change {:value new-value
                      :bucket bucket
                      :area (+ (:area change) (* value (- bucket (:bucket change))))}]
      (-> indicator
          (assoc :change new-change)
          (update :level opt-tb-var/measure bucket new-change)))))

(defn- set-stays
  [{:keys [present]
    :as indicator}
   bucket
   new-keys]
  (let [new-present (frequencies new-keys)]
    (reduce (fn [{:keys [present]
                  :as indicator}
                 k]
              (let [begun (get present k [])
                    nb-more (- (get new-present k 0) (count begun))
                    nb-ended (max 0 (- nb-more))
                    begun (into (subvec begun nb-ended) (repeat nb-more bucket))]
                (cond-> (-> indicator
                            (assoc :present
                                   (if (seq begun) (assoc present k begun) (dissoc present k))))
                  (pos? nb-ended) (update :stays
                                          into
                                          (map (fn [from]
                                                 {:key k
                                                  :from from
                                                  :to bucket}))
                                          (subvec (get present k) 0 nb-ended)))))
            indicator
            (distinct (concat (keys present) new-keys)))))

(defn- start
  "The indicator of `definition` before any event, in `state` at `bucket`."
  [{:keys [kind path f]} state bucket]
  (case kind
    :counter {:kind kind
              :total (opt-tb-var/tb-var-cumulative-deltas)}
    :level (set-level {:kind kind
                       :change no-change
                       :level (opt-tb-var/tb-var-latest-deltas no-change)}
                      bucket
                      (f (get-in state path)))
    :stay (set-stays {:kind kind
                      :present {}
                      :stays []}
                     bucket
                     (f (get-in state path)))))

(defn- measure
  "The `indicator` of `definition` after `event`, executed at `bucket`."
  [indicator {:keys [kind path f]} event before after bucket]
  (if (= :counter kind)
    (let [n (f event before after)]
      (cond-> indicator
        (and n (not (zero? n))) (update :total opt-tb-var/measure bucket n)))
    (let [value (get-in after path)]
      (if (identical? value (get-in before path))
        indicator
        ((case kind
           :level set-level
           :stay set-stays)
         indicator
         bucket
         (f value))))))

(defn- start-all [definitions state bucket] (update-vals definitions #(start % state bucket)))

(defn- measure-all
  "The `indicators` after `event`; identical when none has changed, the case of most events."
  [indicators definitions event before after bucket]
  (reduce-kv
   (fn [indicators indicator-name definition]
     (let [indicator (get indicators indicator-name)
           measured (measure indicator definition event before after bucket)]
       (if (identical? indicator measured) indicators (assoc indicators indicator-name measured))))
   indicators
   definitions))

(defn wrap-indicators
  "Middleware measuring the `definitions` after the execution of `handler`, see [[track]]."
  [definitions handler]
  (fn [event-return event bucket]
    (let [before (::sim/state event-return)
          response (handler event-return event bucket)
          after (::sim/state response)
          indicators (::sim/indicators after)
          measured (measure-all indicators definitions event before after bucket)]
      (if (identical? indicators measured)
        response
        (assoc response ::sim/state (assoc after ::sim/indicators measured))))))

(defn anomalies
  "The anomalies of the `definitions`, as data; empty when there is none (see `auto-sim.engine.anomalies`)."
  [definitions]
  (if-not (map? definitions)
    [(sim-anomalies/anomaly
      ::sim/indicators-wrong
      ["The indicators should be a map from their name to their definition, not `%s`" definitions]
      nil)]
    (into []
          (keep (fn [[indicator-name {:keys [kind path f]}]]
                  (when-not (and (fn? f)
                                 (or (= :counter kind)
                                     (and (#{:level :stay} kind) (sequential? path))))
                    (sim-anomalies/anomaly
                     ::sim/indicators-wrong
                     ["The indicator `%s` should be defined by `counter`, `level` or `stay`"
                      indicator-name]
                     {:indicator-name indicator-name}))))
          definitions)))

(defn track
  "The `model`, an initial snapshot with its event registry and its resources, measuring the `definitions`, a map from
  the name of an indicator to its definition.

  Returns `nil` and logs a warning when one is wrong, see [[anomalies]]."
  [{::sim/keys [state bucket]
    :as model}
   definitions]
  (when (and (some? model) (sim-anomalies/none? (anomalies definitions) `track))
    (-> model
        (assoc-in [::sim/state ::sim/indicators] (start-all definitions state bucket))
        (sim-middleware/wrap-event-registry [(partial wrap-indicators definitions)]))))

(defn recompute
  "The indicators of the `definitions`, as [[track]] measures them, computed from the successive `snapshots` of a
  trajectory, one per event (see `auto-sim.engine.pilot`)."
  [definitions snapshots]
  (let [{::sim/keys [state bucket]} (first snapshots)]
    (reduce (fn [indicators [before after]]
              (if (= (::sim/iteration before) (::sim/iteration after))
                indicators
                (measure-all indicators
                             definitions
                             (peek (::sim/past-events after))
                             (::sim/state before)
                             (::sim/state after)
                             (::sim/bucket after))))
            (start-all definitions state bucket)
            (partition 2 1 snapshots))))

;; ********************************************************************************
;; Readings
;; ********************************************************************************

(defn indicator
  "The indicator called `indicator-name` in `snapshot`, to give to the readings."
  [snapshot indicator-name]
  (get-in snapshot [::sim/state ::sim/indicators indicator-name]))

(defn total
  "What a counter has counted from date `from` to date `to`, both included."
  [{:keys [total]} from to]
  (- (opt-tb-var/get-measure total to) (opt-tb-var/get-measure total (dec from))))

(defn throughput
  "What a counter has counted per unit of time from date `from` to date `to`; `nil` when no time has passed."
  [indicator from to]
  (when (< from to) (double (/ (total indicator from to) (- to from)))))

(defn value-at
  "The value of a level once the events of date `bucket` are executed."
  [{:keys [level]} bucket]
  (:value (opt-tb-var/get-measure level bucket)))

(defn- area
  "The sum of the values of a level at each date before `bucket`."
  [{:keys [level]} bucket]
  (let [{:keys [value area]
         change-bucket :bucket}
        (opt-tb-var/get-measure level bucket)]
    (+ area (* value (- bucket change-bucket)))))

(defn mean
  "The mean of a level from date `from` to date `to`, weighted by the time each value lasted; `nil` when no time has
  passed."
  [indicator from to]
  (when (< from to) (double (/ (- (area indicator to) (area indicator from)) (- to from)))))

(defn durations
  "The durations of the `stays`, maps of `:from` and `:to`, begun at date `from` or after and ended at date `to` or
  before."
  [stays from to]
  (into []
        (comp (filter #(and (<= from (:from %)) (<= (:to %) to))) (map #(- (:to %) (:from %))))
        stays))

(defn aggregate-durations
  "The number `:n` of the `stays` of the period `[from;to]`, the `:mean` of their durations, its `:std-dev` and confidence
  interval, see `auto-opti.sample/aggregate`; `nil` without stay."
  [stays from to]
  (opt-sample/aggregate (durations stays from to)))

(defn sojourns
  "The sojourn of each entity disposed in `snapshot`: its id `:key`, its `:from` and `:to`, the dates of its creation and
  of its disposal. The entities still there have none."
  [snapshot]
  (into []
        (keep (fn [[entity-id {::sim/keys [created disposed]}]]
                (when (and created disposed)
                  {:key entity-id
                   :from created
                   :to disposed})))
        (get-in snapshot [::sim/state ::sim/entity])))

(defn summary
  "One number per indicator tracked in `snapshot`, from date `from`, the end of the warm-up, to the date of the snapshot:
  the total of a counter, the mean of a level, the mean duration of a stay. `nil` when it has no value, e.g. nobody
  has waited.

  The result is a map of criteria, as compared by `auto-opti.crit-comp`."
  [{::sim/keys [bucket state]} from]
  (update-vals (::sim/indicators state)
               (fn [{:keys [kind stays]
                     :as indicator}]
                 (case kind
                   :counter (total indicator from bucket)
                   :level (mean indicator from bucket)
                   :stay (:mean (aggregate-durations stays from bucket))))))

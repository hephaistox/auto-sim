(ns auto-sim.indicators
  "Indicators of a simulation: time-based variables of auto-opti (`auto-opti.tb-var`), the `tb-var`s, whose buckets are the
  dates of the simulation, measured while it runs (REQ-STAT-001, #14, #89). For instance the number of passages, the
  occupation of a resource, the length of a queue, the level of a stock or the entities waiting.

  The indicators are a map from their name to their definition, made of functions. An indicator is either

  * measured in a `tb-var`: after each event, the function `:measure` returns the value to store at the date of the event,
    or `nil` for nothing to store. The kind of `:tb-var` tells what the indicator is worth at the other dates: the latest
    value for a level, the running total for a count;
  * or composed `:of` other ones `:by` an operation, a function of the date of the snapshot and of their values, computed
    only when it is read.

  ```clojure
  {:queue      {:measure (queue-length :m1) :tb-var (opt-tb-var/tb-var-latest-appended)}
   :warm-queue {:of :queue :by (filtered 60 nil)} ;; seen from the end of the warm-up
   :mean-queue {:of :warm-queue :by mean}}
  ```

  The same indicators can be written as data, naming the functions of a [[registry]]; [[from-names]] replaces the names by
  the functions, the rest of this namespace only knows functions:

  ```clojure
  (from-names registry
              {:queue      {:measure [:queue-length :m1] :tb-var :latest}
               :warm-queue {:of :queue :by [:filtered 60 nil]}
               :mean-queue {:of :warm-queue :by :mean}})
  ```

  [[track]] adds indicators to a model, [[value]] reads one of them in a snapshot. The measured ones are in the state,
  under `::sim/indicators`, so that events and stopping criteria can read them. [[recompute]] measures the same ones
  afterwards, from the snapshots of a trajectory.

  The waiting time of each entity is read from the level of those [[waiting]], `:by` [[mean-duration]]. The sojourn times need
  no indicator, the lifecycle of the entities holds them already: see [[sojourns]]."
  (:require
   [auto-opti.sample            :as opt-sample]
   [auto-opti.tb-var            :as opt-tb-var]
   [auto-sim                    :as-alias sim]
   [auto-sim.engine.anomalies   :as sim-anomalies]
   [auto-sim.engine.middleware  :as sim-middleware]
   [auto-sim.engine.rc.resource :as sim-rc-resource]))

;; ********************************************************************************
;; Measures
;; ********************************************************************************

(defn level
  "The measure of `(f value)`, where `value` is found at `path` in the state: before the first event, then
  each time the value has changed."
  [path f]
  {:initial (fn [state] (f (get-in state path)))
   :measure (fn [_event before after]
              (let [value (get-in after path)]
                (when-not (identical? value (get-in before path)) (f value))))})

(defn passages
  "Counts the executed events of type `event-type`."
  [event-type]
  (fn [event _before _after] (when (= event-type (::sim/type event)) 1)))

(defn seizures
  "Counts the consumptions started on the resource `resource-name`, after waiting or not."
  [resource-name]
  (let [path [::sim/resource resource-name ::sim/last-consumption-id]]
    (fn [_event before after]
      (let [nb (- (get-in after path 0) (get-in before path 0))] (when-not (zero? nb) nb)))))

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

(defn waiting
  "The ids of the entities in the queue of the resource `resource-name`, in its order: a level like any other, whose
  changes tell from when to when each entity has waited, see `auto-opti.tb-var/stays`. An entity served at the date it
  comes has not waited and has no stay: the mean waiting time of all of them is the sum of the stays divided by the
  number of [[seizures]]."
  [resource-name]
  (level [::sim/resource resource-name ::sim/queue]
         (partial mapv (comp ::sim/entity-id ::sim/event))))

;; ********************************************************************************
;; Durations
;; ********************************************************************************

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

;; ********************************************************************************
;; Operations
;; ********************************************************************************

(defn- end-included
  "A total counts the events executed at the date `end`; a mean does not, a value measured there has not lasted."
  [end]
  (inc end))

(defn filtered
  "The operation seeing a `tb-var` over the dates `[from;to[` only, a `nil` bound limiting nothing: `(filtered 60 nil)`
  ignores a warm-up ending at `60`. See `auto-opti.tb-var/tb-var-filtered`."
  [from to]
  (fn [_end tb-var] (opt-tb-var/tb-var-filtered tb-var from to)))

(defn mean
  "The mean of the level `tb-var` until `end`, weighted by the time each value lasted."
  [end tb-var]
  (opt-tb-var/mean tb-var 0 end))

(defn total
  "What the running total `tb-var` has counted until `end`; for a level, see [[area]]."
  [end tb-var]
  (opt-tb-var/total tb-var 0 (end-included end)))

(defn area
  "The sum of the level `tb-var` at each date until `end`, each value counting as long as it lasted, e.g. the time spent by
  all the events in the queue of [[queue-length]]."
  [end tb-var]
  (opt-tb-var/total tb-var 0 end))

(defn throughput
  "What the running total `tb-var` has counted per unit of time until `end`; `nil` when no time has passed."
  [end tb-var]
  (let [duration (opt-tb-var/duration tb-var 0 end)]
    (when (pos? duration) (double (/ (total end tb-var) duration)))))

(defn mean-duration
  "The mean duration of the stays ended until `end` in the level `tb-var` of the keys present, as [[waiting]]; `nil`
  without stay."
  [end tb-var]
  (:mean (opt-sample/aggregate (map (fn [{:keys [from to]}] (- to from))
                                    (opt-tb-var/stays tb-var 0 (end-included end))))))

(defn ratio
  "The number `x` divided by `y`; `nil` when one is missing or `y` is `0`."
  [_end x y]
  (when (and x y (not (zero? y))) (double (/ x y))))

;; ********************************************************************************
;; Measuring
;; ********************************************************************************

(defn- as-vector [x] (if (vector? x) x [x]))

(defn- measured
  "The `indicators` to measure, by name; the composed ones cost nothing during the simulation."
  [indicators]
  (into {}
        (keep (fn [[k {:keys [measure tb-var]}]]
                (when measure
                  [k (assoc (if (map? measure) measure {:measure measure}) :tb-var tb-var)])))
        indicators))

(defn- start-all
  "The `measured` indicators before any event, in `state` at `bucket`."
  [measured state bucket]
  (update-vals measured
               (fn [{:keys [initial tb-var]}]
                 (cond-> tb-var
                   initial (opt-tb-var/measure bucket (initial state))))))

(defn- measure-all
  "The `values` of the `measured` indicators after `event`; identical when none is measured, the case of most events."
  [values measured event before after bucket]
  (reduce-kv
   (fn [values k {:keys [measure]}]
     (let [value (measure event before after)]
       (if (nil? value) values (assoc values k (opt-tb-var/measure (get values k) bucket value)))))
   values
   measured))

(defn- wrap-indicators
  "Middleware measuring the `measured` indicators after the execution of `handler`."
  [measured handler]
  (fn [event-return event bucket]
    (let [before (::sim/state event-return)
          response (handler event-return event bucket)
          after (::sim/state response)
          values (::sim/indicators after)
          new-values (measure-all values measured event before after bucket)]
      (if (identical? values new-values)
        response
        (assoc response ::sim/state (assoc after ::sim/indicators new-values))))))

(defn- circular?
  "True when the indicator `k` is composed of itself, directly or not."
  [indicators k]
  (loop [to-see (as-vector (get-in indicators [k :of] []))
         seen #{}]
    (when-let [[x & others] (seq to-see)]
      (cond
        (= k x) true
        (seen x) (recur others seen)
        :else (recur (into (vec others) (as-vector (get-in indicators [x :of] [])))
                     (conj seen x))))))

(defn- definition-doc
  "What is wrong in the definition of the indicator `k`, as a format and its arguments, `nil` when it is right."
  [indicators k {:keys [measure tb-var of by]}]
  (cond
    (or (= (some? measure) (some? of))
        (not= (some? measure) (some? tb-var))
        (not= (some? of) (some? by)))
    ["The indicator `%s` should have a `:measure` and its `:tb-var`, or an `:of` and a `:by`" k]
    (and measure (not (fn? (if (map? measure) (:measure measure) measure))))
    ["The indicator `%s` should have a function as `:measure`, not `%s`" k measure]
    (and measure (or (keyword? tb-var) (fn? tb-var)))
    ["The indicator `%s` should have a time-based variable as `:tb-var`, not `%s`" k tb-var]
    measure nil
    (not (fn? by)) ["The indicator `%s` should have a function as `:by`, not `%s`" k by]
    :else (or (when-let [missing (seq (remove #(contains? indicators %) (as-vector of)))]
                ["The indicator `%s` is composed of unknown ones: `%s`" k (vec missing)])
              (when (circular? indicators k) ["The indicator `%s` is composed of itself" k]))))

(defn- definitions-anomalies
  "The anomalies of the `indicators`, `(doc-fn k definition)` telling what is wrong in one of them."
  [indicators doc-fn]
  (if-not (map? indicators)
    [(sim-anomalies/anomaly
      ::sim/indicators-wrong
      ["The indicators should be a map from their name to their definition, not `%s`" indicators]
      nil)]
    (into []
          (keep (fn [[k definition]]
                  (when-let [doc (if (map? definition)
                                   (doc-fn k definition)
                                   ["The definition of the indicator `%s` should be a map, not `%s`"
                                    k
                                    definition])]
                    (sim-anomalies/anomaly ::sim/indicators-wrong doc {:indicator-name k}))))
          indicators)))

(defn anomalies
  "The anomalies of the `indicators`, as data; empty when there is none (see `auto-sim.engine.anomalies`)."
  [indicators]
  (definitions-anomalies indicators (partial definition-doc indicators)))

(defn track
  "The `model`, an initial snapshot with its event registry and its resources, with its `indicators`: the measured ones
  are, after each event.

  Returns `nil` and logs a warning when one is wrong, see [[anomalies]]."
  [{::sim/keys [state bucket]
    :as model}
   indicators]
  (when (and (some? model) (sim-anomalies/none? (anomalies indicators) `track))
    (let [measured (measured indicators)]
      (-> model
          (assoc ::sim/indicator-definitions indicators)
          (assoc-in [::sim/state ::sim/indicators] (start-all measured state bucket))
          (sim-middleware/wrap-event-registry [(partial wrap-indicators measured)])))))

(defn recompute
  "The measured indicators, as [[track]] measures them, computed from the successive `snapshots` of a trajectory of the
  tracked model, one per event (see `auto-sim.engine.pilot`)."
  [snapshots]
  (let [{::sim/keys [state bucket indicator-definitions]} (first snapshots)
        measured (measured indicator-definitions)]
    (reduce (fn [values [before after]]
              (if (= (::sim/iteration before) (::sim/iteration after))
                values
                (measure-all values
                             measured
                             (peek (::sim/past-events after))
                             (::sim/state before)
                             (::sim/state after)
                             (::sim/bucket after))))
            (start-all measured state bucket)
            (partition 2 1 snapshots))))

;; ********************************************************************************
;; Readings
;; ********************************************************************************

(defn value
  "The indicator called `k` in `snapshot`, up to its date: the time-based variable of a measured one,
  the result of its operation for a composed one."
  [{::sim/keys [bucket state indicator-definitions]
    :as snapshot}
   k]
  (let [{:keys [measure of by]} (get indicator-definitions k)]
    (cond
      measure (get-in state [::sim/indicators k])
      by (apply by bucket (map (partial value snapshot) (as-vector of))))))

(defn values
  "The indicators called `ks` in `snapshot`, by name. Of numbers, they are a map of criteria, as compared by
  `auto-opti.crit-comp`."
  [snapshot ks]
  (into {} (map (fn [k] [k (value snapshot k)])) ks))

;; ********************************************************************************
;; Names: the indicators as data
;; ********************************************************************************

(def registry
  "The functions the indicators written as data can name, to extend with those of a model, e.g.
  `(assoc-in registry [:measures :high-score] high-score)`. A name alone is the function itself; a vector of a name and
  its parameters is what the function returns, called with them: `[:queue-length :m1]` is `(queue-length :m1)`.

  * `:measures`, for `:measure`;
  * `:tb-vars`, for `:tb-var`, always called, as an indicator needs an empty time-based variable;
  * `:operations`, for `:by`."
  {:measures {:passages passages
              :seizures seizures
              :consumed-items consumed-items
              :available-items available-items
              :occupation-rate occupation-rate
              :queue-length queue-length
              :waiting waiting}
   ;; Stored in the order of the dates, as they are measured
   :tb-vars {:latest opt-tb-var/tb-var-latest-appended
             :cumulative opt-tb-var/tb-var-cumulative-appended}
   :operations {:filtered filtered
                :mean mean
                :total total
                :area area
                :throughput throughput
                :mean-duration mean-duration
                :ratio ratio}})

(def ^:private kinds
  "Where each key of a definition finds its functions in a registry."
  {:measure :measures
   :tb-var :tb-vars
   :by :operations})

(defn- resolve-name
  [registry k reference]
  (let [[function-name & parameters] (as-vector reference)
        f (get-in registry [(kinds k) function-name])]
    (if (or (seq parameters) (= :tb-var k)) (apply f parameters) f)))

(defn- unknown-name-doc
  [registry indicator-name definition]
  (some (fn [[k kind]]
          (let [reference (get definition k)]
            (when-not (or (nil? reference) (get-in registry [kind (first (as-vector reference))]))
              ["The indicator `%s` names `%s`, the known %s are `%s`"
               indicator-name
               reference
               (name kind)
               (vec (keys (get registry kind)))])))
        kinds))

(defn from-names
  "The indicators to give to [[track]], from the `indicators` written as data: each name is replaced by the function of
  the `registry`, as this one [[registry]].

  Returns `nil` and logs a warning when a name is unknown."
  [registry indicators]
  (when (sim-anomalies/none? (definitions-anomalies indicators (partial unknown-name-doc registry))
                             `from-names)
    (update-vals indicators
                 (fn [definition]
                   (reduce (fn [definition k]
                             (cond-> definition
                               (some? (get definition k)) (update k #(resolve-name registry k %))))
                           definition
                           (keys kinds))))))

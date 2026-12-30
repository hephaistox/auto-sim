(ns auto-sim.indicators-prop-test
  "Property tests of the indicators (REQ-STAT-001, AC-039-03; #14): measured while the simulation runs, they are the ones
  computed afterwards from its trajectory, date by date."
  (:require
   [auto-opti.tb-var                 :as opt-tb-var]
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.model-generators :as sim-gen]
   [auto-sim.engine.rc.resource      :as sim-rc-resource]
   [auto-sim.engine.scheduler        :as sim-engine]
   [auto-sim.indicators              :as sut]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]))

(defn- indicators
  "The indicators, seen from date `from`"
  [from]
  {:passages {:measure [:passages :t0]
              :tb-var :cumulative}
   :consumed {:measure [:consumed-items :r0]
              :tb-var :latest}
   :queue {:measure [:queue-length :r0]
           :tb-var :latest}
   :waiting {:measure [:waiting :r0]
             :tb-var :latest}
   :warm-passages {:of :passages
                   :by [:filtered from nil]}
   :warm-consumed {:of :consumed
                   :by [:filtered from nil]}
   :warm-queue {:of :queue
                :by [:filtered from nil]}
   :nb-passages {:of :warm-passages
                 :by :total}
   :mean-consumed {:of :warm-consumed
                   :by :mean}
   :mean-queue {:of :warm-queue
                :by :mean}})

(defn- tracked
  ([model-data] (tracked model-data 0))
  ([model-data from]
   (sut/track (sim-gen/->model model-data) (sut/from-names sut/registry (indicators from)))))

(defn- value-at-dates
  "`(f state)` once the events of each date of `[from;to[` are executed, read from the `trajectory`"
  [trajectory f from to]
  (for [date (range from to)]
    (->> trajectory
         (take-while #(<= (::sim/bucket %) date))
         last
         ::sim/state
         f)))

(defn- close? [x y] (< (abs (- x y)) 1e-9))

(defspec indicators-are-the-ones-of-the-trajectory-test
         300
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [model (tracked model-data)]
                         (= (get-in (sim-engine/continue model) [::sim/state ::sim/indicators])
                            (sut/recompute (sim-gen/trajectory model))))))

(defspec
 readings-are-computed-date-by-date-test
 300
 (prop/for-all
  [model-data (sim-gen/gen-model-data) from (gen/choose 0 8)]
  (let [trajectory (sim-gen/trajectory (tracked model-data from))
        {::sim/keys [bucket past-events]
         :as snapshot}
        (last trajectory)
        resource #(get-in % [::sim/resource :r0])
        mean?
        (fn [indicator-name f]
          (let [values (value-at-dates trajectory f from bucket)
                mean (sut/value snapshot indicator-name)]
            (if (empty? values) (nil? mean) (close? mean (/ (reduce + values) (count values))))))]
    (and (mean? :mean-consumed (comp sim-rc-resource/nb-consumed-resources resource))
         (mean? :mean-queue (comp count ::sim/queue resource))
         (= (count (filter #(and (= :t0 (::sim/type %)) (<= from (::sim/bucket %))) past-events))
            (sut/value snapshot :nb-passages))))))

(defspec waits-make-the-area-of-the-queue-test
         300
         (prop/for-all
          [model-data (sim-gen/gen-model-data)]
          (let [{::sim/keys [bucket]
                 :as snapshot}
                (sim-engine/continue (tracked model-data))
                at (fn [k date] (opt-tb-var/get-measure (sut/value snapshot k) date))
                waits (sut/durations (opt-tb-var/stays (sut/value snapshot :waiting) 0 (inc bucket))
                                     0
                                     bucket)
                area (* bucket (or (sut/value snapshot :mean-queue) 0))]
            (and (every? #(= (at :queue %) (count (at :waiting %))) (range (inc bucket)))
                 (if (empty? (at :waiting bucket))
                   (close? (reduce + waits) area)
                   (<= (reduce + waits) (+ area 1e-9)))))))

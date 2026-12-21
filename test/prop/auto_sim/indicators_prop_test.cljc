(ns auto-sim.indicators-prop-test
  "Property tests of the indicators (REQ-STAT-001, AC-039-03; #14): measured while the simulation runs, they are the ones
  computed afterwards from its trajectory, date by date."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.model-generators :as sim-gen]
   [auto-sim.engine.rc.resource      :as sim-rc-resource]
   [auto-sim.engine.scheduler        :as sim-engine]
   [auto-sim.indicators              :as sut]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]))

(def ^:private definitions
  {:passages (sut/passages :t0)
   :consumed (sut/consumed-items :r0)
   :queue (sut/queue-length :r0)
   :wait (sut/waits :r0)})

(defn- tracked [model-data] (sut/track (sim-gen/->model model-data) definitions))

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
                            (sut/recompute definitions (sim-gen/trajectory model))))))

(defspec
 readings-are-computed-date-by-date-test
 300
 (prop/for-all
  [model-data (sim-gen/gen-model-data) from (gen/choose 0 8)]
  (let [trajectory (sim-gen/trajectory (tracked model-data))
        {::sim/keys [bucket past-events]
         :as snapshot}
        (last trajectory)
        indicator (partial sut/indicator snapshot)
        resource #(get-in % [::sim/resource :r0])
        mean?
        (fn [indicator-name f]
          (let [values (value-at-dates trajectory f from bucket)
                mean (sut/mean (indicator indicator-name) from bucket)]
            (if (empty? values) (nil? mean) (close? mean (/ (reduce + values) (count values))))))]
    (and (mean? :consumed (comp sim-rc-resource/nb-consumed-resources resource))
         (mean? :queue (comp count ::sim/queue resource))
         (= (count (filter #(and (= :t0 (::sim/type %)) (<= from (::sim/bucket %))) past-events))
            (if (<= from bucket) (sut/total (indicator :passages) from bucket) 0))))))

(defspec total-wait-is-the-area-of-the-queue-test
         300
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [{::sim/keys [bucket]
                              :as snapshot}
                             (sim-engine/continue (tracked model-data))
                             {:keys [stays present]} (sut/indicator snapshot :wait)
                             still-waiting (for [begun (vals present) from begun] (- bucket from))]
                         (close? (reduce + (concat still-waiting (sut/durations stays 0 bucket)))
                                 (* bucket
                                    (or (sut/mean (sut/indicator snapshot :queue) 0 bucket) 0))))))

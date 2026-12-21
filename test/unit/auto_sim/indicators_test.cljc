(ns auto-sim.indicators-test
  (:require
   [auto-opti                               :as-alias opti]
   [auto-opti.crit-comp                     :as opt-crit-comp]
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.discrete-event          :as sim-engine]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.event-ordering          :as sim-ordering]
   [auto-sim.engine.rc                      :as sim-rc]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo]]
   [auto-sim.indicators                     :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def ^:private definitions
  {:starts (sut/passages :start)
   :served (sut/seizures :m)
   :occupation (sut/occupation-rate :m)
   :consumed (sut/consumed-items :m)
   :available (sut/available-items :m)
   :queue (sut/queue-length :m)
   :wait (sut/waits :m)})

(defn- model
  "A machine busy `pt` for each of the 3 entities, arriving at 0, 2 and 4"
  [pt]
  (-> #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
             :event-registry
             {:arrive (fn [event-return event bucket]
                        (->
                          event-return
                          (sim-entity/schedule-entity-every event bucket ::product {})
                          (sim-entity/schedule-new-entity event bucket {::sim/type :seize} bucket)))
              :seize (fn [event-return event bucket]
                       (sim-rc/seize event-return event bucket :m 1 {::sim/type :start} :high))
              :start
              (fn [event-return event bucket]
                (sim-entity/schedule event-return event bucket {::sim/type :end} (+ bucket pt)))
              :end (fn [event-return event bucket]
                     (-> event-return
                         (sim-rc/dispose event
                                         bucket
                                         :m
                                         1
                                         fifo
                                         (sim-rc-consumption/compare-by-order [:high]))
                         (sim-entity/evt-sink event bucket)))}}
      (sim-engine/initial-snapshot 0 {} [(sim-entity/create-entities-evt 0 3 2 :arrive)])
      (sim-rc/define-resource nil nil :m {})))

(defn- run [pt] (sim-engine/continue (sut/track (model pt) definitions)))

;; With a processing time of 3: served at 0, 3 and 6, disposed at 3, 6 and 9, waiting in [2;3[ and [4;6[

(deftest track-test
  (let [snapshot (run 3)
        indicator (partial sut/indicator snapshot)]
    (is (= [::sim/no-future-events] (mapv ::sim/id (::sim/stopping-criteria snapshot))))
    (is (= 9 (::sim/bucket snapshot)))
    (is (= [3 1 2]
           [(sut/total (indicator :starts) 0 9)
            (sut/total (indicator :starts) 0 2)
            (sut/total (indicator :starts) 3 6)])
        "The dates of the period are included")
    (is (= 3 (sut/total (indicator :served) 0 9)))
    (is (= (/ 1.0 3) (sut/throughput (indicator :served) 0 9)))
    (is (= [1.0 1.0 0.0]
           [(sut/mean (indicator :occupation) 0 9)
            (sut/mean (indicator :consumed) 0 9)
            (sut/mean (indicator :available) 0 9)]))
    (is (= [(/ 3.0 9) 0.5 1.0]
           [(sut/mean (indicator :queue) 0 9)
            (sut/mean (indicator :queue) 3 7)
            (sut/mean (indicator :queue) 4 6)])
        "The mean is weighted by the time")
    (is (= [0 1 0 1 1 0] (mapv #(sut/value-at (indicator :queue) %) [1 2 3 4 5 6])))
    (is (= [{:key 2
             :from 2
             :to 3}
            {:key 3
             :from 4
             :to 6}]
           (:stays (indicator :wait))))
    (is (= [{:key 1
             :from 0
             :to 3}
            {:key 2
             :from 2
             :to 6}
            {:key 3
             :from 4
             :to 9}]
           (sort-by :key (sut/sojourns snapshot))))
    (is (= [3 4.0] ((juxt :n :mean) (sut/aggregate-durations (sut/sojourns snapshot) 0 9))))))

(deftest warm-up-test
  (let [snapshot (run 3)]
    (is (= [4 5] (sort (sut/durations (sut/sojourns snapshot) 1 9)))
        "The entities created during the warm-up are ignored")
    (is (= {:starts 2
            :served 2
            :wait 2.0}
           (select-keys (sut/summary snapshot 3) [:starts :served :wait])))
    (is (nil? (:wait (sut/summary snapshot 5))) "Nobody has begun to wait after this date")
    (is (nil? (sut/mean (sut/indicator snapshot :queue) 9 9)) "No time has passed")))

(deftest criteria-test
  (let [compare-solutions (opt-crit-comp/crit-comp-fn #::opti{:crit-comp-name :weighted-sum
                                                              :weights {:queue 1}})]
    (is (= :better (compare-solutions (sut/summary (run 2) 0) (sut/summary (run 3) 0)))
        "A summary is compared by auto-opti as is")))

(deftest recompute-test
  (let [trajectory (->> (sut/track (model 3) definitions)
                        (iterate #(sim-engine/run-iteration % (inc (::sim/iteration %))))
                        (take 20))]
    (is (= (get-in (last trajectory) [::sim/state ::sim/indicators])
           (sut/recompute definitions trajectory)
           (get-in (run 3) [::sim/state ::sim/indicators])))))

(deftest stay-twice-test
  (let [definitions {:stay (sut/stay [:there] identity)}
        snapshot (fn [i there]
                   #::sim{:iteration i
                          :bucket (* 10 i)
                          :past-events []
                          :state {:there there}})]
    (is (= {:kind :stay
            :present {:a [40]}
            :stays [{:key :a
                     :from 0
                     :to 20}
                    {:key :a
                     :from 10
                     :to 30}]}
           (:stay (sut/recompute definitions (map-indexed snapshot [[:a] [:a :a] [:a] [] [:a]]))))
        "The first stay begun is the first one ended")))

(deftest anomalies-test
  (is (= [] (sut/anomalies definitions)))
  (is (= [:a :b]
         (mapv :indicator-name
               (sut/anomalies {:a nil
                               :b (sut/level :not-a-path count)}))))
  (is (= [::sim/indicators-wrong] (mapv ::sim/id (sut/anomalies nil))))
  (is (nil? (sut/track (model 3) {:a nil})) "Nothing is tracked (#61)"))

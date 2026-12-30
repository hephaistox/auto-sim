(ns auto-sim.indicators-test
  (:require
   [auto-opti                               :as-alias opti]
   [auto-opti.crit-comp                     :as opt-crit-comp]
   [auto-opti.tb-var                        :as opt-tb-var]
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.event-ordering          :as sim-ordering]
   [auto-sim.engine.rc                      :as sim-rc]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo]]
   [auto-sim.engine.scheduler               :as sim-engine]
   [auto-sim.indicators                     :as sut]
   #?(:clj [clojure.edn :as edn]
      :cljs [cljs.reader :as edn])
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def ^:private indicators
  {:starts {:measure [:passages :start]
            :tb-var :cumulative}
   :served {:measure [:seizures :m]
            :tb-var :cumulative}
   :occupation {:measure [:occupation-rate :m]
                :tb-var :latest}
   :consumed {:measure [:consumed-items :m]
              :tb-var :latest}
   :available {:measure [:available-items :m]
               :tb-var :latest}
   :queue {:measure [:queue-length :m]
           :tb-var :latest}
   :waiting {:measure [:waiting :m]
             :tb-var :latest}
   :nb-starts {:of :starts
               :by :total}
   :throughput {:of :served
                :by :throughput}
   :mean-occupation {:of :occupation
                     :by :mean}
   :mean-consumed {:of :consumed
                   :by :mean}
   :mean-available {:of :available
                    :by :mean}
   :mean-queue {:of :queue
                :by :mean}
   :area-queue {:of :queue
                :by :area}
   :mean-wait {:of :waiting
               :by :mean-duration}
   :warm-starts {:of :starts
                 :by [:filtered 3 nil]}
   :nb-warm-starts {:of :warm-starts
                    :by :total}
   :warm-throughput {:of :warm-starts
                     :by :throughput}
   :warm-queue {:of :queue
                :by [:filtered 4 6]}
   :mean-warm-queue {:of :warm-queue
                     :by :mean}
   :warm-waiting {:of :waiting
                  :by [:filtered 3 nil]}
   :mean-warm-wait {:of :warm-waiting
                    :by :mean-duration}
   :late-waiting {:of :waiting
                  :by [:filtered 5 nil]}
   :no-warm-wait {:of :late-waiting
                  :by :mean-duration}
   :starts-by-served {:of [:nb-starts :throughput]
                      :by :ratio}})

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

(defn- tracked [pt] (sut/track (model pt) (sut/from-names sut/registry indicators)))

(defn- run [pt] (sim-engine/continue (tracked pt)))

;; With a processing time of 3: served at 0, 3 and 6, disposed at 3, 6 and 9, waiting in [2;3[ and [4;6[

(deftest measured-test
  (let [snapshot (run 3)
        at-dates (fn [k] (opt-tb-var/get-measures (sut/value snapshot k) (range 10)))]
    (is (= [::sim/no-future-events] (mapv ::sim/id (::sim/stopping-criteria snapshot))))
    (is (= 9 (::sim/bucket snapshot)))
    (is (= [1 1 1 2 2 2 3 3 3 3] (at-dates :starts) (at-dates :served)) "A running total")
    (is (= [0 0 1 0 1 1 0 0 0 0] (at-dates :queue)) "A level, lasting until the next one")
    (is (= [1 1 1 1 1 1 1 1 1 0] (at-dates :consumed)))
    (is (= [[] [] [2] [] [3] [3] [] [] [] []] (at-dates :waiting)))
    (is (= [{:key 2
             :from 2
             :to 3}
            {:key 3
             :from 4
             :to 6}]
           (opt-tb-var/stays (sut/value snapshot :waiting) 0 10)))))

(deftest composed-test
  (is (= {:nb-starts 3
          :throughput (/ 1.0 3)
          :mean-occupation 1.0
          :mean-consumed 1.0
          :mean-available 0.0
          :mean-queue (/ 3.0 9)
          :area-queue 3
          :mean-wait 1.5
          :starts-by-served 9.0}
         (sut/values (run 3)
                     [:nb-starts
                      :throughput
                      :mean-occupation
                      :mean-consumed
                      :mean-available
                      :mean-queue
                      :area-queue
                      :mean-wait
                      :starts-by-served]))
      "The means are weighted by the time")
  (is (nil? (sut/value (run 3) :unknown))))

(deftest warm-up-test
  (is (= {:nb-warm-starts 2
          :warm-throughput (/ 2.0 6)
          :mean-warm-queue 1.0
          :mean-warm-wait 2.0
          :no-warm-wait nil}
         (sut/values
          (run 3)
          [:nb-warm-starts :warm-throughput :mean-warm-queue :mean-warm-wait :no-warm-wait]))
      "What comes before is ignored, but the level at the beginning of the period is known")
  (is (= [4 5] (sort (sut/durations (sut/sojourns (run 3)) 1 9)))
      "The entities created during the warm-up are ignored"))

(deftest initial-level-test
  (let [snapshot (tracked 3)]
    (is (= [1 0] (map #(opt-tb-var/get-measure (sut/value snapshot %) 0) [:available :queue]))
        "A level is known before the first event")
    (is (nil? (sut/value snapshot :mean-queue)) "No time has passed")))

(deftest sojourns-test
  (let [snapshot (run 3)]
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

(defn- late-start
  [{::sim/keys [type bucket]} _before _after]
  (when (and (= :start type) (< 2 bucket)) bucket))

(defn- twice [_end x] (* 2 x))

(deftest functions-test
  (let [snapshot (-> (model 3)
                     (sut/track {:late {:measure late-start
                                        :tb-var (opt-tb-var/tb-var-latest-appended)}
                                 :queue {:measure (sut/queue-length :m)
                                         :tb-var (opt-tb-var/tb-var-latest-appended)}
                                 :nb {:measure (sut/passages :start)
                                      :tb-var (opt-tb-var/tb-var-cumulative-appended)}
                                 :warm-queue {:of :queue
                                              :by (sut/filtered 4 6)}
                                 :mean-queue {:of :warm-queue
                                              :by sut/mean}
                                 :nb-total {:of :nb
                                            :by sut/total}
                                 :twice {:of :nb-total
                                         :by twice}})
                     sim-engine/continue)]
    (is (= [nil nil nil 3 3 3 6 6 6 6]
           (opt-tb-var/get-measures (sut/value snapshot :late) (range 10)))
        "No registry is needed; nothing is stored for `nil`")
    (is (= {:mean-queue 1.0
            :twice 6}
           (sut/values snapshot [:mean-queue :twice])))))

(deftest from-names-test
  (let [registry (-> sut/registry
                     (assoc-in [:measures :late-start] late-start)
                     (assoc-in [:operations :twice] twice))]
    (is (= {:late {:measure late-start
                   :tb-var (opt-tb-var/tb-var-latest-appended)}
            :zero {:measure late-start
                   :tb-var (opt-tb-var/tb-var-latest-appended 0)}
            :double {:of :late
                     :by twice}}
           (sut/from-names registry
                           {:late {:measure :late-start
                                   :tb-var :latest}
                            :zero {:measure :late-start
                                   :tb-var [:latest 0]}
                            :double {:of :late
                                     :by :twice}}))
        "The names are replaced by the functions, those of the model included")
    (doseq [wrong [nil
                   {:measure :unknown
                    :tb-var :latest}
                   {:measure :late-start
                    :tb-var [:unknown 0]}
                   {:of :late
                    :by [:unknown 3]}]]
      (is (nil? (sut/from-names registry {:wrong wrong})) (pr-str wrong)))
    (is (nil? (sut/from-names registry nil)))))

(deftest data-test
  (is (= indicators (edn/read-string (pr-str indicators)))
      "The indicators are data: they can be written in a file"))

(deftest criteria-test
  (let [compare-solutions (opt-crit-comp/crit-comp-fn #::opti{:crit-comp-name :weighted-sum
                                                              :weights {:mean-queue 1}})
        criteria #(sut/values (run %) [:mean-queue])]
    (is (= :better (compare-solutions (criteria 2) (criteria 3)))
        "The values are compared by auto-opti as is")))

(deftest recompute-test
  (let [trajectory (->> (tracked 3)
                        (iterate #(sim-engine/run-iteration % (inc (::sim/iteration %))))
                        (take 20))]
    (is (= (get-in (last trajectory) [::sim/state ::sim/indicators])
           (sut/recompute trajectory)
           (get-in (run 3) [::sim/state ::sim/indicators])))))

(deftest anomalies-test
  (is (= [] (sut/anomalies (sut/from-names sut/registry indicators))))
  (is (= [::sim/indicators-wrong] (mapv ::sim/id (sut/anomalies nil))))
  (let [right {:measure (sut/queue-length :m)
               :tb-var (opt-tb-var/tb-var-latest-appended)}]
    (doseq [wrong [nil
                   {}
                   (dissoc right :tb-var)
                   (dissoc right :measure)
                   (assoc right :measure :queue-length)
                   (assoc right :measure {})
                   (assoc right :tb-var :latest)
                   (assoc right :of :right :by sut/mean)
                   (assoc right :by sut/mean)
                   {:of :right}
                   {:by sut/mean}
                   {:of :right
                    :by :mean}
                   {:of [:right :unknown]
                    :by sut/ratio}
                   {:of :wrong
                    :by sut/mean}]]
      (is (= [:wrong]
             (mapv :indicator-name
                   (sut/anomalies {:right right
                                   :wrong wrong})))
          (pr-str wrong))))
  (is (= 2
         (count (sut/anomalies {:a {:of :b
                                    :by sut/mean}
                                :b {:of :a
                                    :by sut/mean}})))
      "Composed of each other")
  (is (nil? (sut/track (model 3) {:a nil})) "Nothing is tracked (#61)"))

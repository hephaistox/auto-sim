(ns auto-sim.random-delay-test
  (:require
   [auto-opti                         :as-alias opti]
   [auto-sim                          :as-alias sim]
   [auto-sim.alea                     :as sim-alea]
   [auto-sim.engine.event-ordering    :as sim-ordering]
   [auto-sim.engine.pilot             :as sim-pilot]
   [auto-sim.engine.scheduler         :as sim-engine]
   [auto-sim.engine.stopping-criteria :as sim-sc]
   [auto-sim.random-delay             :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- duration
  [params]
  (sim-alea/distribution params (sim-alea/prng #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")))

(def ^:private event
  #::sim{:type :a
         :entity-id 1
         :bucket 3})

(deftest replay-test
  (is (= {::sim/future-events [(assoc event ::sim/bucket 7)]} (sut/replay {} event 3 4))
      "A number is a constant duration")
  (is (= {::sim/future-events [(assoc event ::sim/bucket 3)]} (sut/replay {} event 3 0)))
  (let [why (fn [duration]
              (let [event-return (sut/replay {} event 3 duration)]
                [(mapv ::sim/why (::sim/errors event-return)) (::sim/future-events event-return)]))
        refused [[::sim/random-delay-wrong] nil]]
    (is (= refused (why -1)) "Never in the past")
    (is (= refused (why 1.5)) "The dates are integers")
    (is (= refused (why nil)) "A distribution not built")))

(deftest schedule-test
  (is (= {::sim/future-events [#::sim{:type :b
                                      :entity-id 1
                                      :bucket 7}]}
         (sut/schedule {} event 3 {::sim/type :b} 4))
      "The new event is for the same entity"))

(deftest evt-replay-test
  (let [buckets (fn []
                  (->> (sim-engine/initial-snapshot
                        #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                               :event-registry
                               {:breakdown
                                (sut/evt-replay
                                 (fn [event-return _ _]
                                   (update-in event-return [::sim/state :nb] (fnil inc 0)))
                                 (duration #::opti{:dstb-name :exponential-integer
                                                   :rate 0.1}))}}
                        0
                        {}
                        [#::sim{:type :breakdown
                                :bucket 0}])
                       (#(sim-engine/run-iteration % 9))
                       ((juxt (comp :nb ::sim/state)
                              (comp (partial mapv ::sim/bucket) ::sim/past-events)))))]
    (is (= [8 [0 6 19 25 55 57 59 70]] (buckets)) "The same dates on every platform (REQ-NFR-001)")
    (is (= (buckets) (buckets)) "The same seed draws the same dates")))

(deftest replay-from-a-former-snapshot-test
  (let [prng (sim-alea/prng #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")
        time-between (sim-alea/distribution #::opti{:dstb-name :exponential-integer
                                                    :rate 0.1}
                                            prng)
        end (-> #::sim{:prng prng
                       :sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                       :event-registry {:breakdown (sut/evt-replay (fn [event-return _ _]
                                                                     event-return)
                                                                   time-between)}}
                (sim-engine/initial-snapshot 0
                                             {}
                                             [#::sim{:type :breakdown
                                                     :bucket 0}])
                (sim-sc/stop-bucket 70)
                (sim-pilot/start 3)
                sim-pilot/fast-forward)
        buckets #(mapv ::sim/bucket (::sim/past-events (sim-pilot/current %)))]
    (is (= [0 6 19 25 55 57 59 70] (buckets end)) "The dates of the seed")
    (is (= (buckets end)
           (-> end
               sim-pilot/rewind
               sim-pilot/fast-forward
               buckets))
        "Going back then forward again, the same durations")))

(ns auto-sim.engine.pilot-test
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.alea                     :as sim-alea]
   [auto-sim.engine.event-ordering    :as sim-ordering]
   [auto-sim.engine.event-queue       :as sim-queue]
   [auto-sim.engine.pilot             :as sut]
   [auto-sim.engine.scheduler         :as sim-engine]
   [auto-sim.engine.stopping-criteria :as sim-sc]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

(defn- tick
  "Counts in the state; schedules the next tick 10 later, up to bucket 40."
  [{::sim/keys [state future-events]} _ bucket]
  #::sim{:state (update state :n (fnil inc 0))
         :future-events (cond-> future-events
                          (< bucket 40) (sim-queue/plan #::sim{:type :tick
                                                               :bucket (+ 10 bucket)}))})

(def model
  (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields
                                                                    ::sim/bucket))
                                      :event-registry {:tick tick}}
                               0
                               {}
                               [#::sim{:type :tick
                                       :bucket 0}]))

(defn- shown
  [pilot]
  (let [s (sut/current pilot)] [(::sim/iteration s) (get-in s [::sim/state :n])]))

(deftest step-test
  (let [p (sut/start model)]
    (is (= [1 nil] (shown p)) "Starts on the initial snapshot")
    (is (= [2 1] (shown (sut/step p))) "One step executes one event")
    (is (= [4 3]
           (shown (-> p
                      sut/step
                      sut/step
                      sut/step)))
        "Steps chain")
    (is (= [6 5] (shown (nth (iterate sut/step p) 10)))
        "Stepping after the end stays on the last snapshot")
    (is (sut/at-end? (nth (iterate sut/step p) 10)) "The end is known")
    (is (nil? (::sim/stopping-definition (sut/current (sut/step p))))
        "No temporary stopping criterion is left (#63)")))

(deftest back-test
  (let [p (-> (sut/start model)
              sut/step
              sut/step
              sut/step)]
    (is (= [3 2] (shown (sut/back p))) "Back shows the previous snapshot")
    (is (= [1 nil] (shown (sut/rewind p))) "Rewind shows the first snapshot")
    (is (sut/at-start? (-> p
                           sut/back
                           sut/back
                           sut/back
                           sut/back))
        "Back stops at the first snapshot")
    (is (= 4
           (count (::sim/history (-> p
                                     sut/back
                                     sut/step))))
        "Going forward reuses the history")
    (is (= [4 3]
           (shown (-> p
                      sut/back
                      sut/step)))
        "and shows the next snapshot")))

(deftest advance-test
  (let [p (sut/start model)]
    (is (= [4 3] (shown (sut/advance-to-iteration p 4))) "Advance to an iteration")
    (is (= [2 1]
           (shown (-> p
                      (sut/advance-to-iteration 4)
                      (sut/advance-to-iteration 2))))
        "Go back to an iteration of the history")
    (testing "Advance to a bucket executes every event dated up to it, none after (#63)"
      (is (= 3 (get-in (sut/current (sut/advance-to-bucket p 25)) [::sim/state :n])))
      (is (= 30
             (-> (sut/advance-to-bucket p 25)
                 sut/current
                 ::sim/future-events
                 sim-queue/next-event
                 ::sim/bucket))))
    (is (= [2 1]
           (shown (-> p
                      (sut/advance-to-bucket 25)
                      (sut/advance-to-bucket 5))))
        "Go back to a bucket of the history")
    (is (= [6 5] (shown (sut/fast-forward p))) "Fast forward runs to the end")
    (is (= [3 2] (shown (sut/fast-forward p 3))) "Fast forward can be bounded")))

(deftest model-stop-test
  (let [endless (fn [event-return event bucket]
                  (update event-return
                          ::sim/future-events
                          sim-queue/plan
                          (assoc event ::sim/bucket (inc bucket))))
        p (-> (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields
                                                                                ::sim/bucket))
                                                  :event-registry {:tick endless}}
                                           0
                                           {}
                                           [#::sim{:type :tick
                                                   :bucket 0}])
              (sim-sc/stop-bucket 4)
              sut/start
              sut/fast-forward)]
    (is (= 4 (::sim/bucket (sut/current p))) "Every event up to the horizon is executed")
    (is (sut/at-end? p)
        "A stop-bucket of the model ends the simulation, although an event is still planned")))

(deftest replay-test
  (let [draw-evt
        (fn [{::sim/keys [prng]
              :as event-return}
             event
             bucket]
          (-> event-return
              (update-in [::sim/state :draws] conj (sim-alea/as-double prng 0 1))
              (update ::sim/future-events sim-queue/plan (assoc event ::sim/bucket (inc bucket)))))
        seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"
        model (-> #::sim{:prng (sim-alea/prng seed)
                         :sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                         :event-registry {:draw draw-evt}}
                  (sim-engine/initial-snapshot 0
                                               {:draws []}
                                               [#::sim{:type :draw
                                                       :bucket 0}])
                  (sim-sc/stop-bucket 9))
        expected (let [p (sim-alea/prng seed)] (vec (repeatedly 10 #(sim-alea/as-double p 0 1))))
        draws #(get-in (sut/current %) [::sim/state :draws])
        end (sut/fast-forward (sut/start model))]
    (is (= expected (draws end)) "The draws are the ones of the seed")
    (is (= expected (draws (sut/fast-forward (sut/start model)))) "Run again, the same draws")
    (is (= (take 4 expected) (draws (sut/advance-to-bucket end 3)))
        "Going back computes again from the start, with the same draws")
    (is (= (take 6 expected)
           (-> (sut/start model)
               (sut/advance-to-bucket 3)
               sut/step
               sut/rewind
               (sut/advance-to-iteration 7)
               draws))
        "and whatever the way to a snapshot")))

(deftest max-history-test
  (let [p (nth (iterate sut/step (sut/start model 3)) 4)]
    (is (= 3 (count (::sim/history p))) "The history is bounded")
    (is (= [5 4] (shown p)) "The shown snapshot is the last one")
    (is (= [3 2] (shown (sut/rewind p))) "The oldest snapshots are dropped")))

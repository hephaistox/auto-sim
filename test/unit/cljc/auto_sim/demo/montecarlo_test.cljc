(ns auto-sim.demo.montecarlo-test
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-sim                       :as-alias sim]
   [auto-sim.demo.montecarlo       :as sut]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.pilot          :as sim-pilot]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(deftest draw-point-test
  (let [{::sut/keys [x y distance in?]} (sut/draw-point #uuid
                                                         "e85427c1-ed25-4ed4-9b11-52238d268265")]
    (is (and (<= -1 x 1) (<= -1 y 1)) "The point is in the square")
    (is (= in? (< distance 1)) "Green when in the circle"))
  (is (= (sut/draw-point #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")
         (sut/draw-point #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"))
      "Same seed, same point"))

(deftest estimation-test
  (let [points (sut/points (sim-engine/continue (sut/model sut/master-seed 1000)))
        {:keys [mean ci]} (peek (sut/estimates points))]
    (is (= 1000 (count points)) "One point per replication")
    (is (< 2.9 mean 3.4) "The estimation is close to π")
    (is (<= (first ci) opt-maths/PI (second ci)) "π is in the confidence interval")))

(deftest pilot-test
  (let [p (-> (sim-pilot/start (sut/model sut/master-seed 20))
              (sim-pilot/advance-to-iteration 11))]
    (is (= 10 (count (sut/points (sim-pilot/current p))))
        "The iteration k+1 shows k replications")))

(deftest story-test
  (is (= 0 (sut/slice-index 0)))
  (is (= 1 (sut/slice-index 10)))
  (is (= 1 (sut/slice-index 49)))
  (is (= (dec (count sut/story)) (sut/slice-index 1000))))

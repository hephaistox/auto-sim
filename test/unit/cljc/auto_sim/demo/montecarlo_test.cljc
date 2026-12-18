(ns auto-sim.demo.montecarlo-test
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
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
  (let [snapshot (sim-engine/continue (sut/model sut/master-seed 1000))
        {:keys [green red]} (sut/indicator snapshot)
        {:keys [mean ci]} (sut/estimate green (+ green red))]
    (is (= 1000 (count (sut/points snapshot))) "One dart per date")
    (is (= (* 4.0 (/ green 1000)) mean) "The estimation is 4 × green / darts")
    (is (< 2.9 mean 3.4) "The estimation is close to π")
    (is (<= (first ci) opt-maths/PI (second ci)) "π is in the confidence interval")))

(deftest pilot-test
  (let [p (-> (sim-pilot/start (sut/model sut/master-seed 20))
              (sim-pilot/advance-to-iteration 11))]
    (is (= 10 (count (sut/points (sim-pilot/current p))))
        "The iteration k+1 shows k replications")))

(deftest simulation-test
  (let [snapshot (sim-engine/continue (sut/model sut/master-seed 50))
        points (sut/points snapshot)]
    (is (= 49 (::sim/bucket snapshot)) "One dart per date, from 0")
    (is (= {:green (count (filter ::sut/in? points))
            :red (count (remove ::sut/in? points))}
           (sut/indicator snapshot))
        "The indicator counts the green and red darts")
    (is
     (= 8 (sut/green-at snapshot 9))
     "8 green darts out of the 10 first ones, as the story tells, read from the indicator at date 9")
    (is (= (map #(count (filter ::sut/in? (take (inc %) points))) (range 50))
           (map #(sut/green-at snapshot %) (range 50)))
        "The indicator gives the green darts up to each date")
    (is (= (sut/draw-point (sim-alea/child-seed sut/master-seed 7)) (points 7))
        "The dart of a date is drawn with the child of the master seed numbered by the date")))

(deftest master-seed-test
  (let [[first-point second-point] (sut/points (sim-engine/continue (sut/model sut/master-seed 2)))]
    (is (::sut/in? first-point) "The story shows a green point first")
    (is (not (::sut/in? second-point)) "then a red one")))

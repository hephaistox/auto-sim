(ns auto-sim.demo.montecarlo-test
  (:require
   [auto-opti.maths           :as opt-maths]
   [auto-opti.tb-var          :as opt-tb-var]
   [auto-sim                  :as-alias sim]
   [auto-sim.demo.montecarlo  :as sut]
   [auto-sim.engine.pilot     :as sim-pilot]
   [auto-sim.engine.scheduler :as sim-engine]
   [auto-sim.indicators       :as sim-indicators]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- run [n] (sim-engine/continue (sut/model sut/master-seed n)))

(defn- read-all
  "The values of the indicator `k` at each date of `snapshot`."
  [snapshot k]
  (opt-tb-var/get-measures (sim-indicators/value snapshot k) (range (sut/nb-darts snapshot))))

(deftest simulation-test
  (let [snapshot (run 50)
        darts (read-all snapshot ::sut/darts)]
    (is (= [50 49] [(sut/nb-darts snapshot) (::sim/bucket snapshot)]) "One dart per date, from 0")
    (is (= 50 (count (distinct darts))) "Each one is new")
    (is (every? (fn [{::sut/keys [x y distance in?]}]
                  (and (<= -1 x)
                       (< x 1)
                       (<= -1 y)
                       (< y 1)
                       (< (abs (- (* distance distance) (+ (* x x) (* y y)))) 1e-9)
                       (= in? (< distance 1))))
                darts))
    (is (= (rest (reductions #(if (::sut/in? %2) (inc %1) %1) 0 darts))
           (read-all snapshot ::sut/greens))
        "The indicator gives the green darts up to each date"))
  (is (= 0 (sut/nb-darts (run 0))) "No dart asked, none thrown"))

(deftest estimation-test
  (let [green (peek (read-all (run 1000) ::sut/greens))
        {:keys [mean ci]} (sut/estimate green 1000)]
    (is (= (* 4.0 (/ green 1000)) mean) "The estimation is 4 × green / darts")
    (is (< 2.9 mean 3.4) "The estimation is close to π")
    (is (<= (first ci) opt-maths/PI (second ci)) "π is in the confidence interval")))

(deftest pilot-test
  (let [at #(sim-pilot/current (sim-pilot/advance-to-iteration %1 %2))
        p (sim-pilot/start (sut/model sut/master-seed 20))]
    (is (= 0 (sut/nb-darts (sim-pilot/current p))))
    (is (= 10 (sut/nb-darts (at p 11))) "The iteration k+1 shows k darts")
    (is (= (read-all (run 10) ::sut/darts) (read-all (at p 11) ::sut/darts))
        "the ones of the simulation run at once")))

(deftest master-seed-test
  (let [snapshot (run 10)]
    (is (= [true false] (map ::sut/in? (take 2 (read-all snapshot ::sut/darts))))
        "The story shows a green point first, then a red one")
    (is (= 8 (peek (read-all snapshot ::sut/greens)))
        "8 green darts out of the 10 first ones, as the story tells")
    (let [darts (read-all snapshot ::sut/darts)
          gap (fn [a b]
                (opt-maths/sqrt (+ (* (- (::sut/x a) (::sut/x b)) (- (::sut/x a) (::sut/x b)))
                                   (* (- (::sut/y a) (::sut/y b)) (- (::sut/y a) (::sut/y b))))))]
      (is (every? #(< 0.08 (abs (- (::sut/distance %) 1))) darts)
          "None is on the edge of the circle: its color is seen at once")
      (is (every? #(< 0.2 %) (for [i (range 10) j (range i)] (gap (darts i) (darts j))))
          "None hides another"))))

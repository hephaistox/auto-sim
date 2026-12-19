(ns auto-sim.demo.montecarlo-scratch-test
  "The Monte-Carlo estimation of π written from scratch: no auto-sim, no auto-opti, only arithmetic.

  It is not delivered; it is the reference of the delivered demonstrator (`auto-sim.demo.montecarlo`, which draws
  with auto-opti through `auto-sim.alea` and runs on the replications and the pilot of auto-sim), its test and its
  documentation: the whole method fits in the few functions below.

  It holds no platform interop either, not even `Math`: the square root is Newton's method.

  1. Draw: a portable generator (Park-Miller, `x -> 16807 x mod (2^31 - 1)`, exact on the JVM and in JavaScript)
     gives numbers in `[0, 1[`, turned into coordinates in `[-1, 1[`; two of them make a point of the square.
  2. Classify: a point is in the circle when `x² + y² < 1`.
  3. Estimate: the circle covers `π/4` of the square, so `4 × (points in the circle) / (points drawn)` estimates π.
  4. Confidence: each point is worth 4 (in) or 0 (out); with `p` the share of points in, the sample variance of these
     values is `16 p (1 - p) n / (n - 1)`, and the half width of the 95% confidence interval is
     `1.96 × sqrt(variance / n)`."
  (:require
   [auto-opti.problems.montecarlo  :as opt-mc]
   [auto-sim                       :as-alias sim]
   [auto-sim.demo.montecarlo       :as mc]
   [auto-sim.engine.discrete-event :as sim-engine]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

;; ********************************************************************************
;; From scratch
;; ********************************************************************************

(def modulus 2147483647)

(defn park-miller "The next state of the generator." [x] (mod (* 16807 x) modulus))

(defn uniforms
  "The numbers in `[-1, 1[` drawn from the integer `seed` (in `[1, 2^31 - 2]`)."
  [seed]
  (map #(- (* 2.0 (/ % modulus)) 1.0) (rest (iterate park-miller seed))))

(defn points
  "The `n` first points drawn from `seed`."
  [seed n]
  (->> (uniforms seed)
       (partition 2)
       (take n)
       (map (fn [[x y]]
              {:x x
               :y y
               :in? (< (+ (* x x) (* y y)) 1)}))))

(def z-95 1.959963984540054)

(def pi "π, to compare with." 3.141592653589793)

(defn sqrt
  "Square root of `x` ≥ 0 by Newton's method: `r -> (r + x / r) / 2` until it does not move anymore."
  [x]
  (if (zero? x)
    0.0
    (loop [r (max 1.0 x)] (let [r' (/ (+ r (/ x r)) 2.0)] (if (>= r' r) r (recur r'))))))

(defn estimates
  "After each point: the estimation of π and the half width of its 95% confidence interval (nil for one point)."
  [in?s]
  (->> in?s
       (reductions (fn [[n in] in?] [(inc n) (if in? (inc in) in)]) [0 0])
       rest
       (mapv (fn [[n in]]
               (let [p (/ in n)
                     variance (if (> n 1) (/ (* 16.0 p (- 1 p) n) (dec n)) nil)]
                 {:mean (* 4.0 p)
                  :ci-half-width (when variance (* z-95 (sqrt (/ variance n))))})))))

;; ********************************************************************************
;; Tests
;; ********************************************************************************

(defn- approx= [a b] (or (= a b) (and a b (< (abs (- a b)) 1e-9))))

(deftest scratch-test
  (is (= [705894 1126542223 1579310009] (take 3 (rest (iterate park-miller 42))))
      "Park-Miller is exact, the same on the JVM and in JavaScript")
  (is (every? #(<= -1 % 1) (take 1000 (uniforms 42))) "Coordinates are in [-1, 1[")
  (is (every? #(< (abs (- (* (sqrt %) (sqrt %)) %)) 1e-9) [0 0.25 2 10 12345.678])
      "Newton's square root")
  (let [{:keys [mean ci-half-width]} (peek (estimates (map :in? (points 42 10000))))]
    (is (< (abs (- mean pi)) 0.05) "10 000 points estimate π")
    (is (<= (- mean ci-half-width) pi (+ mean ci-half-width)) "π is in the confidence interval")))

(deftest delivered-demonstrator-test
  (let [delivered-points (mc/points (sim-engine/continue (mc/model mc/master-seed 1000)))
        delivered (into []
                        (map-indexed (fn [i green] (mc/estimate green (inc i))))
                        (rest (reductions #(if (::opt-mc/in? %2) (inc %1) %1) 0 delivered-points)))
        reference (estimates (map ::opt-mc/in? delivered-points))]
    (testing
      "On the points of the delivered demonstrator, the estimation from scratch gives the same results"
      (is (= (count reference) (count delivered)))
      (is (every? true? (map #(approx= (:mean %1) (:mean %2)) reference delivered))
          "Same estimations of π")
      (is (every? true?
                  (map (fn [r {:keys [mean ci]}]
                         (if ci
                           (approx= (:ci-half-width r) (- (second ci) mean))
                           (nil? (:ci-half-width r))))
                       reference
                       delivered))
          "Same confidence intervals"))
    (is (every? (fn [{::opt-mc/keys [x y in?]}] (= in? (< (+ (* x x) (* y y)) 1))) delivered-points)
        "The delivered points are classified as from scratch")
    (testing "Both generators estimate π with the same precision"
      (let [d (peek delivered)
            r (peek (estimates (map :in? (points 42 1000))))]
        (is (< (abs (- (:mean d) (:mean r)))
               (+ (- (second (:ci d)) (:mean d)) (:ci-half-width r))))))))

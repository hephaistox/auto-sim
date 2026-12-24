(ns auto-sim.ui.convergence-chart-test
  (:require
   [auto-sim.replications         :as sim-replications]
   [auto-sim.ui.convergence-chart :as sut]
   [clojure.string                :as str]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- elements
  "The elements of `hiccup` of this `tag`."
  [tag hiccup]
  (filter #(and (vector? %) (= tag (first %))) (tree-seq coll? seq hiccup)))

(defn- coords
  [[_ {:keys [points]}]]
  (if (str/blank? points)
    []
    (mapv #(mapv parse-double (str/split % #",")) (str/split points #" "))))

(deftest sampled-test
  (is (= [] (sut/sampled 0)))
  (is (= [0 1 2] (sut/sampled 3)))
  (let [indexes (sut/sampled 500000)]
    (is (= [sut/max-sampled 0 499999] [(count indexes) (first indexes) (last indexes)]))
    (is (apply < indexes))))

(deftest ticks-test
  (is (= [0 2 4 6 8 10] (sut/ticks 10 5)))
  (is (= [0 50 100 150 200] (sut/ticks 200 5)))
  (is (= [0 200000 400000] (sut/ticks 500000 3))))

(deftest replications-test
  (let [estimations (sim-replications/convergence [10 12 11 9 10 11])
        chart (sut/convergence-chart {:n (count estimations)
                                      :estimator estimations
                                      :target 10.5
                                      :band? true
                                      :labels {:chart "Waiting time"}})
        curve (coords (first (elements :polyline chart)))
        band (coords (first (elements :polygon chart)))]
    (is (= 6 (count curve)) "The output of the replications is drawn as is")
    (is (= 10 (count band)) "No interval for a single value")
    (is (every? (fn [[x y]] (and (<= 60 x 508) (<= 10 y 264))) (concat curve band))
        "Everything is in the frame")
    (is (< (second (second curve)) (second (first curve))) "A higher value is higher on the screen")
    (is (= "Waiting time" (:aria-label (second (first (elements :svg chart))))))))

(deftest options-test
  (let [chart (fn [opts]
                (sut/convergence-chart (merge {:n 2
                                               :estimator [{:mean 1}
                                                           {:mean 5
                                                            :ci [0 9]}]}
                                              opts)))]
    (is (empty? (elements :polygon (chart {}))) "No interval unless asked")
    (is (= (+ 2 (count (elements :line (chart {})))) (count (elements :line (chart {:target 3}))))
        "The target, when it is known, on the chart and in its legend")
    (is (= [264.0 10.0]
           (mapv second
                 (coords (first (elements :polyline
                                          (chart {:y-range [2 4]
                                                  :y-ticks [2 4]}))))))
        "A value out of the range stays on its edge")
    (is (= [] (coords (first (elements :polyline (chart {:n 0}))))) "Nothing yet")))

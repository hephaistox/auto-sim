(ns auto-sim.ui.animation-test
  (:require
   [auto-sim.ui.animation :as sut]
   [cljs.test             :refer-macros [async deftest is]]))

(def ^:private src
  {:x 0
   :y 10
   :t 2})

(def ^:private dst
  {:x 100
   :y 20
   :t 4})

(defn- xy [t src dst] ((juxt :x :y) (sut/trajectory t src dst)))

(deftest trajectory-test
  (is (= [[0 10] [0 10] [50 15] [100 20] [100 20]] (mapv #(xy % src dst) [0 2 3 4 9])))
  (is (= [[0 10] [100 20] [100 20]] (let [dst (assoc dst :t 2)] (mapv #(xy % src dst) [1 2 3])))
      "Both dates equal: from one place to the other, at this date"))

(deftest clock-test
  (async done
         (let [clock (atom {:time 5
                            :speed 1000})]
           (sut/start! clock 10)
           (let [timer (:timer @clock)]
             (sut/start! clock 10)
             (is (not= timer (:timer @clock)) "Started again, one timer only"))
           (is (:playing? @clock))
           (js/setTimeout (fn []
                            (sut/stop! clock)
                            (let [{:keys [time playing?]} @clock]
                              (is (< 5 time) "The time advances from where it was")
                              (is (not playing?))
                              (js/setTimeout
                               (fn [] (is (= time (:time @clock)) "Stopped, where it is") (done))
                               50)))
                          80))))

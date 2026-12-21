(ns auto-sim.ui.convergence-chart-scenes
  (:require
   [auto-sim.replications         :as sim-replications]
   [auto-sim.ui.convergence-chart :refer [convergence-chart]]
   [portfolio.reagent-18          :refer-macros [configure-scenes defscene]]))

(configure-scenes {:title "Convergence chart"
                   :collection :drawing})

(def ^:private estimations
  "An estimator, the vector of its estimations: the convergence of the mean of 200 values around 10, with a fixed sequence so that the chart is the same each time."
  (sim-replications/convergence (map #(+ 10 (* 3 (js/Math.sin (* 7.3 %)))) (range 200))))

(defn- fmt [x digits] (.toFixed x digits))

(def ^:private labels
  {:chart "Convergence of the mean"
   :n "values"
   :estimate "estimate"
   :target "true value"
   :ci "95% interval"})

(defscene
 with-band
 "### Mean, confidence interval and target
The mean after each value, its 95% interval in a band, the value looked for in dashes."
 [convergence-chart {:n 200
                     :estimator estimations
                     :target 10
                     :band? true
                     :labels labels
                     :fmt fmt}])

(defscene without-band
          "### Without the interval, nor target"
          [convergence-chart {:n 200
                              :estimator estimations
                              :labels labels
                              :fmt fmt}])

(defscene few-values
          "### At the start: three values"
          [convergence-chart {:n 3
                              :estimator estimations
                              :target 10
                              :band? true
                              :labels labels
                              :fmt fmt}])

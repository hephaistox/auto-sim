(ns auto-sim.ui.estimate-card-scenes
  (:require
   [auto-sim.ui.estimate-card :refer [estimate-card]]
   [portfolio.reagent-18      :refer-macros [configure-scenes defscene]]
   [reagent.core              :as r]))

(configure-scenes {:title "Estimate card"
                   :collection :drawing})

(defn- fmt [x digits] (.toFixed x digits))

(def ^:private pi
  "An estimation of π, close to it, with its target and its explanation."
  {:title "π"
   :estimate {:label "Our estimate"
              :value 3.13847
              :digits 5}
   :target {:label "◎ Target"
            :value js/Math.PI
            :digits 5
            :suffix "…"}
   :gap-label "gap to π"
   :explain-label "Where does it come from?"
   :explanation [:div "4 × 10732 / 13678 = 3.1385"]
   :fmt fmt})

(defscene
 close-to-target
 "### An estimation close to its target
The estimation, the value looked for, cut, and the gap between them."
 [estimate-card pi])

(defscene no-value-yet
          "### No estimation yet
Before the first value: a dash, the gap unknown."
          [estimate-card (assoc-in pi [:estimate :value] nil)])

(defscene explained
          "### The explanation shown
As when the estimation is hovered or pressed."
          [estimate-card (assoc pi :explained? true)])

(defscene with-interval
          "### With its confidence interval"
          [estimate-card (assoc pi :ci [3.1102 3.1667] :ci-label "95%")])

(defscene without-target
          "### Without target
A mean looked for, e.g. a waiting time: neither target nor gap."
          [estimate-card {:title "Mean wait"
                          :estimate {:label "Estimate"
                                     :value 12.4
                                     :digits 1}
                          :ci [11.8 13.0]
                          :ci-label "95%"
                          :fmt fmt}])

(defscene hover-to-explain
          "### Hover or press the estimation
The caller keeps whether the explanation is shown."
          [(fn []
             (let [explained? (r/atom false)]
               (fn [] [estimate-card
                       (assoc pi :explained? @explained? :on-explain #(reset! explained? %))])))])

(defscene dark
          "### In a dark page
The colors are the variables of the host page."
          [:div {:style {"--sim-text" "#e8eaed"
                         "--sim-muted" "#aab0b8"
                         "--sim-accent" "#ffb74d"
                         "--sim-accent-soft" "#3a2a14"
                         "--sim-card" "#1f2328"
                         "--sim-line" "#3a3f45"
                         :background "#16191d"
                         :padding "1rem"}}
           [estimate-card pi]])

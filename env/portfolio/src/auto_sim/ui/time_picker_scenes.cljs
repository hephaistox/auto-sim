(ns auto-sim.ui.time-picker-scenes
  (:require
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.time-picker :refer [get-time time-picker update-time]]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [reagent.core            :as r]))

(configure-scenes {:title "Time picker"
                   :collection :pilot})

(defn- card
  "A picker of `tp-data`, with the time it gives and the values it holds."
  [_opts _tp-data _dynamic-max-fn]
  (let [tp-vals (r/atom nil)]
    (fn [opts tp-data dynamic-max-fn]
      [:div
       [time-picker opts tp-data @tp-vals #(swap! tp-vals update-time %) dynamic-max-fn]
       (show-edn {:time (get-time tp-data @tp-vals)
                  :tp-vals @tp-vals})])))

(defscene
 time-picker-card
 "### A time picker
Starts with default 35, step is 2, fast-step is 11. Min and max are known in advance: 30, 90"
 [(fn [] [card {}
          {:min 30
           :max 90
           :time 35
           :step 2
           :fast-step 11}])])

(defscene
 time-picker-init-below-min
 "When default value is 25, it is below the minimum, it is defaulted to the minimum 30. In French"
 [(fn [] [card {:lang :fr}
          {:min 30
           :max 90
           :step 2
           :time 25
           :fast-step 11}])])

(defscene time-picker-not-initialized
          "Time picker not initialized is suppose to start at 0, has no maximum"
          [(fn [] [card {}
                   {}])])

(defscene time-picker-with-no-max
          "Time picker with no maximum"
          [(fn [] [card {}
                   {:min 30
                    :step 2
                    :fast-step 11}])])

(defscene time-picker-with-dynamic-max
          "Time picker with dynamic maximum"
          [(fn [] [card {}
                   {:min 30
                    :time 25
                    :step 2
                    :fast-step 11}
                   (fn [{:keys [time]}] (when (>= time 200) 200))])])

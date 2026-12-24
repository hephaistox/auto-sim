(ns auto-sim.ui.speed-scenes
  (:require
   [auto-sim.scene-utils :refer [show-edn]]
   [auto-sim.ui.speed    :refer [time-speed]]
   [portfolio.reagent-18 :refer-macros [configure-scenes defscene]]
   [reagent.core         :as r]))

(configure-scenes {:title "Speed"
                   :collection :pilot})

(defn- card
  "A cursor among `speeds`, with the value it holds."
  [_opts _speeds _default-value]
  (let [speed (r/atom nil)]
    (fn [opts speeds default-value] [:div
                                     [time-speed opts speeds @speed #(reset! speed %) default-value]
                                     (show-edn @speed)])))

(defscene time-speed-card
          "### Time speed
The default is 4"
          [(fn [] [card {}
                   [0.5 1 4]
                   4])])

(defscene time-speed-fr-card
          "### In French
If the default value doesn't exist, it is defaulted to the first value."
          [(fn [] [card {:lang :fr}
                   [0.5 1 4]
                   10])])

(defscene time-speed-label-card
          "### Named by the client"
          [(fn [] [card {:label "Speed of the machines"}
                   [0.5 1 8]
                   nil])])

(ns auto-sim.animation-scenes
  (:require
   [auto-sim.animation      :refer [start! stop! trajectory]]
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.palette     :refer [color]]
   [auto-sim.ui.time-picker :refer [get-time time-picker update-time]]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [reagent.core            :as r]))

(configure-scenes {:title "Trajectories"
                   :collection :drawing})

(def ^:private tp-data
  {:min 0
   :max 96
   :step 2
   :fast-step 11})

(defn- box
  [pos k]
  [:div {:style {:left (str (:x pos) "px")
                 :top (str (:y pos) "px")
                 :height "10px"
                 :width "10px"
                 :background (color k)
                 :position "absolute"}}])

(defn- two-boxes
  []
  (let [clock (r/atom {:time 0})]
    (r/create-class
     {:display-name "two-boxes"
      :component-will-unmount #(stop! clock)
      :reagent-render (fn []
                        (let [t (get-time tp-data @clock)
                              src {:x 5
                                   :y 5
                                   :t 13}
                              dst {:x 95
                                   :y 55
                                   :t 30}
                              src2 {:x 5
                                    :y 5
                                    :t 30}
                              dst2 {:x 5
                                    :y 35
                                    :t 90}]
                          [:div
                           [time-picker {}
                            tp-data
                            @clock
                            #(swap! clock update-time %)]
                           [:button {:type "button"
                                     :style {:min-height "28px"}
                                     :on-click #(start! clock 20)}
                            "Start"]
                           [:button {:type "button"
                                     :style {:min-height "28px"}
                                     :on-click #(stop! clock)}
                            "Stop"]
                           [:div {:style {:width "110px"
                                          :height "100px"
                                          :position "relative"}}
                            [box src :control-line]
                            [box dst :control-line]
                            [box (trajectory t src dst) :text]
                            [box (trajectory t src2 dst2) :text]]
                           (show-edn (select-keys @clock [:time :playing?]))]))})))

(defscene
 trajectory-scene
 "Two boxes moving between their grey positions, along the time picker; Start moves the time on its own, from one second to the next when less motion is asked"
 [two-boxes])

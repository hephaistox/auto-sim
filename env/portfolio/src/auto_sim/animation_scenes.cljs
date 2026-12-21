(ns auto-sim.animation-scenes
  (:require
   [auto-sim                :as-alias sim]
   [auto-sim.animation      :refer [trajectory]]
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.time-picker :refer [get-time time-picker update-time]]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [re-frame.core           :refer [dispatch reg-event-db reg-sub subscribe]]))

(configure-scenes {:title "Trajectories"
                   :collection :drawing})

(def ^:private tp-data
  {:min 0
   :max 96
   :step 2
   :fast-step 11})

(reg-sub ::tp-vals (fn [db _] (get-in db [::sim/time-picker :animation])))

(reg-event-db ::set-time
              (fn [db [_ t]] (update-in db [::sim/time-picker :animation] update-time t)))

(defn- box
  [pos color]
  [:div {:class color
         :style {:left (str (:x pos) "px")
                 :top (str (:y pos) "px")
                 :height "10px"
                 :width "10px"
                 :position "absolute"}}])

(defn- two-boxes
  []
  (let [tp-vals @(subscribe [::tp-vals])
        t (get-time tp-data tp-vals)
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
      tp-vals
      #(dispatch [::set-time %])]
     [:button {:on-click #(dispatch [::sim/start :animation 20])}
      "Start"]
     [:button {:on-click #(dispatch [::sim/stop :animation])}
      "Stop"]
     [:div {:style {:width "100px"
                    :height "100px"
                    :position "relative"}}
      (box src "w3-grey")
      (box (trajectory t src dst) "w3-black")
      (box (trajectory t src2 dst2) "w3-black")
      (box dst "w3-grey")]
     (show-edn tp-vals)]))

(defscene
 trajectory-scene
 "Two black boxes moving between their grey positions, along the time picker; Start moves the time on its own"
 [two-boxes])

(ns auto-sim.ui.speed-scenes
  (:require
   [auto-sim.scene-utils :refer [show-edn]]
   [auto-sim.ui.speed    :refer [time-speed]]
   [portfolio.reagent-18 :refer-macros [configure-scenes defscene]]
   [re-frame.core        :refer [dispatch reg-event-db reg-sub subscribe]]
   [re-frame.db          :refer [app-db]]))

(configure-scenes {:title "Speed"
                   :collection :pilot})

(reg-event-db ::set-speed (fn [db [_ k val]] (assoc-in db [:speed k] val)))

(reg-sub ::speed (fn [db [_ k]] (get-in db [:speed k])))

(defn- focus-on
  [m ks]
  (-> m
      (select-keys [:speed])
      (update :speed select-keys [ks])))

(defscene time-speed-card
          "### Time speed
The default is 4"
          [(fn [] [:div
                   [time-speed {}
                    [0.5 1 4]
                    @(subscribe [::speed :first-card])
                    #(dispatch [::set-speed :first-card %])
                    4]
                   [:br]
                   @(subscribe [::speed :first-card])
                   (show-edn (focus-on @app-db :first-card))])])

(defscene time-speed2-card
          "If value doesn't exist, it is defaulted to the first value."
          [(fn [] [:div
                   [time-speed {}
                    [0.5 1 4]
                    @(subscribe [::speed :second-card])
                    #(dispatch [::set-speed :second-card %])
                    10]
                   [:br]
                   @(subscribe [::speed :second-card])
                   (show-edn (focus-on @app-db :second-card))])])

(defscene time-speed3-card
          "Share value but has no opts"
          [(fn [] [:div
                   [time-speed
                    [0.5 1 8]
                    @(subscribe [::speed :third-card])
                    #(dispatch [::set-speed :third-card %])]
                   (show-edn (focus-on @app-db :third-card))])])

(defscene time-speed4-card
          "Share value but has  opts"
          [(fn [] [time-speed {:class "w3-card"}
                   [0.5 1 8]
                   @(subscribe [::speed :third-card])
                   #(dispatch [::set-speed :third-card %])])])

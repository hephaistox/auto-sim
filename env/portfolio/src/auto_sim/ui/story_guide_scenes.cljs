(ns auto-sim.ui.story-guide-scenes
  (:require
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.story-guide :as sim-guide]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [reagent.core            :as r]))

(configure-scenes {:title "Guide of a story"
                   :collection :story})

(def ^:private titles ["The challenge" "The square" "The circle" "The idea"])

(defn- tr [k] (get-in sim-guide/dic [k :en]))

(defn- guided
  [_opts]
  (let [state (r/atom {:current 0
                       :status :done
                       :auto? false})
        go! (fn [i] #(swap! state assoc :current i :status :playing))]
    (fn [{:keys [compact?]}]
      (let [{:keys [current status auto?]} @state]
        [:div {:style {:display "flex"
                       :flex-direction "column"
                       :gap "1rem"
                       :max-width (if compact? "22rem" "40rem")}}
         [sim-guide/steps {:tr tr
                           :titles titles
                           :current current
                           :on-go (when-not compact? #((go! %)))}]
         [:div {:style (when-not compact? {:width "17rem"})}
          [sim-guide/guide {:tr tr
                            :next-title (get titles (inc current))
                            :first? (zero? current)
                            :status status
                            :auto? auto?
                            :compact? compact?
                            :on-next (go! (inc current))
                            :on-previous (go! (dec current))
                            :on-restart (go! 0)
                            :on-pause #(swap! state assoc :status :paused)
                            :on-resume #(swap! state assoc :status :playing)
                            :on-again (go! current)
                            :on-auto #(swap! state update :auto? not)}]]
         [:button {:on-click #(swap! state assoc :status :done)
                   :style {:align-self "flex-start"}}
          "The step is told"]
         [show-edn @state]]))))

(defscene
 guide
 "### The steps, and the buttons from one to the other
The next step is the main button; it lights up when the current step is told. The last step offers to start again."
 [(fn [] [guided {}])])

(defscene
 guide-compact
 "### On a phone
The buttons on one row, at the bottom of the screen; the steps only show the progress."
 [(fn [] [guided {:compact? true}])])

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
                       :listening? false})
        go! (fn [i] #(swap! state assoc :current i :status :playing :home? false))]
    (fn [{:keys [compact?]}]
      (let [{:keys [current status listening?]} @state
            opts {:tr tr
                  :next-title (get titles (inc current))
                  :first? (zero? current)
                  :status status
                  :listening? listening?
                  :on-next (go! (inc current))
                  :on-previous (go! (dec current))
                  :on-restart (go! 0)
                  :on-pause #(swap! state assoc :status :paused)
                  :on-resume #(swap! state assoc :status :playing)
                  :on-again (go! current)
                  :on-mode #(swap! state update :listening? not)}
            steps [sim-guide/steps {:tr tr
                                    :titles titles
                                    :current current
                                    :on-home #(swap! state assoc :home? true)
                                    :on-go (when-not compact? #((go! %)))}]]
        [:div {:style {:display "flex"
                       :flex-direction "column"
                       :gap "1rem"
                       :max-width (if compact? "22rem" "64rem")}}
         (if compact?
           [:<> steps [sim-guide/compact opts]]
           [:<>
            [:div {:style {:display "flex"
                           :flex-wrap "wrap"
                           :align-items "center"
                           :gap "0.6rem 1rem"}}
             steps
             [sim-guide/controls opts]]
            [:div {:style {:width "17rem"}}
             [sim-guide/main-button opts]]])
         [:button {:on-click #(swap! state assoc :status :done)
                   :style {:align-self "flex-start"}}
          "The step is told"]
         [show-edn @state]]))))

(defscene
 guide
 "### The steps, and the buttons from one to the other
Reading, the next step is the main button, and lights up when the current step is told; the last step offers to start again.
The loudspeaker goes to the listening mode, where the voice goes on by itself: only pause remains. The house, apart from the steps, goes back to the page before the story."
 [(fn [] [guided {}])])

(defscene
 guide-compact
 "### On a phone
The buttons on one row, at the bottom of the screen; the steps only show the progress."
 [(fn [] [guided {:compact? true}])])

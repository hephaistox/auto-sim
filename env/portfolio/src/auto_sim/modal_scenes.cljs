(ns auto-sim.modal-scenes
  (:require
   [auto-sim.modal       :refer [simulation-control-panel]]
   [auto-sim.scene-utils :refer [show-edn]]
   [portfolio.reagent-18 :refer-macros [configure-scenes defscene]]
   [reagent.core         :as r]))

(configure-scenes {:title "Control panel"
                   :collection :pilot})

(def ^:private entity
  {:id 12
   :input ["p3" "p4" "p5"]
   :output ["p1" "p2"]})

(defn- card
  [_lang state]
  (let [state (r/atom state)]
    (fn [lang] [:div
                [:button {:type "button"
                          :on-click #(swap! state update :selected (fn [s] (when-not s entity)))}
                 "Select an entity, or none"]
                [simulation-control-panel {:style {:margin-top "0.6rem"}}
                 (assoc @state
                        :lang lang
                        :on-toggle #(swap! state update :open? not)
                        :on-iteration #(swap! state assoc :iteration %))]
                (show-edn @state)])))

(defscene
 simulation-control-panel-card
 "### Unfolded, an entity selected
A text which is no iteration is refused, with what is expected."
 [(fn [] [card
          :en
          {:open? true
           :iteration 3
           :selected entity}])])

(defscene simulation-control-panel-folded
          "### Folded, in French"
          [(fn [] [card
                   :fr
                   {:open? false
                    :iteration 3}])])

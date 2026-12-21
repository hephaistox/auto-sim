(ns auto-sim.modal-scenes
  (:require
   [auto-sim             :as-alias sim]
   [auto-sim.modal       :refer [simulation-control-panel]]
   [auto-sim.scene-utils :refer [show-edn]]
   [portfolio.reagent-18 :refer-macros [defscene]]
   [re-frame.core        :refer [dispatch]]
   [re-frame.db          :refer [app-db]]))

(defscene simulation-control-panel-card
          "### Simulation control panel"
          [(fn [] [:div
                   [:button {:on-click #(dispatch [::sim/unselect])}
                    "Remove selection"]
                   [:button {:on-click #(dispatch [::sim/select {:id 12
                                                                 :input ["p3" "p4" "p5"]
                                                                 :output ["p1" "p2"]}])}
                    "Select an entity"]
                   [simulation-control-panel {}
                    3
                    #(js/console.log "Iteration" %)]
                   (show-edn (-> @app-db
                                 (select-keys [::sim/modal])))])])

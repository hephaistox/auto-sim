(ns auto-sim.canvas-scenes
  (:require
   [auto-sim             :as-alias sim]
   [auto-sim.canvas      :as sut]
   [auto-sim.scene-utils :refer [show-edn]]
   [auto-sim.ui.links    :refer [links]]
   [portfolio.reagent-18 :refer-macros [configure-scenes defscene]]
   [re-frame.core        :refer [dispatch]]
   [re-frame.db          :refer [app-db]]))

(configure-scenes {:title "Canvas"
                   :collection :drawing})

(defn- focus-on
  [m path]
  (let [[a b] path]
    (-> m
        (select-keys [a])
        (update a select-keys [b]))))

(def sprites
  (->> {:source {:size-x 2
                 :size-y 2
                 :img ::sim/source}
        :sink {:size-x 2
               :size-y 2
               :img ::sim/sink}
        :machine {:size-x 4
                  :size-y 4
                  :img ::sim/machine}
        :product {:size-x 2
                  :size-y 2
                  :img ::sim/product}}
       (map (fn [[k v]] [k (assoc v :sprite-id k)]))
       (into {})))

(def rendering-data
  (->> [{:render-id :exemple-a
         :sprite :machine
         :x 0
         :y 0}
        {:render-id :exemple-c
         :sprite :product
         :x 50
         :y 10}
        {:render-id :exemple-d
         :sprite :product
         :x 10
         :y 20}
        {:render-id :exemple-b
         :sprite :product
         :x 10
         :y 10}]
       (mapv (fn [{:keys [sprite render-id x y]}]
               (let [{:keys [size-x size-y img]} (get sprites sprite)]
                 [render-id {:render-id render-id
                             :img (:url (get links img))
                             :render-items-basis {:width size-x
                                                  :height size-y
                                                  :x x
                                                  :y y}}])))
       (into {})))

(dispatch [::sut/set-render-items :canvas-1 rendering-data])

(defscene
 simulation-control-panel-multi-select
 "### Simulation control panel with multi select mode"
 [(fn [] [:div
          [:div.w3-center
           [:div.w3-bar.w3-padding-16 [sut/bn-autofit :canvas-1] [sut/bn-drag-move :canvas-1]]]
          [sut/layout* {:style {:width "100%"
                                :height "500px"}}
           :canvas-1
           {:multi-select-mode? true}]
          (show-edn (focus-on @app-db [::sut/canvas :canvas-1]))])])

#_(defscene simulation-control-panel-mono-select
            "### Simulation control panel with mono select mode"
            (fn [_ _]
              (-> [:div
                   [:button {:on-click (fn [_]
                                         (dispatch-sync
                                          [::sut/set-render-items :canvas-2 rendering-data]))}
                    "Set data"]
                   [:div.w3-center [:div.bar [sut/bn-autofit :canvas-1] [sut/bn-arrows :canvas-1]]]
                   [sut/layout {:style {:width "1000px"
                                        :height "500px"}}
                    :canvas-2
                    {:multi-select-mode? false}
                    rendering-data]
                   (show-edn (focus-on @app-db [::sut/canvas :canvas-2]))]
                  reagent/as-element)))

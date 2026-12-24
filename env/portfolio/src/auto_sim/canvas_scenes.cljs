(ns auto-sim.canvas-scenes
  (:require
   [auto-sim                 :as-alias sim]
   [auto-sim.canvas          :as sut]
   [auto-sim.scene-utils     :refer [show-edn]]
   [auto-sim.ui.canvas-state :as sim-canvas]
   [auto-sim.ui.links        :refer [links]]
   [portfolio.reagent-18     :refer-macros [configure-scenes defscene]]
   [reagent.core             :as r]))

(configure-scenes {:title "Canvas"
                   :collection :drawing})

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

(def ^:private labels
  {:exemple-a "Machine 1"
   :exemple-b "Product 1"
   :exemple-c "Product 2"
   :exemple-d "Product 3"})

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
                 [render-id {:label (labels render-id)
                             :img (:url (get links img))
                             :render-items-basis {:width size-x
                                                  :height size-y
                                                  :x x
                                                  :y y}}])))
       (into {})))

(defn- card
  [_pars]
  (let [state (r/atom (sim-canvas/canvas rendering-data))]
    (fn [{:keys [lang]
          :as pars}]
      [:div
       [:div {:style {:display "flex"
                      :flex-wrap "wrap"
                      :gap "0.5rem"
                      :padding "0.5rem 0"}}
        [sut/bn-autofit state lang]
        [sut/bn-drag-move state lang]]
       [sut/layout {:style {:width "100%"
                            :height "400px"}}
        state
        pars]
       (show-edn (sim-canvas/selected @state))])))

(defscene
 canvas-multi-select
 "### Several elements selected together
Each element is a button. Once the elements may be moved, drag them, use the arrow keys, or the four buttons."
 [(fn [] [card {:lang :en
                :multi-select-mode? true}])])

(defscene canvas-mono-select
          "### One element selected at a time, in French"
          [(fn [] [card {:lang :fr}])])

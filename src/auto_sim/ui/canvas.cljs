(ns auto-sim.ui.canvas
  "Draws the elements of a simulation, images placed in a canvas the user can fit, select in and rearrange.

  `state` is a reagent atom of the client, holding a canvas of `auto-sim.ui.canvas-state`, the functions to change it
  included: `(r/atom (canvas-state/canvas render-items))`. The components only read and update it.

  Everything the pointer does has its way by the keyboard and by single presses: an element is a button, pressed to
  select it; while the elements may be moved, the arrow keys move the one which has the focus, and four buttons move the
  ones selected, all of them when none is."
  (:require
   [auto-sim.ui.canvas-state :as sim-canvas]
   [auto-sim.ui.control-bar  :refer [icon]]
   [auto-sim.ui.opts         :refer [merge-opts]]
   [auto-sim.ui.palette      :refer [color]]
   [reagent.core             :as r]))

(def dic
  "The texts of the canvas, in French, English and Polish."
  {:canvas {:fr "Éléments de la simulation"
            :en "Elements of the simulation"
            :pl "Elementy symulacji"}
   :fit {:fr "Ajuster à la fenêtre"
         :en "Fit to the frame"
         :pl "Dopasuj do okna"}
   :move {:fr "Déplacer les éléments"
          :en "Move the elements"
          :pl "Przesuń elementy"}
   :left {:fr "Vers la gauche"
          :en "To the left"
          :pl "W lewo"}
   :right {:fr "Vers la droite"
           :en "To the right"
           :pl "W prawo"}
   :up {:fr "Vers le haut"
        :en "Up"
        :pl "W górę"}
   :down {:fr "Vers le bas"
          :en "Down"
          :pl "W dół"}})

(def ^:private icons
  {:fit "M2 2h4v2H4v2H2zM10 2h4v4h-2V4h-2zM2 10h2v2h2v2H2zM12 10h2v4h-4v-2h2z"
   :move "M8 1l3 3H9v3h3V5l3 3-3 3V9H9v3h2l-3 3-3-3h2V9H4v2L1 8l3-3v2h3V4H5z"
   :left "M10 3v10L4 8z"
   :right "M6 3v10l6-5z"
   :up "M3 10h10L8 4z"
   :down "M3 6h10l-5 6z"})

(defn- button
  [k lang attrs]
  (let [text (get-in dic [k lang])]
    [:button
     (merge-opts {:type "button"
                  :title text
                  :aria-label text
                  :lang (name lang)
                  :style {:padding "0.45rem 0.6rem"
                          :border (str "1px solid " (color :control-line))
                          :border-radius "8px"
                          :background (color :card)
                          :color (color :text)
                          :cursor "pointer"}}
                 attrs)
     (icon (icons k) 16)]))

(defn bn-autofit
  "The button fitting the elements to the canvas."
  ([state] (bn-autofit state :en))
  ([state lang] (button :fit lang {:on-click #(swap! state sim-canvas/auto-fit)})))

(defn bn-drag-move
  "The button letting the user move the elements, and, once it is pressed, the four ones moving them."
  ([state] (bn-drag-move state :en))
  ([state lang]
   (let [moving? (boolean (:moving? @state))]
     [:span {:style {:display "inline-flex"
                     :flex-wrap "wrap"
                     :gap "0.3rem"}}
      (button :move
              lang
              {:aria-pressed moving?
               :on-click #(swap! state sim-canvas/toggle-moving)
               :style (when moving?
                        {:background (color :accent-soft)
                         :border (str "2px solid " (color :accent))})})
      (when moving?
        (for [direction [:left :up :down :right]]
          ^{:key direction}
          [button direction lang {:on-click #(swap! state sim-canvas/step direction)}]))])))

(def ^:private arrows
  {"ArrowLeft" :left
   "ArrowRight" :right
   "ArrowUp" :up
   "ArrowDown" :down})

(defn- on-key-down
  "The arrow keys move the element `id` while the elements may be moved; Escape clears the selection."
  [state id e]
  (if (= "Escape" (.-key e))
    (swap! state sim-canvas/clear-selection)
    (when-let [direction (and (:moving? @state) (arrows (.-key e)))]
      (.preventDefault e)
      (let [[dx dy] (sim-canvas/directions direction)]
        (swap! state sim-canvas/move [id] (* sim-canvas/step-px dx) (* sim-canvas/step-px dy))))))

(defn- element
  "An element of the canvas; `grab!` is called with the event of the pointer pressed on it, `clicked!` with what a click
  does."
  [state id multi-select-mode? grab! clicked!]
  (let [{:keys [moving?]
         :as canvas}
        @state
        {:keys [img label item-selected?]} (get-in canvas [:render-items id])]
    (when-let [{:keys [x y width height]} (sim-canvas/place canvas id)]
      [:button {:type "button"
                :aria-label (or label (if (keyword? id) (name id) (str id)))
                :aria-pressed (boolean item-selected?)
                :on-click (fn [e]
                            (.stopPropagation e)
                            (clicked! #(swap! state sim-canvas/select id multi-select-mode?)))
                :on-key-down #(on-key-down state id %)
                :on-pointer-down (fn [e] (.stopPropagation e) (grab! e (when moving? [id])))
                :style {:position "absolute"
                        :left x
                        :top y
                        :min-width "24px"
                        :min-height "24px"
                        :padding 0
                        :border "none"
                        :background "transparent"
                        :box-shadow (when item-selected? (str "0 0 0 3px " (color :accent)))
                        :touch-action (when moving? "none")
                        :cursor (if moving? "grab" "pointer")}}
       ;; Named by its button
       [:img {:src img
              :alt ""
              :draggable false
              :width width
              :height height
              :style {:display "block"
                      :border (when item-selected? (str "2px solid " (color :accent)))
                      :box-sizing "border-box"
                      :pointer-events "none"}}]])))

(defn layout
  "The canvas of `state`. `opts`, the options of its hiccup element, give its size by their `:style`.
  `pars`: `:multi-select-mode?`, whether several elements may be selected together, and `:lang`, `:en` by default."
  [_opts state _pars]
  (let [box (atom nil)
        ;; The elements the pointer holds, and where it was
        held (atom nil)
        ;; The browser gives a click at the end of a drag, which chooses nothing
        dragged? (atom false)
        clicked! (fn [f] (if @dragged? (reset! dragged? false) (f)))
        observer (atom nil)
        measure! #(when-let [el @box]
                    (let [rect (.getBoundingClientRect el)]
                      (swap! state sim-canvas/resize (.-width rect) (.-height rect))))
        grab! (fn [e ids]
                (reset! dragged? false)
                (when ids
                  ;; On what is pressed, not on the canvas, which would get its click too
                  (.setPointerCapture (.-currentTarget e) (.-pointerId e))
                  (reset! held {:ids ids
                                :x (.-clientX e)
                                :y (.-clientY e)})))
        move! (fn [e]
                (when-let [{:keys [ids x y]} @held]
                  (reset! dragged? true)
                  (swap! held assoc :x (.-clientX e) :y (.-clientY e))
                  (swap! state sim-canvas/move ids (- (.-clientX e) x) (- (.-clientY e) y))))]
    (r/create-class
     {:display-name "canvas"
      :component-did-mount (fn [_]
                             (measure!)
                             ;; A phone turned, a window resized: the elements follow the frame
                             (reset! observer (doto (js/ResizeObserver. measure!) (.observe @box))))
      :component-will-unmount (fn [_] (.disconnect @observer))
      :reagent-render
      (fn [opts
           state
           {:keys [multi-select-mode? lang]
            :or {lang :en}}]
        (let [{:keys [moving? render-items]} @state]
          (into [:div
                 (merge-opts {:role "group"
                              :aria-label (get-in dic [:canvas lang])
                              :lang (name lang)
                              :ref #(reset! box %)
                              :on-click (fn [_]
                                          (clicked! #(swap! state sim-canvas/clear-selection)))
                              :on-pointer-down #(grab! % (when moving? (keys render-items)))
                              :on-pointer-move move!
                              :on-pointer-up #(reset! held nil)
                              :on-pointer-cancel #(reset! held nil)
                              :style {:position "relative"
                                      :overflow "hidden"
                                      :touch-action (when moving? "none")
                                      :cursor (if moving? "grab" "default")}}
                             opts)
                 ;; The center
                 [:div {:aria-hidden true
                        :style {:position "absolute"
                                :left "50%"
                                :top "50%"
                                :width "20px"
                                :height "30px"
                                :border (str "1px solid " (color :line))
                                :pointer-events "none"}}]]
                (for [id (keys render-items)]
                  ^{:key id} [element state id multi-select-mode? grab! clicked!]))))})))

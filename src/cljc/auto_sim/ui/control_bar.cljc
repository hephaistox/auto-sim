(ns auto-sim.ui.control-bar
  "The control bar of a simulation (REQ-UI-001, #70), the only one of auto-sim: it draws the buttons and calls the
  actions it is given, it holds no state, no timer and no re-frame event.

  The actions are those of the pilot of the engine (`auto-sim.engine.pilot`): [[pilot-actions]] for a simulation shown
  step by step, with the timer of `auto-sim.pilot-player`; those of `auto-sim.story-reader` for a story."
  (:require
   [auto-sim              :as-alias sim]
   [auto-sim.engine.pilot :as sim-pilot]
   [auto-sim.ui.event     :refer [int-value]]
   [auto-sim.ui.palette   :refer [color]]))

(def dic
  "The texts of the bar, in French and English."
  {:rewind {:fr "Retour au début"
            :en "Back to start"}
   :back {:fr "Un pas en arrière"
          :en "One step back"}
   :play {:fr "Lecture"
          :en "Play"}
   :pause {:fr "Pause"
           :en "Pause"}
   :step {:fr "Un pas en avant"
          :en "One step forward"}
   :fast-forward {:fr "Aller à la fin"
                  :en "Go to the end"}
   :iteration {:fr "Itération"
               :en "Iteration"}
   :speed {:fr "Vitesse (événements par seconde)"
           :en "Speed (events per second)"}})

(def icons
  "Small inline SVG paths, in a 16x16 box."
  {:rewind "M3 3h2v10H3zM13 3v10L6 8z"
   :back "M12 3v10L5 8z"
   :play "M4 3l9 5-9 5z"
   :pause "M4 3h3v10H4zM9 3h3v10H9z"
   :step "M4 3v10l7-5z"
   :fast-forward "M3 3v10l7-5zM11 3h2v10h-2z"})

(defn button
  "The button of icon `k`, told by `(tr k)`; `primary?` for the main one."
  [k tr disabled? on-click & [primary?]]
  [:button {:title (tr k)
            :aria-label (tr k)
            :disabled disabled?
            :on-click on-click
            :style {:margin "0 0.15rem"
                    :padding (if primary? "0.55rem 0.9rem" "0.45rem 0.6rem")
                    :border-radius "8px"
                    :border (str "1px solid " (color (if primary? :accent :line)))
                    :background (color (if primary? :accent :card))
                    :cursor (if disabled? "default" "pointer")
                    :opacity (if disabled? 0.4 1)}}
   [:svg {:view-box "0 0 16 16"
          :width (if primary? 20 16)
          :height (if primary? 20 16)}
    [:path {:d (icons k)
            :fill (if primary? (color :on-accent) (color :text))}]]])

(defn play-button
  "The button playing or pausing."
  [{:keys [tr playing? ended?]
    {:keys [play pause]} :actions}]
  (if playing?
    (button :pause tr false (fn [_] (pause)) true)
    (button :play tr ended? (fn [_] (play)) true)))

(defn buttons
  "The buttons moving in the simulation. `tr` gives the text of a key of [[dic]]; `:actions` are functions without
  argument, under `:rewind`, `:back`, `:play`, `:pause`, `:step` and `:fast-forward`. `:at-start?` and `:at-end?` disable the
  moves with nowhere to go, `:ended?` the play. `:style` is merged in the one of the group."
  [{:keys [tr actions at-start? at-end? style]
    :as opts}]
  (let [{:keys [rewind back step fast-forward]} actions
        ;; The browser gives its event to a handler: an action has no argument
        act (fn [f] (fn [_] (f)))]
    [:div {:style (merge {:display "flex"
                          :align-items "center"}
                         style)}
     (button :rewind tr at-start? (act rewind))
     (button :back tr at-start? (act back))
     (play-button opts)
     (button :step tr at-end? (act step))
     (button :fast-forward tr at-end? (act fast-forward))]))

(defn cursor
  "The slider from `:min` to `:max`, put at `:value`; `on-change` is called with the integer chosen. `left` and `right` are
  written over it."
  [{:keys [min max value style]} on-change left right]
  [:label {:style (merge {:min-width 0
                          :color (color :text)}
                         style)}
   [:span {:style {:display "flex"
                   :justify-content "space-between"
                   :gap "0.5rem"
                   :white-space "nowrap"
                   :font-weight 600}}
    left
    right]
   [:input {:type "range"
            :min min
            :max max
            :value value
            :style {:width "100%"
                    :accent-color (color :accent)}
            :on-change (fn [e] (when-let [v (int-value e)] (on-change v)))}]])

(defn bar
  "The frame of the bar around its `children`, outlined when `:highlighted?`."
  [{:keys [highlighted? style]} & children]
  (into [:div {:style (merge {:display "flex"
                              :flex-wrap "wrap"
                              :align-items "center"
                              :gap "1rem"
                              :padding "0.7rem 1rem"
                              :background (color :card)
                              :border (str "1px solid " (color :line))
                              :border-radius "10px"
                              :box-shadow
                              (if highlighted? (str "0 0 0 3px " (color :accent)) "none")
                              :transition "box-shadow 0.6s"}
                             style)}]
        children))

(defn iteration-input
  "The number of the iteration shown; `on-change` is called with the one typed."
  [opts iteration on-change]
  [:input.w3-input.w3-border.w3-hover-grey.s3.w3-col
   (assoc opts
          :type "number"
          :min "0"
          :value iteration
          :on-change (fn [e] (when-let [v (int-value e)] (on-change v))))])

;; ********************************************************************************
;; A simulation piloted step by step
;; ********************************************************************************

(defn pilot-actions
  "The moves of the pilot of the engine, for [[buttons]]: each one calls `update-pilot!` with a function from pilot to
  pilot. Going to the end runs the simulation at most up to `max-iteration`, `nil` for no limit."
  [update-pilot! max-iteration]
  {:rewind #(update-pilot! sim-pilot/rewind)
   :back #(update-pilot! sim-pilot/back)
   :step #(update-pilot! sim-pilot/step)
   :fast-forward (fn [] (update-pilot! #(sim-pilot/fast-forward % max-iteration)))})

(defn pilot-limits
  "Whether `pilot` is `:at-start?`, or `:at-end?`, at the end of the simulation or at `max-iteration`, `nil` for no
  limit."
  [pilot max-iteration]
  (let [at-end? (or (sim-pilot/at-end? pilot)
                    (boolean (and max-iteration
                                  (>= (::sim/iteration (sim-pilot/current pilot)) max-iteration))))]
    {:at-start? (sim-pilot/at-start? pilot)
     :at-end? at-end?
     :ended? at-end?}))

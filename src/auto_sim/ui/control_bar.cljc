(ns auto-sim.ui.control-bar
  "The control bar of a simulation (REQ-UI-001, #70), the only one of auto-sim: it draws the buttons and calls the
  actions it is given, it holds no state, no timer and no re-frame event.

  The actions are given as functions: [[pilot-actions]] gives those of the pilot of the engine (`auto-sim.engine.pilot`)."
  (:require
   [auto-sim              :as-alias sim]
   [auto-sim.engine.pilot :as sim-pilot]
   [auto-sim.ui.event     :refer [int-value]]
   [auto-sim.ui.palette   :refer [color]]
   [clojure.string        :as str]))

(def dic
  "The texts of the bar, in French, English and Polish."
  {:rewind {:fr "Retour au début"
            :en "Back to start"
            :pl "Powrót na początek"}
   :back {:fr "Un pas en arrière"
          :en "One step back"
          :pl "Krok wstecz"}
   :play {:fr "Lecture"
          :en "Play"
          :pl "Odtwarzaj"}
   :pause {:fr "Pause"
           :en "Pause"
           :pl "Pauza"}
   :step {:fr "Un pas en avant"
          :en "One step forward"
          :pl "Krok naprzód"}
   :fast-forward {:fr "Aller à la fin"
                  :en "Go to the end"
                  :pl "Przejdź na koniec"}
   :iteration {:fr "Itération"
               :en "Iteration"
               :pl "Iteracja"}
   :iteration-refused {:fr "n'est pas un numéro d'itération : écrivez un nombre entier, 0 ou plus."
                       :en "is not an iteration number: write a whole number, 0 or more."
                       :pl "nie jest numerem iteracji: wpisz liczbę całkowitą, 0 lub większą."}
   :iteration-missing {:fr "Écrivez un numéro d'itération : un nombre entier, 0 ou plus."
                       :en "Write an iteration number: a whole number, 0 or more."
                       :pl "Wpisz numer iteracji: liczbę całkowitą, 0 lub większą."}
   :fast-back {:fr "Reculer vite"
               :en "Fast backward"
               :pl "Szybko wstecz"}
   :fast-step {:fr "Avancer vite"
               :en "Fast forward"
               :pl "Szybko naprzód"}
   :speed {:fr "Vitesse (événements par seconde)"
           :en "Speed (events per second)"
           :pl "Prędkość (zdarzenia na sekundę)"}})

(def icons
  "Small inline SVG paths, in a 16x16 box."
  {:rewind "M3 3h2v10H3zM13 3v10L6 8z"
   :back "M12 3v10L5 8z"
   :play "M4 3l9 5-9 5z"
   :pause "M4 3h3v10H4zM9 3h3v10H9z"
   :step "M4 3v10l7-5z"
   :fast-forward "M3 3v10l7-5zM11 3h2v10h-2z"
   :fast-back "M8 3v10L2 8zM14 3v10L8 8z"
   :fast-step "M2 3v10l6-5zM8 3v10l6-5z"})

(defn icon
  "The icon drawn by the SVG path `d`, `size` pixels wide, in the color of the text around it: the one of the user when
  the browser forces the colors. It says nothing by itself: its button has a name."
  [d size]
  [:svg {:view-box "0 0 16 16"
         :width size
         :height size
         :aria-hidden true
         :focusable false}
   [:path {:d d
           :fill "currentColor"}]])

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
                    :border (str "1px solid " (color (if primary? :accent :control-line)))
                    :background (color (if primary? :accent :card))
                    :color (color (if primary? :on-accent :text))
                    :cursor (if disabled? "default" "pointer")
                    :opacity (if disabled? 0.4 1)}}
   (icon (icons k) (if primary? 20 16))])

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
                   :flex-wrap "wrap"
                   :justify-content "space-between"
                   :gap "0 0.5rem"
                   :font-weight 600}}
    left
    right]
   [:input {:type "range"
            :min min
            :max max
            :value value
            :style {:width "100%"
                    :min-height "24px"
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

(defn iteration-of
  "The number of the iteration written in `text`, `nil` when it is none: a whole number, 0 or more."
  [text]
  (some->> (str text)
           str/trim
           (re-matches #"\d{1,15}")
           parse-long))

(defn iteration-input
  "The number of the iteration shown, a field with its label; `on-change` is called with the one typed.

  `:tr` gives the text of a key of [[dic]]; `:id` is the one of the field, unique in the page. A text which is no
  iteration is refused: `:on-refused` is called with it, and the caller gives it back as `:refused` until another one is
  typed, `nil` once it is accepted. The field shows it, with what is expected. `:style` is merged in the one of the group."
  [{:keys [id tr refused on-refused style]
    :or {id "sim-iteration"}}
   iteration
   on-change]
  (let [error-id (str id "-error")]
    [:div {:style (merge {:display "flex"
                          :flex-wrap "wrap"
                          :align-items "center"
                          :gap "0.3rem 0.6rem"
                          :color (color :text)}
                         style)}
     [:label {:for id}
      (tr :iteration)]
     [:input
      {:id id
       :type "text"
       :input-mode "numeric"
       :auto-complete "off"
       :value (or refused (str iteration))
       :aria-invalid (some? refused)
       :aria-describedby (when refused error-id)
       :style {:width "7em"
               :min-height "28px"
               :padding "0.2rem 0.5rem"
               :font "inherit"
               :color (color :text)
               :background (color :card)
               :border (str "1px solid " (color (if refused :red :control-line)))
               :border-radius "6px"}
       :on-change (fn [e]
                    (let [text (-> e
                                   .-target
                                   .-value)
                          iteration (iteration-of text)]
                      (when on-refused (on-refused (when-not iteration text)))
                      (when iteration (on-change iteration))))}]
     ;; Always there: a change of its text is read by a screen reader, its arrival may not be
     [:span {:id error-id
             :role "alert"
             :style {:flex "1 1 100%"
                     :color (color :red)}}
      (cond
        (nil? refused) nil
        (str/blank? refused) (tr :iteration-missing)
        :else (str "« " refused " » " (tr :iteration-refused)))]]))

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

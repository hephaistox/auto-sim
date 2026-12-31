(ns auto-sim.ui.story-guide
  "What leads the visitor through a story at their own pace: the steps of the story, and the buttons going from one to
  the other. Hiccup only, styles inline (CSP compatible), no state."
  (:require
   [auto-sim.ui.palette :refer [color]]))

(def dic
  "The texts of the guide, in French, English and Polish."
  {:next {:fr "Suivant"
          :en "Next"
          :pl "Dalej"}
   :previous {:fr "Précédent"
              :en "Previous"
              :pl "Wstecz"}
   :restart {:fr "Recommencer"
             :en "Start again"
             :pl "Od początku"}
   :pause {:fr "Pause"
           :en "Pause"
           :pl "Pauza"}
   :resume {:fr "Reprendre"
            :en "Resume"
            :pl "Wznów"}
   :again {:fr "Revoir"
           :en "Replay"
           :pl "Powtórz"}
   :to-listening {:fr "Passer en audio : la voix lit et enchaîne les étapes"
                  :en "Switch to audio: the voice reads, one step after the other"
                  :pl "Włącz dźwięk: głos czyta i przechodzi przez kolejne etapy"}
   :to-reading {:fr "Passer en lecture : vous avancez à votre rythme"
                :en "Switch to reading: you go on at your own pace"
                :pl "Przejdź do czytania: przechodzisz dalej we własnym tempie"}
   :steps {:fr "Étapes du récit"
           :en "Steps of the story"
           :pl "Etapy opowieści"}
   :home {:fr "Introduction et réglages"
          :en "Introduction and settings"
          :pl "Wprowadzenie i ustawienia"}})

(defn steps
  "The steps of the story: one segment per step, filled up to the current one. `:titles` are the ones of the steps,
  `:current` the index of the current one. With `:on-go`, a segment is a button, called with its index; without it, for a
  screen too narrow to touch them, they only show the progress. Before them, and apart, a button calls `:on-home`, without
  argument: the page before the story, where its settings are."
  [{:keys [tr titles current on-go on-home]}]
  [:div {:style {:display "flex"
                 :align-items "center"
                 :gap "0.6rem"
                 ;; Wide enough for its buttons, else what is beside it goes under it
                 :flex (if on-go "1 1 30rem" "1 1 0")
                 :min-width 0}}
   [:button {:on-click (fn [_] (on-home))
             :title (tr :home)
             :aria-label (tr :home)
             :style {:flex "0 0 auto"
                     :min-width "2.4rem"
                     :min-height "2.4rem"
                     :padding 0
                     :border-radius "8px"
                     :border (str "1px solid " (color :control-line))
                     :background (color :card)
                     :color (color :text)
                     :font-family "inherit"
                     :font-size "1.2rem"
                     :cursor "pointer"}}
    "⌂"]
   (into [:div
          (cond-> {:style {:display "flex"
                           :flex "1 1 0"
                           :min-width 0
                           :gap (if on-go "0" "2px")}}
            on-go (assoc :role "group" :aria-label (tr :steps))
            (not on-go) (assoc :aria-hidden true))]
         (map-indexed
          (fn [i title]
            (let [current? (= i current)
                  mark [:span {:style {:display "block"
                                       :height (if current? "10px" "6px")
                                       :border-radius "5px"
                                       :background (color (if (<= i current) :accent :line))
                                       :transition "background 0.4s"}}]]
              (if on-go
                [:button {:title (str (inc i) ". " title)
                          :aria-label (str (inc i) ". " title)
                          :aria-current (when current? "step")
                          :on-click (fn [_] (on-go i))
                          ;; Tall enough to be touched (WCAG 2.5.8), though the mark is thin
                          :style {:flex "1 1 0"
                                  :min-width "24px"
                                  :height "28px"
                                  :padding "0 2px"
                                  :border "none"
                                  :background "none"
                                  :cursor "pointer"}}
                 mark]
                [:span {:style {:flex "1 1 0"
                                :align-self "center"}}
                 mark]))))
         titles)])

(defn- small-button
  [text disabled? on-click]
  [:button {:disabled disabled?
            :on-click (fn [_] (on-click))
            :style {:flex "1 1 auto"
                    ;; The same for Pause, Resume and Replay: a text changing moves nothing
                    :min-width "7.4rem"
                    :min-height "2.4rem"
                    :padding "0.3rem 0.6rem"
                    :border-radius "8px"
                    :border (str "1px solid " (color :control-line))
                    :background (color :card)
                    :color (color :text)
                    :font-family "inherit"
                    :font-size "0.95rem"
                    :white-space "nowrap"
                    :cursor (if disabled? "default" "pointer")
                    :opacity (if disabled? 0.4 1)}}
   text])

(defn- previous-button
  [{:keys [tr first? on-previous]}]
  [small-button (str "← " (tr :previous)) first? on-previous])

(defn- current-button
  "What the current step does, or does again."
  [{:keys [tr status on-pause on-resume on-again]}]
  (case status
    :playing [small-button (str "❚❚ " (tr :pause)) false on-pause]
    :paused [small-button (str "▶ " (tr :resume)) false on-resume]
    :done [small-button (str "↻ " (tr :again)) false on-again]))

(defn mode-button
  "The loudspeaker, going from a mode to the other, `:listening?` or reading; nothing without `:on-mode`, when there is no
  voice."
  [{:keys [tr listening? on-mode]}]
  (when on-mode
    (let [label (tr (if listening? :to-reading :to-listening))]
      [:button {:on-click (fn [_] (on-mode))
                :title label
                :aria-label label
                :style {:flex "0 0 auto"
                        :min-width "2.6rem"
                        :min-height "2.4rem"
                        :padding 0
                        :border-radius "8px"
                        :border (str "1px solid " (color :accent))
                        :background (color (if listening? :accent :card))
                        :color (color (if listening? :on-accent :accent))
                        :font-size "1.1rem"
                        :cursor "pointer"}}
       (if listening? "🔊" "🔇")])))

(defn- big-button
  [text help ready? on-click]
  [:button {:on-click (fn [_] (on-click))
            :style {:display "block"
                    :width "100%"
                    :min-height "3.6rem"
                    :padding "0.5rem 1rem"
                    :border-radius "10px"
                    :border "none"
                    :background (color :accent)
                    :color (color :on-accent)
                    :font-family "inherit"
                    :box-shadow (if ready?
                                  (str "0 0 0 3px " (color :card) ", 0 0 0 6px " (color :accent))
                                  "none")
                    :transition "box-shadow 0.4s"
                    :cursor "pointer"}}
   [:span {:style {:display "block"
                   :font-size "1.25rem"
                   :font-weight 700}}
    text]
   (when help
     [:span {:style {:display "block"
                     :font-size "0.85rem"}}
      help])])

(defn main-button
  "The main button of the mode: the next step, told by its title, for a visitor reading; pause or resume for one listening.
  At the end of the story, both offer to start again. See [[controls]] for its keys."
  [{:keys [tr listening? next-title status on-next on-restart on-pause on-resume]}]
  (cond
    (and (nil? next-title) (or (not listening?) (= :done status)))
    [big-button (str "↺ " (tr :restart)) nil (= :done status) on-restart]
    (not listening?) [big-button (str (tr :next) " →") next-title (= :done status) on-next]
    (= :playing status) [big-button (str "❚❚ " (tr :pause)) nil false on-pause]
    :else [big-button (str "▶ " (tr :resume)) nil true on-resume]))

(defn controls
  "The buttons beside the [[steps]]. Listening, the voice goes on by itself: start again, and the loudspeaker. Reading, the
  visitor goes at their own pace: go back, stop or replay the current step too. These keys are the ones of [[main-button]],
  [[mode-button]] and [[compact]] too:

  * `:listening?`, the mode: the voice reads the steps one after the other, or the visitor does;
  * `:next-title`, the title of the next step, `nil` at the last one;
  * `:first?`, whether the current step is the first one;
  * `:status`, of the current step: `:playing`, `:paused`, or `:done`;
  * `:on-next`, `:on-previous`, `:on-restart`, `:on-pause`, `:on-resume`, `:on-again` and `:on-mode`, functions without
    argument, `:on-mode` being `nil` when there is no voice."
  [{:keys [tr listening? on-restart]
    :as opts}]
  [:div {:style {:display "flex"
                 :flex-wrap "wrap"
                 :align-items "center"
                 :justify-content "flex-end"
                 :margin-left "auto"
                 :gap "0.5rem"}}
   (when-not listening? [previous-button opts])
   (when-not listening? [current-button opts])
   ;; At the right, with the loudspeaker: they stay in place from a mode to the other
   [small-button (str "↺ " (tr :restart)) false on-restart]
   [mode-button opts]])

(defn compact
  "The buttons on one row, for the bottom of a phone: the main one, alone when listening. See [[controls]] for its keys."
  [{:keys [listening?]
    :as opts}]
  [:div {:style {:display "flex"
                 :gap "0.5rem"
                 :align-items "stretch"}}
   (when-not listening?
     [:div {:style {:display "flex"
                    :flex-direction "column"
                    :gap "0.3rem"
                    :flex "0 0 8rem"}}
      [previous-button opts]
      [current-button opts]])
   [:div {:style {:flex "1 1 0"
                  :min-width 0}}
    [main-button opts]]])

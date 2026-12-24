(ns auto-sim.ui.story-guide
  "What leads the visitor through a story at their own pace: the steps of the story, and the buttons going from one to
  the other. Hiccup only, styles inline (CSP compatible), no state."
  (:require
   [auto-sim.ui.palette :refer [color]]))

(def dic
  "The texts of the guide, in French and English."
  {:next {:fr "Suivant"
          :en "Next"}
   :previous {:fr "Précédent"
              :en "Previous"}
   :restart {:fr "Recommencer"
             :en "Start again"}
   :pause {:fr "Pause"
           :en "Pause"}
   :resume {:fr "Reprendre"
            :en "Resume"}
   :again {:fr "Revoir"
           :en "Replay"}
   :auto {:fr "Enchaîner tout seul"
          :en "Go on by itself"}
   :step-of {:fr "Étape"
             :en "Step"}
   :steps {:fr "Étapes du récit"
           :en "Steps of the story"}
   :out-of {:fr "sur"
            :en "of"}})

(defn steps
  "The steps of the story: how far it is, in words, and one segment per step, filled up to the current one. `:titles` are
  the ones of the steps, `:current` the index of the current one. With `:on-go`, a segment is a button, called with its
  index; without it, for a screen too narrow to touch them, they only show the progress."
  [{:keys [tr titles current on-go]}]
  [:div {:style {:display "flex"
                 :align-items "center"
                 :gap "0.8rem"
                 :flex "1 1 0"
                 :min-width 0}}
   [:span {:style {:white-space "nowrap"
                   :font-weight 600
                   :font-variant-numeric "tabular-nums"
                   :color (color :muted)}}
    (str (tr :step-of) " " (inc current) " " (tr :out-of) " " (count titles))]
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
            :style {:flex "1 1 0"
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

(defn- next-button
  [{:keys [tr next-title ready? on-next on-restart]}]
  [:button {:on-click (fn [_] ((if next-title on-next on-restart)))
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
    (if next-title (str (tr :next) " →") (str "↺ " (tr :restart)))]
   (when next-title
     [:span {:style {:display "block"
                     :font-size "0.85rem"}}
      next-title])])

(defn guide
  "The buttons leading the visitor: the next step, by far the main one, told by its title, and under it the previous one
  and what the current one does.

  * `:next-title`, the title of the next step, `nil` at the last one, which offers to start again;
  * `:first?`, whether the current step is the first one;
  * `:status`, of the current step: `:playing`, `:paused`, or `:done`, which lights the next one up;
  * `:auto?`, whether the steps follow one another by themselves;
  * `:on-next`, `:on-previous`, `:on-restart`, `:on-pause`, `:on-resume`, `:on-again` and `:on-auto`, functions without
    argument;
  * `:compact?`, on one row, for the bottom of a phone."
  [{:keys [tr first? status auto? on-previous on-pause on-resume on-again on-auto compact?]
    :as opts}]
  (let [previous [small-button (str "← " (tr :previous)) first? on-previous]
        current (case status
                  :playing [small-button (str "❚❚ " (tr :pause)) false on-pause]
                  :paused [small-button (str "▶ " (tr :resume)) false on-resume]
                  :done [small-button (str "↻ " (tr :again)) false on-again])
        next-step [next-button (assoc opts :ready? (= :done status))]
        auto [:label {:style {:display "flex"
                              :align-items "center"
                              :justify-content "center"
                              :gap "0.4rem"
                              :min-height "24px"
                              :font-size "0.9rem"
                              :color (color :muted)
                              :cursor "pointer"}}
              [:input {:type "checkbox"
                       :checked (boolean auto?)
                       :on-change (fn [_] (on-auto))}]
              (tr :auto)]
        row {:display "flex"
             :gap "0.5rem"}]
    (if compact?
      [:div {:style (assoc row :align-items "stretch")}
       [:div {:style {:display "flex"
                      :flex-direction "column"
                      :gap "0.3rem"
                      :flex "0 0 8rem"}}
        previous
        current]
       [:div {:style {:flex "1 1 0"
                      :min-width 0
                      :display "flex"
                      :flex-direction "column"
                      :justify-content "space-between"
                      :gap "0.4rem"}}
        next-step
        auto]]
      [:div {:style {:display "flex"
                     :flex-direction "column"
                     :gap "0.7rem"}}
       next-step
       [:div {:style row}
        previous
        current]
       auto])))

(ns auto-sim.ui.estimate-card
  "The card of an estimation refining itself, e.g. while a simulation runs: the estimation now, beside the value it looks
  for when it is known, and the gap between them; hovered or pressed, the estimation tells how it is computed. Where
  `auto-sim.ui.convergence-chart` shows the estimations one after the other, the card shows the last one.

  Hiccup, styles inline (CSP compatible), nothing of the browser: whether the explanation is shown is given by the caller,
  which keeps that state."
  (:require
   [auto-sim.ui.palette :refer [color]]))

(def ^:private digits
  "Numbers in figures of equal width, so a number changing does not move what is around it."
  {:font-variant-numeric "tabular-nums"})

(def ^:private big-number
  (merge digits
         {:font-size "clamp(1.8rem, 6.5vw, 2.8rem)"
          :font-weight 800
          :line-height 1.1}))

(defn- heading
  [text]
  [:h3 {:style {:margin 0
                :font-size "0.8rem"
                :font-weight 700
                :letter-spacing "0.05em"
                :text-transform "uppercase"
                :color (color :muted)}}
   text])

(def ^:private side
  {:flex "1 1 13rem"
   :text-align "center"
   :padding "0.5rem"
   :border-radius "8px"
   :min-width 0})

(defn- explanation-box
  [explanation]
  [:div {:style (merge digits
                       {:position "absolute"
                        :top "100%"
                        :right 0
                        :z-index 2
                        :margin-top "0.3rem"
                        :white-space "normal"
                        :width "max-content"
                        :max-width "22rem"
                        :text-align "left"
                        :background (color :card)
                        :border (str "1px solid " (color :line))
                        :border-left (str "4px solid " (color :accent))
                        :border-radius "8px"
                        :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                        :padding "0.5rem 0.75rem"
                        :font-size "0.95rem"
                        :line-height 1.5
                        :color (color :text)})}
   explanation])

(defn- keyboard-click?
  "Whether the click `e` comes from the keyboard: a mouse or a finger counts its clicks in `detail`."
  [e]
  #?(:cljs (zero? (.-detail e))
     :clj (nil? e)))

(defn- estimate-button
  "The estimation `shown`, as a button telling how it is computed, reached by the keyboard too."
  [shown explain-label expanded? explained? explain!]
  [:button {:type "button"
            :aria-expanded expanded?
            :title explain-label
            ;; The mouse opens it before the click
            :on-click (fn [e] (explain! (not (and explained? (keyboard-click? e)))))
            :on-blur (fn [_] (explain! false))
            :style (merge big-number
                          {:padding 0
                           :border "none"
                           :background "none"
                           :font-family "inherit"
                           :color (color :accent)
                           :cursor "help"})}
   shown])

(defn estimate-card
  "The card of an estimation, from the map `options`:

  * `:title`, written above, optional;
  * `:estimate`, the estimation: its `:label`, its `:value`, `nil` when there is none yet, shown as `—`, and the
    `:digits` it is written with;
  * `:ci`, the bounds of its confidence interval, written under it with `:ci-label`, optional;
  * `:target`, the value looked for, optional: its `:label`, its `:value`, its `:digits` and a `:suffix`, e.g. `…` for a
    value cut; with it, the gap to the target, written after `:gap-label`, with the digits of the estimation;
  * `:explanation`, hiccup telling how the estimation is computed, shown under it when `:explained?` and the estimation
    has a value; `:on-explain`, called with whether to show it when the estimation is hovered or left, pressed or loses
    the focus; `:explain-label`, the question it answers, told on the estimation. Closing it with Escape is left to the
    caller;
  * `:fmt`, the function writing a number `x` with `digits` decimals, e.g. in the language of the page."
  [{:keys [title
           estimate
           ci
           ci-label
           target
           gap-label
           explanation
           explain-label
           explained?
           on-explain
           fmt]}]
  (let [{estimate-label :label
         mean :value
         estimate-digits :digits}
        estimate
        {target-label :label
         target-value :value
         target-digits :digits
         :keys [suffix]}
        target
        explain! (fn [show?] (when on-explain (on-explain show?)))
        shown (if (some? mean) (fmt mean estimate-digits) "—")
        expanded? (boolean (and explained? explanation (some? mean)))]
    [:div {:style {:padding "0.8rem"
                   :border-radius "8px"
                   :background (color :accent-soft)
                   :color (color :text)}}
     (when title
       [:div {:style {:font-size "1.5rem"
                      :font-weight 800
                      :color (color :text)
                      :text-align "center"}}
        title])
     [:div {:style {:display "flex"
                    :flex-direction "row-reverse"
                    :align-items "stretch"
                    :flex-wrap "wrap-reverse"
                    :gap "0.8rem"
                    :margin-top "0.4rem"}}
      [:div
       (cond-> {:style (merge side {:position "relative"})}
         explanation (assoc :on-mouse-enter (fn [_] (explain! true))
                            :on-mouse-leave (fn [_] (explain! false))))
       [heading estimate-label]
       (when expanded? [explanation-box explanation])
       (if explanation
         (estimate-button shown explain-label expanded? explained? explain!)
         [:div {:style (assoc big-number :color (color :accent))}
          shown])
       (when (and ci (some? mean))
         (let [[low high] ci]
           [:div {:style (merge digits
                                {:font-size "0.85rem"
                                 :color (color :muted)})}
            (str ci-label " [" (fmt low estimate-digits) " ; " (fmt high estimate-digits) "]")]))]
      (when target
        [:div {:style (merge side
                             {:background (color :card)
                              :border (str "1px solid " (color :line))
                              :display "flex"
                              :flex-direction "column"
                              :justify-content "space-between"})}
         [heading target-label]
         [:div {:style (assoc big-number :color (color :text))}
          (str (fmt target-value target-digits) suffix)]])]
     (when target
       [:div {:style (merge digits
                            {:font-size "0.95rem"
                             :color (color :muted)
                             :text-align "center"
                             :margin-top "0.2rem"})}
        (str gap-label
             " : "
             (if (some? mean) (fmt (abs (- mean target-value)) estimate-digits) "—"))])]))

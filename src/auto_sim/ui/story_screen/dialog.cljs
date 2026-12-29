(ns auto-sim.ui.story-screen.dialog
  "The questions the screen asks before telling its story (#79), in the modal dialog of the browser: the page behind
  is out of reach, the keyboard stays in the dialog. Every question behaves the same way:

  * Escape, or a click on the page around the dialog, leaves it;
  * a double click on a choice chooses it and answers, as the button of the answer would; a double click selects no
    text in the dialog."
  (:require
   [auto-sim.ui.palette     :refer [color]]
   [auto-sim.ui.story-views :as sim-views]
   [reagent.core            :as r]))

(def dic
  "The texts of the questions, in French and English."
  {:ask-level {:fr "Quel niveau de lecture ?"
               :en "Which reading level?"}
   :lasts {:fr "Le récit dure environ"
           :en "The story lasts about"}
   :ask-level-help {:fr "Vous pourrez en changer à tout moment."
                    :en "You can change it at any time."}
   :discovery-help {:fr "Sans calcul, pour découvrir"
                    :en "No maths, to discover"}
   :school-help {:fr "Avec les calculs du lycée"
                 :en "With high school maths"}
   :expert-help {:fr "Avec la théorie"
                 :en "With the theory"}
   :start {:fr "Commencer"
           :en "Start"}
   :ask-voice {:fr "Écouter le récit ?"
               :en "Listen to the story?"}
   :ask-voice-help {:fr "Le navigateur attend votre accord pour lire le récit à voix haute."
                    :en "The browser waits for your consent to read the story aloud."}
   :allow-voice {:fr "Activer la voix"
                 :en "Turn the voice on"}
   :without-voice {:fr "Continuer sans la voix"
                   :en "Go on without the voice"}})

(defn- outside?
  "Whether the click `e` is out of the box of the `dialog`, on the page shaded around it: the browser gives such a click
  to the dialog itself."
  [dialog e]
  (let [b (.getBoundingClientRect dialog)
        x (.-clientX e)
        y (.-clientY e)]
    (and (identical? dialog (.-target e))
         (not (and (<= (.-left b) x (.-right b)) (<= (.-top b) y (.-bottom b)))))))

(defn- answer-on-double-click!
  "A double click on a choice of the dialog, a radio button or its label, sends the form holding it."
  [e]
  (when-let [choice (some-> (.-target e)
                            (.closest "label, input[type=radio]"))]
    (when (or (= "radio" (.-type choice)) (.querySelector choice "input[type=radio]"))
      (some-> (.closest choice "form")
              .requestSubmit))))

(defn- modal
  "A modal dialog named `title`; `on-leave` is called when the visitor leaves it, with Escape or by a click around it."
  [_opts & _children]
  (let [dialog (atom nil)]
    (r/create-class
     {:display-name "modal"
      :component-did-mount #(.showModal @dialog)
      ;; Gives the focus back to the element which had it
      :component-will-unmount #(some-> @dialog
                                       .close)
      :reagent-render (fn [{:keys [title on-leave]} & children]
                        [:dialog {:ref #(when % (reset! dialog %))
                                  :aria-labelledby "sim-dialog-title"
                                  ;; Closed by the state, not by the browser
                                  :on-cancel (fn [e] (.preventDefault e) (on-leave))
                                  :on-click #(when (outside? @dialog %) (on-leave))
                                  :on-double-click answer-on-double-click!
                                  ;; The second press of a double click would select a word
                                  :on-mouse-down #(when (< 1 (.-detail %)) (.preventDefault %))
                                  :style {:width "min(30rem, calc(100vw - 2rem))"
                                          :box-sizing "border-box"
                                          :max-height "calc(100vh - 2rem)"
                                          :overflow-y "auto"
                                          :margin "auto"
                                          :padding "1.4rem"
                                          :border (str "1px solid " (color :line))
                                          :border-radius "12px"
                                          :background (color :card)
                                          :color (color :text)
                                          :font-family "ui-sans-serif, system-ui, sans-serif"
                                          ;; The backdrop can't have an inline style
                                          :box-shadow "0 0 0 100vmax rgba(20, 30, 40, 0.55)"}}
                         (into [:<>
                                [:h2 {:id "sim-dialog-title"
                                      :style {:margin "0 0 0.4rem"
                                              :font-size "1.4rem"
                                              :color (color :text)}}
                                 title]]
                               children)])})))

(defn- button
  [{:keys [primary?]
    :as attrs}
   text]
  [:button
   (merge {:type "button"
           :style {:padding "0.6rem 1rem"
                   :border-radius "8px"
                   :border (str "1px solid " (color :accent))
                   :background (color (if primary? :accent :card))
                   :color (color (if primary? :on-accent :accent))
                   :font-size "1rem"
                   :font-weight 600
                   :cursor "pointer"}}
          (dissoc attrs :primary?))
   text])

(def ^:private actions-style
  {:display "flex"
   :flex-wrap "wrap"
   :justify-content "flex-end"
   :gap "0.6rem"
   :margin-top "1.2rem"})

(def ^:private help-style
  {:margin "0 0 1rem"
   :color (color :muted)})

(defn level-question
  "Asks the level of reading among `levels`, `default-level` chosen at first; `on-answer` is called with the level
  chosen, also when the visitor leaves the dialog. `minutes`, optional, tells how long the story lasts at a level, in minutes."
  [{:keys [default-level]}]
  (let [chosen (r/atom default-level)]
    (fn [{:keys [levels minutes tr on-answer]}]
      [modal {:title (tr :ask-level)
              :on-leave #(on-answer @chosen)}
       [:p {:style help-style}
        (when minutes
          (let [n (minutes @chosen)] (str (tr :lasts) " " n (if (= 1 n) " minute. " " minutes. "))))
        (tr :ask-level-help)]
       [:form {:on-submit (fn [e] (.preventDefault e) (on-answer @chosen))}
        [:div {:role "radiogroup"
               :aria-labelledby "sim-dialog-title"
               :style {:display "flex"
                       :flex-direction "column"
                       :gap "0.5rem"}}
         (doall
          (for [l levels
                :let [on? (= l @chosen)]]
            ^{:key l}
            [:label {:style {:display "flex"
                             :align-items "center"
                             :gap "0.8rem"
                             :padding "0.6rem 0.8rem"
                             :border-radius "8px"
                             :border (str "1px solid " (color (if on? :accent :control-line)))
                             :background (color (if on? :accent-soft :card))
                             :cursor "pointer"}}
             [:input {:type "radio"
                      :name "sim-level"
                      :value (name l)
                      :checked on?
                      :auto-focus on?
                      :on-change #(reset! chosen l)
                      :style {:accent-color (color :accent)}}]
             [sim-views/face l (color (if on? :accent :muted))]
             [:span
              [:strong (tr l)]
              [:br]
              [:span {:style {:color (color (if on? :text :muted))
                              :font-size "0.9rem"}}
               (tr (keyword (str (name l) "-help")))]]]))]
        [:div {:style actions-style}
         [button {:type "submit"
                  :primary? true}
          (tr :start)]]]])))

(defn voice-question
  "Tells that the browser refused to play the voice; `on-answer` is called with true to turn it on, with false to go on
  without it, as when the visitor leaves the dialog."
  [{:keys [tr on-answer]}]
  [modal {:title (tr :ask-voice)
          :on-leave #(on-answer false)}
   [:p {:style help-style}
    (tr :ask-voice-help)]
   [:div {:style actions-style}
    [button {:on-click #(on-answer false)}
     (tr :without-voice)]
    [button {:on-click #(on-answer true)
             :auto-focus true
             :primary? true}
     (tr :allow-voice)]]])

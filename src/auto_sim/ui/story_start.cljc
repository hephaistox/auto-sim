(ns auto-sim.ui.story-start
  "The page before a story: what it is about, the level of reading, and one button per mode to start it, listening to it or
  reading it. It is no step of the story: it is not read aloud, and nothing goes on without the visitor.
  Hiccup only, styles inline (CSP compatible), no state."
  (:require
   [auto-sim.ui.palette     :refer [color]]
   [auto-sim.ui.story-views :as sim-views]))

(def dic
  "The texts of the page, in French, English and Polish."
  {:start-listening {:fr "Démarrer en audio"
                     :en "Start with audio"
                     :pl "Zacznij z dźwiękiem"}
   :listening-help {:fr "La voix lit et enchaîne les étapes"
                    :en "The voice reads, one step after the other"
                    :pl "Głos czyta i przechodzi przez kolejne etapy"}
   :start-reading {:fr "Démarrer en lecture"
                   :en "Start reading"
                   :pl "Zacznij czytać"}
   :reading-help {:fr "Vous avancez à votre rythme"
                  :en "You go on at your own pace"
                  :pl "Przechodzisz dalej we własnym tempie"}
   :resume-listening {:fr "Reprendre en audio"
                      :en "Resume with audio"
                      :pl "Wznów z dźwiękiem"}
   :resume-reading {:fr "Reprendre en lecture"
                    :en "Resume reading"
                    :pl "Wznów czytanie"}
   :left-at {:fr "Vous en étiez à :"
             :en "You were at:"
             :pl "Ostatni etap:"}
   :start-again {:fr "Repartir du début"
                 :en "Go back to the beginning"
                 :pl "Wróć do początku"}
   :discovery-help {:fr "Sans calcul, pour découvrir"
                    :en "No maths, to discover"
                    :pl "Bez obliczeń, na początek"}
   :school-help {:fr "Avec les calculs du lycée"
                 :en "With high school maths"
                 :pl "Z matematyką z liceum"}
   :expert-help {:fr "Avec la théorie"
                 :en "With the theory"
                 :pl "Z teorią"}
   :minute {:fr "minute"
            :en "minute"
            :pl "minuty"}
   :minutes {:fr "minutes"
             :en "minutes"
             :pl "minut"}
   :lasts {:fr "environ"
           :en "about"
           :pl "około"}
   :voice-refused
   {:fr "Le navigateur attend votre accord pour la voix : démarrez en audio pour le donner."
    :en "The browser waits for your consent to the voice: start with audio to give it."
    :pl "Przeglądarka czeka na zgodę na głos: zacznij z dźwiękiem, aby jej udzielić."}})

(defn- level-choice
  [{:keys [tr level on-level]} l]
  (let [on? (= l level)]
    [:label {:style {:display "flex"
                     :flex "1 1 13em"
                     :align-items "center"
                     :gap "0.7rem"
                     :padding "0.8em 1em"
                     :border-radius "10px"
                     :border (str "1px solid " (color (if on? :accent :control-line)))
                     :background (color (if on? :accent-soft :card))
                     :text-align "left"
                     :cursor "pointer"}}
     [:input {:type "radio"
              :name "sim-level"
              :value (name l)
              :checked on?
              :on-change (fn [_] (on-level l))
              :style {:accent-color (color :accent)}}]
     [sim-views/face l (color (if on? :accent :muted))]
     [:span
      [:strong (tr l)]
      [:br]
      [:span {:style {:color (color (if on? :text :muted))
                      :font-size "0.9em"}}
       (tr (keyword (str (name l) "-help")))]]]))

(defn- start-button
  [{:keys [text help main? focus? on-click]}]
  [:button {:on-click (fn [_] (on-click))
            :auto-focus (boolean focus?)
            :style {:flex "1 1 16em"
                    :min-height "4.4em"
                    :padding "0.7em 1.2em"
                    :border-radius "10px"
                    :border (str "2px solid " (color :accent))
                    :background (color (if main? :accent :card))
                    :color (color (if main? :on-accent :accent))
                    :font-family "inherit"
                    :font-size "1em"
                    :cursor "pointer"}}
   [:span {:style {:display "block"
                   :font-size "1.25em"
                   :font-weight 700}}
    text]
   [:span {:style {:display "block"
                   :font-size "0.9em"}}
    help]])

(defn start
  "The page before a story:

  * `:title` and `:text`, optional, what the story is about, `**…**` marking the words to emphasize;
  * `:levels`, the levels of reading, `:level`, the one chosen, and `:on-level`, called with another one;
  * `:on-listen` and `:on-read`, called without argument by the two buttons starting the story, one per mode: the voice
    reads it, or the visitor does; `:on-listen` is `nil` when there is no voice;
  * `:minutes`, optional, how long the story lasts, listened to;
  * `:voice-refused?`, whether the browser refused to play the voice before the visitor touched the page;
  * `:resume-title`, the title of the step the visitor left, if any: the buttons go back to it, unless `:on-restart`, called
    without argument, forgets it;
  * `:focus`, `:listen` or `:read`, the button taking the focus when the visitor comes back to this page from the story."
  [{:keys
    [tr title text levels minutes on-listen on-read voice-refused? resume-title on-restart focus]
    :as opts}]
  [:section {:id "sim-start"
             :aria-labelledby (when title "sim-start-title")
             :aria-label (when-not title (tr :start-reading))
             :style {:display "flex"
                     :flex-direction "column"
                     :align-items "center"
                     :justify-content "center"
                     ;; Everything inside is in `em`: the page grows with the screen, and fills its height
                     :font-size "clamp(1rem, 0.55rem + 0.6vw, 1.5rem)"
                     :box-sizing "border-box"
                     :min-height "min(calc(100vh - 9rem), 60rem)"
                     :gap "clamp(1.4rem, 4.5vh, 3.2rem)"
                     :padding "clamp(1.4rem, 5vw, 3.5rem) clamp(1rem, 4vw, 2.5rem)"
                     :background (color :card)
                     :border (str "1px solid " (color :line))
                     :border-top (str "5px solid " (color :accent))
                     :border-radius "10px"
                     :box-shadow "0 4px 16px rgba(44, 62, 80, 0.12)"
                     :color (color :text)
                     :text-align "center"}}
   (when title
     [:h2 {:id "sim-start-title"
           :style {:margin 0
                   :font-size "clamp(1.6rem, 4vw, 2.4em)"
                   :line-height 1.2}}
      title])
   (when text
     [:p {:style {:margin 0
                  :max-width "33em"
                  :font-size "1.2em"
                  :line-height 1.55}}
      [sim-views/rich-text text]])
   (into [:div {:role "radiogroup"
                :aria-label (tr :level)
                :style {:display "flex"
                        :flex-wrap "wrap"
                        :gap "0.9em"
                        :width "100%"
                        :max-width "54em"}}]
         (map (fn [l] ^{:key l} [level-choice opts l]))
         levels)
   (when resume-title
     [:div {:style {:display "flex"
                    :flex-wrap "wrap"
                    :align-items "center"
                    :justify-content "center"
                    :gap "0.4rem 0.8rem"}}
      [:span (tr :left-at) " " [:strong resume-title]]
      [:button {:on-click (fn [_] (on-restart))
                :style {:min-height "28px"
                        :padding "0.3rem 0.8rem"
                        :border-radius "8px"
                        :border (str "1px solid " (color :control-line))
                        :background (color :card)
                        :color (color :text)
                        :font-family "inherit"
                        :font-size "0.95rem"
                        :cursor "pointer"}}
       (str "↺ " (tr :start-again))]])
   [:div {:style {:display "flex"
                  :flex-wrap "wrap"
                  :gap "0.9em"
                  :width "100%"
                  :max-width "46em"}}
    (when on-listen
      [start-button {:text (str "🔊 " (tr (if resume-title :resume-listening :start-listening)))
                     :help (str (tr :listening-help)
                                (when minutes
                                  (str ", " (tr :lasts)
                                       "\u00a0" minutes
                                       "\u00a0" (tr (if (= 1 minutes) :minute :minutes)))))
                     :main? true
                     :focus? (= :listen focus)
                     :on-click on-listen}])
    [start-button {:text (str (tr (if resume-title :resume-reading :start-reading)) " →")
                   :help (tr :reading-help)
                   :main? (nil? on-listen)
                   :focus? (= :read focus)
                   :on-click on-read}]]
   (when voice-refused?
     [:p {:role "status"
          :style {:margin 0
                  :color (color :muted)}}
      (tr :voice-refused)])])

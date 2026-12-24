(ns auto-sim.story-screen
  "The screen of a story (#75, #76, #77): one React component telling a story (`auto-sim.story`) over a simulation
  (`auto-sim.engine.pilot`), around the views of the application.

  The story is told in scenes. Played, a scene is read, with the time to read it or the voice reading it, while its
  draws are played; the screen appears part by part. Each scene puts the focus on some views, the others fade. The slider
  runs over the scenes, each one taking the same length, so the start is as reachable as the end. Moving in the story
  keeps it playing if it plays, paused if it is paused (#79).

  At the first visit, the level of reading is asked before the story starts, then the story plays, aloud. The browser may
  refuse to play a sound before the visitor has touched the page: the story waits for the visitor to allow it.

  Every view keeps its place from the start: nothing moves when a view appears. Three layouts follow the width of the
  screen; on a narrow one, the view in focus is brought into sight. On a phone, the controls and the levels are folded.

  The browser keeps where the visitor stopped, the voice, the settings and the level (`localStorage`), once the visitor
  has used a control: a page only opened writes nothing. The address may
  give the scene to start at, the level and no voice (`?scene=6&level=expert&voice=off`), which win over it.

  Styles are inline (CSP compatible), colors are CSS variables (`auto-sim.ui.palette`)."
  (:require
   ["react-dom"                   :as react-dom]
   [auto-sim.engine.anomalies     :as sim-anomalies]
   [auto-sim.story                :as sim-story]
   [auto-sim.story-player         :as sim-player]
   [auto-sim.story-screen.browser :as sim-browser]
   [auto-sim.story-screen.dialog  :as sim-dialog]
   [auto-sim.story-screen.reader  :as sim-reader]
   [auto-sim.story-screen.voice   :as sim-voice]
   [auto-sim.ui.control-bar       :as sim-bar]
   [auto-sim.ui.palette           :refer [color forced-colors visually-hidden]]
   [auto-sim.ui.story-views       :as sim-views]
   [clojure.string                :as str]
   [reagent.core                  :as r]))

(def dic
  "The texts of the screen, in French and English."
  (merge sim-bar/dic
         sim-views/dic
         sim-dialog/dic
         {:close {:fr "Fermer"
                  :en "Close"}
          :draws {:fr "Tirages"
                  :en "Draws"}
          :pace {:fr "Rythme"
                 :en "Pace"}
          :controls {:fr "Commandes"
                     :en "Controls"}
          :story {:fr "Le récit"
                  :en "The story"}
          :voice-on {:fr "Voix activée"
                     :en "Voice on"}
          :voice-off {:fr "Écouter"
                      :en "Listen"}
          :tutorials {:fr "Mode d'emploi"
                      :en "How-to"}
          :scene {:fr "Scène"
                  :en "Scene"}
          :settings {:fr "Réglages"
                     :en "Settings"}}))

(def paces
  "The paces of the story the user can choose: the whole story, voice, pauses and draws, read slower or faster."
  [0.75 1 1.5])

(defn slot
  "`content` in a box of `width`, aligned on its right, in figures of equal width: a number changing does not move its
  neighbours."
  [width style content]
  [:span {:style (merge {:display "inline-block"
                         :width width
                         :text-align "right"
                         :font-variant-numeric "tabular-nums"}
                        style)}
   content])

;; ********************************************************************************
;; Controls
;; ********************************************************************************

(defn- close-menu
  [{:keys [scene]
    :as state-value}]
  (assoc state-value :menu? false :menu-closed scene))

(defn- actions
  [state]
  {:rewind #(sim-reader/go-to-scene! state 0)
   :back #(sim-reader/go! state sim-player/backward)
   :play #(sim-reader/play! state)
   :pause #(sim-reader/stop! state)
   :step #(sim-reader/go! state sim-player/forward)
   :fast-forward #(sim-reader/go! state sim-player/end)})

(defn- play-state
  "What the buttons need."
  [state tr]
  (let [state-value @state]
    {:tr tr
     :actions (actions state)
     :playing? (:playing? state-value)
     :at-start? (sim-player/at-start? state-value)
     :at-end? (sim-player/at-end? state-value)
     :ended? (sim-player/ended? state-value)}))

(defn- focus? [state-value k] (contains? (:focus (sim-player/scene state-value)) k))

(defn- story-bar
  "The buttons, the slider of the story and the settings. On a phone, the slider takes the whole width on top, the
  buttons share the row under it, the settings come last."
  [state tr]
  (let [{:keys [settings? lang tutorial?]
         i :scene
         :as state-value}
        @state
        phone? (sim-views/phone? state-value)
        nb-scenes (sim-player/nb-scenes state-value)
        tutorials [:label {:style {:display "inline-flex"
                                   :align-items "center"
                                   :min-height "24px"
                                   :color (color :text)
                                   :order (if phone? 2 0)
                                   :white-space "nowrap"}}
                   [:input {:type "checkbox"
                            :checked (boolean tutorial?)
                            :on-change #(swap! state (fn [v]
                                                       (-> v
                                                           (update :tutorial? not)
                                                           close-menu)))
                            :style {:width "24px"
                                    :height "24px"
                                    :margin "0 0.4rem 0 0"
                                    :accent-color (color :accent)}}]
                   (tr :tutorials)]]
    [sim-bar/bar {:highlighted? (focus? state-value :controls)
                  :style (when phone? {:gap "0.6rem 0.4rem"})}
     [sim-bar/buttons
      (assoc (play-state state tr)
             :style
             (when phone?
               {:order 2
                :flex "1 1 auto"
                :justify-content "space-around"}))]
     [sim-bar/cursor {:min 0
                      :max (dec (* sim-player/scene-steps nb-scenes))
                      :value (sim-player/position state-value)
                      :style {:flex (if phone? "1 1 100%" "1 1 240px")
                              :order (if phone? 1 0)}}
      (fn [v] (sim-reader/go! state #(sim-player/at-position % v)))
      [:span (tr :scene) " " (inc i) (str " / " nb-scenes)]
      [:span {:style {:color (color :muted)}}
       (tr :draws)
       " : "
       [slot "4.2em" {} (sim-player/n-shown state-value)]
       (when-not phone? (str " / " (:n (sim-player/end state-value))))]]
     (when phone? tutorials)
     (when-not phone?
       [:button {:title (tr :settings)
                 :aria-label (tr :settings)
                 :aria-expanded (boolean settings?)
                 :on-click #(swap! state update :settings? not)
                 :style {:padding "0.4rem 0.6rem"
                         :border-radius "8px"
                         :border (str "1px solid " (color :control-line))
                         :background (if settings? (color :accent-soft) (color :card))
                         :color (color :text)
                         :font-size "1.3rem"
                         :line-height 1
                         :cursor "pointer"}}
        "⚙"])
     (when (or phone? settings?)
       [:div {:style {:flex "1 0 100%"
                      :order 3
                      :display "flex"
                      :flex-wrap "wrap"
                      :gap "1rem"
                      :justify-content (if phone? "space-between" "flex-end")}}
        [:label {:style {:color (color :text)}}
         (tr :pace)
         " "
         [:select {:value (sim-player/pace state-value)
                   :style {:padding "0.3rem"
                           :min-height "28px"
                           :border-radius "6px"
                           :border (str "1px solid " (color :control-line))
                           :background (color :card)
                           :color (color :text)
                           :font-size "0.95rem"}
                   :on-change #(do (sim-reader/set-pace! state
                                                         (js/parseFloat (.. % -target -value)))
                                   (swap! state close-menu))}
          (for [p paces]
            ^{:key p}
            [:option {:value p}
             (str "×"
                  (cond-> (str p)
                    (= :fr lang) (str/replace "." ",")))])]]
        (when-not phone? tutorials)])]))

(defn- controls
  "The control bar; on a phone, folded to one button opening it and the one playing, opened by a scene telling how to
  use it."
  [state tr menu?]
  (let [state-value @state]
    (cond
      (not (sim-views/phone? state-value)) [story-bar state tr]
      menu? [:<>
             [:div {:id "sim-controls"}
              [story-bar state tr]]
             [:button {:on-click #(swap! state close-menu)
                       :aria-expanded true
                       :style {:align-self "flex-end"
                               :margin-top "-0.6rem"
                               :min-height "24px"
                               :padding "0.2rem 0.8rem"
                               :background "none"
                               :border "none"
                               :color (color :muted)
                               :cursor "pointer"}}
              "▲ "
              (tr :controls)]]
      :else [:div {:style {:display "flex"
                           :align-items "center"
                           :gap "0.6rem"
                           :padding "0.35rem 0.5rem 0.35rem 1rem"
                           :background (color :card)
                           :border (str "1px solid " (color :line))
                           :border-radius "10px"}}
             [:button {:on-click #(swap! state assoc :menu? true)
                       :aria-expanded false
                       :style {:flex "1 1 auto"
                               :display "flex"
                               :justify-content "space-between"
                               :align-items "center"
                               :gap "0.6rem"
                               :padding "0.25rem 0"
                               :background "none"
                               :border "none"
                               :color (color :text)
                               :font-size "1rem"
                               :cursor "pointer"}}
              [:span "☰ " (tr :controls)]
              [:span {:style {:color (color :muted)
                              :white-space "nowrap"}}
               (tr :scene)
               " "
               (inc (:scene state-value))
               (str " / " (sim-player/nb-scenes state-value))]]
             [sim-bar/play-button (play-state state tr)]])))

(defn- voice-button
  "Turns the voice on or off."
  [state tr]
  (let [{:keys [voice?]
         :as state-value}
        @state
        label (tr (if voice? :voice-on :voice-off))]
    (when (sim-voice/available?)
      [:button {:on-click #(sim-reader/toggle-voice! state)
                :aria-pressed (boolean voice?)
                :aria-label label
                :title label
                :style {:flex "0 0 auto"
                        :margin-left "auto"
                        :white-space "nowrap"
                        :padding "0.35rem 0.7rem"
                        :border-radius "8px"
                        :border (str "1px solid " (color :accent))
                        :background (if voice? (color :accent) (color :card))
                        :color (if voice? (color :on-accent) (color :accent))
                        :cursor "pointer"}}
       (str (if voice? "🔊" "🔈") (when-not (sim-views/phone? state-value) (str " " label)))])))

(defn- level-picker
  [state tr]
  [sim-views/level-picker {:levels (:levels (:story @state))
                           :chosen (:level @state)
                           :tr tr
                           :on-choose #(do (swap! state assoc :levels? false)
                                           (sim-reader/set-text! state {:level %}))}])

;; ********************************************************************************
;; Story
;; ********************************************************************************

(defn- story-box
  "The scene shown: its title and text, and the button of the voice. The control bar shows its number and moves from
  scene to scene."
  [state tr]
  (let [{i :scene
         :keys [story level lang levels?]
         :as state-value}
        @state
        {:keys [title tutorial?]} (sim-player/scene state-value)
        phone? (sim-views/phone? state-value)]
    [:aside {:style {:background (color :card)
                     :border (str "1px solid " (color :line))
                     :border-left (str "6px solid " (color :accent))
                     :border-radius "10px"
                     :padding "1.2rem 1.4rem"}}
     (if phone?
       [:div {:style {:display "flex"
                      :align-items "center"
                      :gap "0.5rem"
                      :margin-bottom "0.6rem"
                      :min-height "2.4rem"}}
        (when (and tutorial? (not levels?)) [sim-views/tutorial-tag tr])
        [:div {:style {:display "flex"
                       :align-items "center"
                       :gap "0.4rem"
                       :margin-left "auto"}}
         (if levels?
           [:div {:id "sim-levels"
                  :style {:display "flex"
                          :align-items "center"}}
            [level-picker state tr]
            [:button {:on-click #(swap! state assoc :levels? false)
                      :aria-label (tr :close)
                      :title (tr :close)
                      :style {:align-self "stretch"
                              :min-width "24px"
                              :padding "0 0.3rem"
                              :background "none"
                              :border "none"
                              :color (color :muted)
                              :cursor "pointer"}}
             "▴"]]
           [sim-views/level-toggle {:chosen level
                                    :tr tr
                                    :on-open #(swap! state assoc :levels? true)}])
         [voice-button state tr]]]
       [:div {:style {:display "flex"
                      :flex-wrap "wrap"
                      :justify-content "space-between"
                      :align-items "center"
                      :gap "0.8rem"
                      :margin-bottom "0.8rem"}}
        [level-picker state tr]
        [voice-button state tr]])
     [:h2 {:style {:font-size "1.7rem"
                   :margin "0 0 0.8rem"
                   :color (color :text)}}
      (when (and tutorial? (not phone?)) [:<> [sim-views/tutorial-tag tr] [:br]])
      (title lang)]
     [:p {:style {:font-size "1.2rem"
                  :line-height 1.65
                  ;; 80 characters a line at most
                  :max-width "33em"
                  :color (color :text)
                  :margin 0}}
      [sim-views/rich-text (sim-story/text story i level lang)]]]))

(defn- whole-story
  "The whole story, on the full height of a wide screen: every scene with its title and text, the scene shown
  highlighted and kept in sight, the others muted; a click on a scene goes to it. The bar of the levels and of the voice
  stays: hiding it when the story or the page went down made the text shake."
  [state _tr _scene]
  (let [scroller (atom nil)
        scene-id #(str "sim-scene-" %)
        bring-into-sight!
        (fn [smooth?]
          (when-let [box @scroller]
            (when-let [el (.querySelector box (str "#" (scene-id (:scene @state))))]
              (.scrollTo box
                         #js {:top (+ (.-scrollTop box)
                                      (- (.-top (.getBoundingClientRect el))
                                         (.-top (.getBoundingClientRect box)))
                                      -24)
                              :behavior (if smooth? (sim-browser/scroll-behavior) "auto")}))))]
    (r/create-class
     {:display-name "whole-story"
      :component-did-mount #(js/setTimeout (fn [] (bring-into-sight! false)) 300)
      :component-did-update (fn [_ [_ _ _ old-scene]]
                              (when (not= old-scene (:scene @state)) (bring-into-sight! true)))
      :reagent-render
      (fn [state tr _]
        (let [{i :scene
               :keys [story level lang]
               :as state-value}
              @state]
          [:aside {:style {:background (color :card)
                           :border (str "1px solid " (color :line))
                           :border-left (str "6px solid " (color :accent))
                           :border-radius "10px"
                           :height "calc(100vh - 2rem)"
                           :display "flex"
                           :flex-direction "column"
                           :overflow "hidden"}}
           [:div {:style {:display "flex"
                          :justify-content "space-between"
                          :align-items "center"
                          :gap "0.8rem"
                          :flex "0 0 auto"
                          :padding "0.6rem 1rem"
                          :border-bottom (str "1px solid " (color :line))}}
            [level-picker state tr]
            [voice-button state tr]]
           [:div {:ref #(reset! scroller %)
                  ;; Reached by the keyboard to scroll it (WCAG 2.1.1)
                  :tab-index 0
                  :role "region"
                  :aria-label (tr :story)
                  :style {:overflow-y "auto"
                          :flex "1 1 auto"
                          :min-height 0
                          :padding "0.6rem 1rem 40vh"}}
            (for [j (range (sim-player/nb-scenes state-value))
                  :when (= j (sim-player/shown-scene state-value j 1))
                  :let [{:keys [title tutorial?]} (sim-player/scene state-value j)
                        current? (= i j)]]
              ^{:key j}
              [:section {:id (scene-id j)
                         :on-click #(when-not current? (sim-reader/go-to-scene! state j))
                         :style {:padding "0.7rem 0.9rem"
                                 :margin-bottom "0.4rem"
                                 :border-radius "8px"
                                 :border-left (str "4px solid "
                                                   (if current? (color :accent) "transparent"))
                                 :background (if current? (color :accent-soft) "transparent")
                                 ;; The other scenes are told in a muted color, never made transparent (WCAG AA)
                                 :color (color (if current? :text :muted))
                                 :cursor (if current? "default" "pointer")
                                 :transition "color 0.6s, background 0.6s"}}
               [:h2 {:style {:font-size (if current? "1.4rem" "1.05rem")
                             :margin "0 0 0.4rem"
                             :color (color (if current? :text :muted))
                             :transition
                             (if (sim-browser/reduced-motion?) "none" "font-size 0.4s")}}
                (when tutorial? [:<> [sim-views/tutorial-tag tr] [:br]])
                (if current?
                  (title lang)
                  ;; The click goes to the section, which holds it: a button for the keyboard
                  [:button {:type "button"
                            :style {:min-height "24px"
                                    :padding 0
                                    :border "none"
                                    :background "none"
                                    :color "inherit"
                                    :font "inherit"
                                    :text-align "left"
                                    :cursor "pointer"}}
                   (title lang)])]
               [:p {:style {:font-size (if current? "1.15rem" "0.95rem")
                            :line-height 1.6
                            :color (color :text)
                            :margin 0}}
                [sim-views/rich-text (sim-story/text story j level lang)]]])]]))})))

;; ********************************************************************************
;; Kept between visits
;; ********************************************************************************

(defn- saved
  "What `state-value` keeps between visits: the scene and the draws reached, the voice, the pace, the settings shown,
  the level of reading once it is chosen, not under `:level`, where the default one was kept before it was asked (#79).
  The language is the page's."
  [{:keys [scene voice? pace settings? level ask-level? tutorial?]
    :as state-value}]
  (cond-> {:scene scene
           :n (sim-player/n-shown state-value)
           :voice? voice?
           :pace pace
           :settings? settings?
           :tutorial? tutorial?}
    (not ask-level?) (assoc :chosen-level level)))

(defn- restore!
  "Brings back the state kept by the browser, if any; the scene, the level and the voice given in the address win over
  it. Without any level, it is to be asked."
  [state storage-key]
  (let [kept (sim-browser/kept storage-key)
        kept (when (map? kept) kept)
        {:keys [story]
         :as state-value}
        @state
        level (some (set (:levels story))
                    [(keyword (sim-browser/address-param :level)) (:chosen-level kept)])
        asked (some-> (sim-browser/address-param :scene)
                      js/parseInt)]
    (swap! state merge
      (select-keys kept [:voice? :settings? :tutorial?])
      (when (some #{(:pace kept)} paces) {:pace (:pace kept)})
      (if level {:level level} {:ask-level? true})
      (when (= "off" (sim-browser/address-param :voice)) {:voice? false}))
    (cond
      (and asked (<= 1 asked (sim-player/nb-scenes state-value)))
      (sim-reader/show! state (sim-player/start-of @state (dec asked)))
      (and (int? (:scene kept)) (int? (:n kept)))
      (sim-reader/show! state (sim-player/place @state (:scene kept) (:n kept))))))

;; ********************************************************************************
;; Screen
;; ********************************************************************************

(defn- scroll-to-focus!
  "Brings into sight the view the scene reveals, else the first one it puts the focus on, when it is out of sight,
  unless the user scrolled lately: `scrolled-at` is an atom, when the user did for the last time. `view-of` gives the
  view showing each part of the screen."
  [view-of scrolled-at state-value]
  (let [{:keys [reveal focus]} (sim-player/scene state-value)]
    (when (< 4000 (- (js/Date.now) @scrolled-at))
      (when-let [k (or (some view-of reveal) (first (sort focus)))]
        (some-> (js/document.getElementById (sim-views/view-id k))
                (.scrollIntoView #js {:behavior (sim-browser/scroll-behavior)
                                      :block "nearest"}))))))

(defn- minutes
  "How long the story lasts at the `level` of reading and at the pace chosen, in minutes."
  [{:keys [story lang]
    :as state-value}
   level]
  (max 1
       (js/Math.round (/ (sim-story/duration story level lang) 60 (sim-player/pace state-value)))))

(defn- question
  "The question the story waits for, if any."
  [state tr]
  (let [{:keys [story]
         :as state-value}
        @state]
    (case (sim-player/question state-value)
      :level [sim-dialog/level-question {:levels (:levels story)
                                         :default-level (:default-level story)
                                         :minutes #(minutes state-value %)
                                         :tr tr
                                         :on-answer #(sim-reader/answer-level! state %)}]
      :voice [sim-dialog/voice-question {:tr tr
                                         :on-answer #(sim-reader/answer-voice! state %)}]
      nil)))

(defn- lang-buttons
  "The page chooses the language: these buttons only help to check both in the dev build."
  [state]
  (let [lang (:lang @state)]
    [:div {:style {:display "flex"
                   :justify-content "flex-end"}}
     (for [l [:fr :en]
           :let [on? (= l lang)]]
       ^{:key l}
       [:button {:disabled on?
                 :on-click #(sim-reader/set-text! state {:lang l})
                 :style {:padding "0.3rem 0.7rem"
                         :margin-left "0.3rem"
                         :border-radius "6px"
                         :border (str "1px solid " (color :accent))
                         :background (if on? (color :accent) (color :card))
                         :color (if on? (color :on-accent) (color :accent))
                         :cursor (if on? "default" "pointer")}}
        (str/upper-case (name l))])]))

(defn- view-panel
  "The panel of the view `k`; on a narrow screen, a view out of the focus of the scene is folded."
  [state
   {:keys [kind print? tr]}
   k
   {:keys [label title title-hidden? revealed? content style]
    :or {revealed? true}}]
  (let [{i :scene
         :as state-value}
        @state
        focus (if print? #{} (set (:focus (sim-player/scene state-value))))
        narrow? (and (= :narrow kind) (not print?))
        panel [sim-views/panel {:focus focus
                                :k k
                                :title (some-> title
                                               tr)
                                :title-hidden? title-hidden?
                                :still? (or print? (:jumping? state-value))
                                :seen (cond
                                        (not revealed?) (if narrow? :gone :ghost)
                                        (and narrow?
                                             (seq focus)
                                             (not (focus k))
                                             (not (contains? (get-in state-value [:unfolded i]) k)))
                                        {:folded (tr label)
                                         :on-unfold
                                         #(swap! state update-in [:unfolded i] (fnil conj #{}) k)}
                                        :else :shown)}
               content]]
    (if style
      [:div {:style style}
       panel]
      panel)))

(defn- announced
  "What a screen reader tells of the play: the scene shown, then what `status` says of it, once its draws are over, never
  at each one of them."
  [state
   {:keys [tr]
    :as context}
   status]
  (let [{:keys [story lang playing? phase advancing?]
         i :scene
         :as state-value}
        @state]
    [:<>
     [:div {:role "status"
            :style visually-hidden}
      (str (tr :scene)
           " " (inc i)
           " / " (sim-player/nb-scenes state-value)
           " : " ((:title (sim-story/scene story i)) lang))]
     (when status
       [:div {:role "status"
              :style visually-hidden}
        (when-not (or advancing? (and playing? (not= :pause phase))) (status context))])]))

(defn- close-on-click-outside!
  "Closes the controls and the levels of reading opened on a phone, when the visitor touches something else."
  [state menu? e]
  (let [target (.-target e)
        in? #(some? (.closest target %))]
    (when (and menu? (or (not (in? "#sim-controls")) (in? "#sim-controls button")))
      (swap! state close-menu))
    (when (and (:levels? @state) (not (in? "#sim-levels"))) (swap! state assoc :levels? false))))

(defn- screen
  "The [[story-screen]] of a valid story."
  [{:keys [story pilot lang voice-dir storage-key view-of]
    views-dic :dic}]
  (let [scrolled-at (atom 0)
        acted? (atom false)
        state (r/atom {:story story
                       :pilot pilot
                       :voice-dir voice-dir
                       :audio (atom nil)
                       :on-scene (partial scroll-to-focus! view-of scrolled-at)
                       :scene 0
                       :level (:default-level story)
                       :tutorial? true
                       :phase :start
                       :lang lang
                       :pace 1
                       :voice? true
                       :width js/window.innerWidth
                       :height js/window.innerHeight
                       :forced-colors? (sim-browser/forced-colors?)
                       :playing? false})
        texts (merge dic views-dic)
        on-resize #(swap! state merge (sim-browser/screen-size))
        forced-colors-query (js/window.matchMedia (:forced-colors? sim-browser/media))
        on-forced-colors #(swap! state assoc :forced-colors? (sim-browser/forced-colors?))
        ;; The page is laid out for print before the browser prints it: rendered at once, in React's flushSync.
        printing (fn [print?]
                   (fn [] (react-dom/flushSync #(do (swap! state assoc :print? print?) (r/flush)))))
        on-scroll #(reset! scrolled-at (js/Date.now))
        on-choice #(reset! acted? true)
        listeners {"resize" on-resize
                   "beforeprint" (printing true)
                   "afterprint" (printing false)
                   "wheel" on-scroll
                   "touchmove" on-scroll}]
    (r/create-class
     {:display-name "story-screen"
      :component-did-mount (fn []
                             (doseq [[e f] listeners] (js/window.addEventListener e f))
                             (.addEventListener forced-colors-query "change" on-forced-colors)
                             (on-resize)
                             (restore! state storage-key)
                             (add-watch state
                                        ::save
                                        (fn [_ _ old new]
                                          (let [value (saved new)]
                                            (when (and @acted? (not= (saved old) value))
                                              (sim-browser/keep! storage-key value)))))
                             (sim-reader/play! state))
      :component-will-unmount (fn []
                                (doseq [[e f] listeners] (js/window.removeEventListener e f))
                                (.removeEventListener forced-colors-query "change" on-forced-colors)
                                (remove-watch state ::save)
                                (sim-reader/dispose! state))
      :reagent-render
      (fn [{:keys [views columns credits status]}]
        (let [{i :scene
               :keys [lang width print? menu? menu-closed forced-colors?]
               :as state-value}
              @state
              tr #(get-in texts [% lang])
              menu? (or menu? (and (focus? state-value :controls) (not= i menu-closed)))
              context {:state state
                       :tr tr
                       :print? print?
                       :kind (sim-views/layout-of width print?)
                       :shown (sim-story/revealed story i)}
              views (views context)]
          [:div {:on-click-capture (fn [e]
                                     (when (.closest (.-target e) "button, input, label, dialog")
                                       (on-choice))
                                     (close-on-click-outside! state menu? e))
                 ;; The slider by the keyboard, and a question left by Escape
                 :on-change-capture on-choice
                 :on-cancel-capture on-choice
                 :lang (name lang)
                 :style (merge {:font-family "ui-sans-serif, system-ui, sans-serif"
                                :color (color :text)
                                :display "flex"
                                :flex-direction "column"
                                :position "relative"
                                :gap "1rem"}
                               (when forced-colors? forced-colors))}
           ;; No title: the host page gives the titles.
           (when ^boolean goog.DEBUG [lang-buttons state])
           (when-not print?
             [:<> [announced state context status] [question state tr] [controls state tr menu?]])
           [sim-views/layout
            (:kind context)
            columns
            (fn [k] ^{:key k} [view-panel state context k (views k)])
            [story-box state tr]
            [whole-story state tr i]]
           (when credits
             [:footer {:style {:font-size "0.75rem"
                               :color (color :muted)
                               :border-top (str "1px solid " (color :line))
                               :padding-top "0.6rem"}}
              (tr credits)])]))})))

(defn story-screen
  "The screen telling a story, described by:

  * `:story`, and `:pilot`, the pilot of its simulation at its start;
  * `:lang`, `:fr` or `:en`;
  * `:voice-dir`, where the recorded voice is served;
  * `:storage-key`, where the browser keeps its state;
  * `:dic`, the texts of its views;
  * `:view-of`, the view showing each part of the screen the scenes reveal;
  * `:columns`, the places of its views, see `auto-sim.ui.story-views/layout`;
  * `:views`, a function returning its views by key, each one a map of its `:content`, its `:label`, shown when it is
    folded, its `:title`, both keys of the texts, `:title-hidden?` when it is for the screen readers only, `:revealed?`,
    and `:style`, of the box around it. It is called with
    a map of the `:state` (an atom, where the views may keep their own data), `:tr`, `:kind` of the layout, and `:shown`,
    the parts of the screen revealed;
  * `:status`, optional, a function of the same map returning the sentence a screen reader tells once the draws of a
    scene are over, what they gave;
  * `:credits`, optional, the key of the text under the screen.

  It starts as soon as it is mounted. A story with anomalies (`auto-sim.story/anomalies`) is not shown: a warning names
  them, once."
  [{:keys [story]}]
  (let [valid? (sim-anomalies/none? (sim-story/anomalies story) `story-screen)]
    (fn [params] (when valid? [screen params]))))

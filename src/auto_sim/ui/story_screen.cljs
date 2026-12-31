(ns auto-sim.ui.story-screen
  "The screen of a story (#75, #76, #77): one React component telling a story (`auto-sim.story`) over a simulation
  (`auto-sim.engine.pilot`), around the views of the application.

  The story is told in scenes. Played, a scene is read, with the time to read it or the voice reading it, while its
  draws are played; the screen appears part by part. Each scene puts the focus on some views, the others fade.

  The visitor goes at their own pace: once a scene is told, the story waits, and the button of the next one lights up;
  the right and left arrows of the keyboard do the same. The scenes may follow one another by themselves instead. The
  text and these buttons are together, on top of the views. The fine controls, the slider and the moves draw by draw,
  are in a bar at the bottom of the screen, there only while a scene tells about it, or when the visitor asks for it: from
  that scene on, it folds to a tab, at the same place. Moving there keeps the story playing if it plays, paused if it is
  paused (#79).

  At the first visit, the level of reading is asked before the story starts, then the story plays, aloud. The browser may
  refuse to play a sound before the visitor has touched the page: the story waits for the visitor to allow it.

  Every view keeps its place from the start: nothing moves when a view appears. Three layouts follow the width of the
  screen; on a narrow one, the buttons stay at the bottom of the screen. On a phone, the levels are folded.

  The browser keeps where the visitor stopped, the voice, the settings and the level (`localStorage`), once the visitor
  has used a control: a page only opened writes nothing. The address may
  give the scene to start at, the level and no voice (`?scene=6&level=expert&voice=off`), which win over it.

  Styles are inline (CSP compatible), colors are CSS variables (`auto-sim.ui.palette`)."
  (:require
   ["react-dom"                      :as react-dom]
   [auto-core.web.local-storage      :as local-storage]
   [auto-sim.engine.anomalies        :as sim-anomalies]
   [auto-sim.story                   :as sim-story]
   [auto-sim.story-player            :as sim-player]
   [auto-sim.ui.control-bar          :as sim-bar]
   [auto-sim.ui.palette              :refer [color forced-colors visually-hidden]]
   [auto-sim.ui.story-guide          :as sim-guide]
   [auto-sim.ui.story-screen.browser :as sim-browser]
   [auto-sim.ui.story-screen.reader  :as sim-reader]
   [auto-sim.ui.story-screen.voice   :as sim-voice]
   [auto-sim.ui.story-start          :as sim-start]
   [auto-sim.ui.story-views          :as sim-views]
   [clojure.string                   :as str]
   [reagent.core                     :as r]))

(def dic
  "The texts of the screen, in French, English and Polish."
  (merge sim-bar/dic
         sim-views/dic
         sim-guide/dic
         sim-start/dic
         {:close {:fr "Fermer"
                  :en "Close"
                  :pl "Zamknij"}
          :draws {:fr "Tirages"
                  :en "Draws"
                  :pl "Losowania"}
          :pace {:fr "Rythme"
                 :en "Pace"
                 :pl "Tempo"}
          :tutorials {:fr "Mode d'emploi"
                      :en "How-to"
                      :pl "Instrukcja"}
          :scene {:fr "Scène"
                  :en "Scene"
                  :pl "Scena"}
          :settings {:fr "Commandes détaillées"
                     :en "Detailed controls"
                     :pl "Sterowanie szczegółowe"}
          :settings-short {:fr "Commandes"
                           :en "Controls"
                           :pl "Sterowanie"}}))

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

(defn- actions
  [state]
  {:rewind #(sim-reader/go-to-scene! state 0)
   :back #(sim-reader/go! state sim-player/backward)
   :play #(sim-reader/go-on! state)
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

(defn- bar-shown?
  "Whether the bar of the fine controls is there: the visitor asked for it, or the scene tells about it and the visitor
  did not close it."
  [{:keys [settings? bar-closed scene]
    :as state-value}]
  (boolean (or settings? (and (focus? state-value :controls) (not= scene bar-closed)))))

(defn- toggle-bar
  [{:keys [scene]
    :as state-value}]
  (if (bar-shown? state-value)
    (assoc state-value :settings? false :bar-closed scene :bar-known? true)
    (assoc state-value :settings? true :bar-known? true)))

(defn- story-bar
  "The fine controls: the buttons moving draw by draw, the slider of the story, the pace and the tutorials."
  [state tr]
  (let [{:keys [lang tutorial?]
         i :scene
         :as state-value}
        @state
        nb-scenes (sim-player/nb-scenes state-value)]
    [sim-bar/bar {:highlighted? (focus? state-value :controls)
                  :style {:gap "0.5rem 1rem"}}
     [sim-bar/buttons (play-state state tr)]
     [sim-bar/cursor {:min 0
                      :max (dec (* sim-player/scene-steps nb-scenes))
                      :value (sim-player/position state-value)
                      :style {:flex "1 1 240px"}}
      (fn [v] (sim-reader/go! state #(sim-player/at-position % v)))
      [:span (tr :scene) " " (inc i) (str " / " nb-scenes)]
      [:span {:style {:color (color :muted)}}
       (tr :draws)
       " : "
       [slot "4.2em" {} (sim-player/n-shown state-value)]
       (when-not (sim-views/phone? state-value) (str " / " (:n (sim-player/end state-value))))]]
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
                :on-change #(sim-reader/set-pace! state (js/parseFloat (.. % -target -value)))}
       (for [p paces]
         ^{:key p}
         [:option {:value p}
          (str "×"
               (cond-> (str p)
                 (not= :en lang) (str/replace "." ",")))])]]
     [:label {:style {:display "inline-flex"
                      :align-items "center"
                      :min-height "24px"
                      :color (color :text)
                      :white-space "nowrap"}}
      [:input {:type "checkbox"
               :checked (boolean tutorial?)
               :on-change #(swap! state update :tutorial? not)
               :style {:width "24px"
                       :height "24px"
                       :margin "0 0.4rem 0 0"
                       :accent-color (color :accent)}}]
      (tr :tutorials)]]))

(defn- bar-told?
  "Whether the visitor knows the bar of the fine controls: the story told about it, or never does, or the visitor used it.
  Its tab is then there, and stays, even back to the first scenes: a bar closed can always be opened again."
  [{:keys [story scene bar-known?]
    :as state-value}]
  (let [told-at (first (filter #(contains? (:focus (sim-story/scene story %)) :controls)
                               (range (sim-player/nb-scenes state-value))))]
    (or bar-known? (nil? told-at) (>= scene told-at))))

(defn- bar-tab
  "The tab of the bar of the fine controls, on its top edge: it folds the bar, and opens it at the same place. Its text is
  shorter on a phone, so as to cover less of the views."
  [state tr]
  (let [state-value @state
        shown? (bar-shown? state-value)]
    [:button {:title (tr :settings)
              :aria-label (tr :settings)
              :aria-expanded shown?
              :on-click #(swap! state toggle-bar)
              :style {:align-self "flex-end"
                      :margin-right "1rem"
                      :padding "0.35rem 0.9rem"
                      :min-height "28px"
                      :border (str "1px solid " (color :control-line))
                      :border-bottom "none"
                      :border-radius "10px 10px 0 0"
                      :background (color :card)
                      :color (color :text)
                      :font-family "inherit"
                      :font-size "0.9rem"
                      :box-shadow "0 -4px 10px rgba(44, 62, 80, 0.10)"
                      :pointer-events "auto"
                      :cursor "pointer"}}
     (str "⚙ "
          (tr (if (sim-views/phone? state-value) :settings-short :settings))
          (if shown? " ▾" " ▴"))]))

(defn- moves
  "What the buttons going from a scene to the other need."
  [state tr]
  (let [{:keys [story lang playing? voice?]
         :as state-value}
        @state
        next-scene (sim-player/next-scene state-value)
        ;; Found at the click: several quick clicks come before the screen is rendered again
        tell! (fn [scene-of]
                (some->> (scene-of @state)
                         (sim-reader/tell-scene! state)))]
    {:tr tr
     :next-title (when next-scene (get-in (sim-story/scene story next-scene) [:title lang]))
     :first? (nil? (sim-player/previous-scene state-value))
     :status (cond
               playing? :playing
               (sim-player/told? state-value) :done
               :else :paused)
     :listening? voice?
     :on-mode (when (sim-voice/available?) #(sim-reader/toggle-mode! state))
     :on-next #(tell! sim-player/next-scene)
     :on-previous #(tell! sim-player/previous-scene)
     :on-restart #(sim-reader/tell-scene! state 0)
     :on-pause #(sim-reader/stop! state)
     :on-resume #(sim-reader/play! state)
     :on-again #(sim-reader/tell-scene! state (:scene @state))}))

(defn- bottom
  "What stays at the bottom of the screen: the bar of the fine controls and its tab, and on a narrow screen the buttons of
  the story. It comes after the views: it covers their bottom, it never moves them."
  [state tr narrow?]
  (let [state-value @state
        shown? (bar-shown? state-value)]
    [:div {:style {:position "sticky"
                   :bottom 0
                   :z-index 3
                   :display "flex"
                   :flex-direction "column"
                   ;; Beside the tab, the views are still touched
                   :pointer-events "none"}}
     (when (or shown? (bar-told? state-value)) [bar-tab state tr])
     (when shown?
       [:div {:style {:pointer-events "auto"}}
        [story-bar state tr]])
     (when narrow?
       [:div {:style {:padding "0.7rem"
                      :background (color :card)
                      :border (str "1px solid " (color :line))
                      :box-shadow "0 -4px 16px rgba(44, 62, 80, 0.16)"
                      :pointer-events "auto"}}
        [sim-guide/compact (moves state tr)]])]))

(defn- on-key!
  "The right arrow tells the next scene, the left one the previous one, unless the visitor is using a field
  or a shortcut of the browser; on the page before the story, the right one starts it. `on-choice` is called before, without argument: the visitor used a control."
  [state on-choice e]
  (let [{:keys [start? scene]
         :as state-value}
        @state
        scene (case (.-key e)
                "ArrowRight" (if start? scene (sim-player/next-scene state-value))
                "ArrowLeft" (when-not start? (sim-player/previous-scene state-value))
                nil)]
    (when (and scene
               (not (or (.-altKey e) (.-ctrlKey e) (.-metaKey e) (.-shiftKey e)))
               (not (and (instance? js/Element (.-target e))
                         (.closest (.-target e) "input, select, textarea"))))
      (.preventDefault e)
      (on-choice)
      (if start?
        (sim-reader/start! state (:voice? state-value))
        (sim-reader/tell-scene! state scene)))))

;; ********************************************************************************
;; Story
;; ********************************************************************************

(defn- text-height
  "The height kept for the text of every scene, in `em`, on lines of about `line` characters: the longest one of the story,
  so that the buttons and the views do not move from a scene to the other."
  [line
   {:keys [story level lang]
    :as state-value}]
  (let [longest (transduce (map #(count (sim-story/text story % level lang)))
                           max
                           0
                           (sim-player/seen-scenes state-value))]
    (* 1.55 (js/Math.ceil (/ longest line)))))

(defn- story-box
  "The scene shown: how far the story is, with the buttons moving in it, its title and text, and beside them the button to
  go on, unless the screen is narrow, where the buttons are at its bottom."
  [state tr {:keys [kind print?]}]
  (let [{i :scene
         :keys [story level lang]
         :as state-value}
        @state
        {:keys [title tutorial?]} (sim-player/scene state-value)
        narrow? (= :narrow kind)
        wide? (= :wide kind)
        ;; Beside the text on a wide screen, to leave its height to the views; else above it. The tag beside the title when
        ;; there is room, not above it: the views under the text do not move
        heading [:div {:style (merge {:display "flex"
                                      :flex-wrap "wrap"
                                      :align-items "center"
                                      :gap "0 0.8rem"}
                                     (if wide? {:flex "1 1 12rem"} {:margin-bottom "0.4rem"}))}
                 [:h2 {:style {:font-size (if narrow? "1.5rem" "1.7rem")
                               :line-height 1.2
                               :margin 0
                               :color (color :text)}}
                  (title lang)]
                 (when tutorial? [sim-views/tutorial-tag tr])]
        seen (sim-player/seen-scenes state-value)
        steps [sim-guide/steps
               {:tr tr
                :titles (mapv #(get-in (sim-story/scene story %) [:title lang]) seen)
                :current (count (filter #(< % i) seen))
                :on-home #(sim-reader/open-start! state)
                :on-go (when-not narrow? #(sim-reader/tell-scene! state (seen %)))}]]
    [:section {:aria-label (tr :steps)
               :style {:background (color :card)
                       :border (str "1px solid " (color :line))
                       :border-top (str "5px solid " (color :accent))
                       :border-radius "10px"
                       :box-shadow (if narrow? "none" "0 4px 16px rgba(44, 62, 80, 0.12)")
                       :padding (if narrow? "0.9rem 1.1rem" "0.7rem 1.4rem 1rem")}}
     (when-not print?
       [:div {:style {:display "flex"
                      :flex-wrap "wrap"
                      :align-items "center"
                      :gap "0.6rem 1rem"
                      :margin-bottom "0.8rem"}}
        (if narrow?
          [:div {:style {:display "flex"
                         :flex "1 0 100%"
                         :gap "0.6rem"}}
           steps
           [sim-guide/mode-button (moves state tr)]]
          steps)
        (when-not narrow? [sim-guide/controls (moves state tr)])])
     [:div {:style {:display "flex"
                    :align-items "flex-start"
                    :gap "2rem"}}
      (when wide? heading)
      ;; 80 characters a line at most
      [:div {:style {:flex (if wide? "0 1 33em" "1 1 0")
                     :font-size (if narrow? "1.1rem" "1.2rem")
                     :min-width 0}}
       (when-not wide? heading)
       ;; Told to the assistive technologies when it changes, unless the voice already reads it
       [:p {:aria-live (if (:voice? state-value) "off" "polite")
            :style (cond-> {:line-height 1.55
                            :max-width "33em"
                            :color (color :text)
                            :margin 0}
                     (not narrow?) (assoc :min-height
                                          (str (text-height (if wide? 66 55) state-value) "em")))}
        [sim-views/rich-text (sim-story/text story i level lang)]]]
      (when-not narrow?
        [:div {:style {:flex (if wide? "1 0 17rem" "0 0 17rem")}}
         [:div {:style {:max-width "26rem"
                        :margin "0 auto"}}
          [sim-guide/main-button (moves state tr)]]])]]))

;; ********************************************************************************
;; Kept between visits
;; ********************************************************************************

(defn- saved
  "What `state-value` keeps between visits: whether the page before the story is open, the scene and the draws reached, the voice, the pace, the settings shown,
  the level of reading once it is chosen, not under `:level`, where the default one was kept before it was asked (#79).
  The language is the page's."
  [{:keys [scene voice? pace settings? level chosen? tutorial? bar-known? start?]
    :as state-value}]
  (cond-> {:scene scene
           :n (sim-player/n-shown state-value)
           :voice? voice?
           :pace pace
           :settings? settings?
           :bar-known? bar-known?
           :start? (boolean start?)
           :tutorial? tutorial?}
    chosen? (assoc :chosen-level level)))

(defn- restore!
  "Brings back the state kept by the browser, if any; the scene, the level and the voice given in the address win over
  it. Without any level, the page before the story asks for it."
  [state storage-key]
  (let [kept (local-storage/kept-edn storage-key)
        kept (when (map? kept) kept)
        {:keys [story]
         :as state-value}
        @state
        level-asked (sim-browser/address-param :level)
        level (some (set (:levels story)) [(keyword level-asked) (:chosen-level kept)])
        asked (some-> (sim-browser/address-param :scene)
                      js/parseInt)]
    (swap! state merge
      (select-keys kept [:settings? :tutorial? :bar-known?])
      (when (some #{(:pace kept)} paces) {:pace (:pace kept)})
      (if level
        {:level level
         :chosen? true}
        {:start? true})
      ;; Left on the page before the story, the visitor finds it again
      (when (and (:start? kept) (not level-asked) (not asked)) {:start? true})
      (sim-reader/mode (and (sim-voice/available?)
                            (not= "off" (sim-browser/address-param :voice))
                            (:voice? kept true))))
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
  view showing each part of the screen. On a narrow screen, where
  the text scrolls with the views, a visitor going `:step-by-step?` starts by reading: the text comes first."
  [view-of
   scrolled-at
   {:keys [width step-by-step?]
    :as state-value}]
  (let [{:keys [reveal focus]} (sim-player/scene state-value)
        smooth! (fn [id block]
                  (some-> (js/document.getElementById id)
                          (.scrollIntoView #js {:behavior (sim-browser/scroll-behavior)
                                                :block block})))]
    (if (and step-by-step? (= :narrow (sim-views/layout-of width false)))
      (when (some-> (js/document.getElementById "sim-story")
                    .getBoundingClientRect
                    .-top
                    neg?)
        (smooth! "sim-story" "start"))
      (when (< 4000 (- (js/Date.now) @scrolled-at))
        (when-let [k (or (some view-of reveal) (first (sort focus)))]
          (smooth! (sim-views/view-id k) "nearest"))))))

(defn- minutes
  "How long the story lasts at the `level` of reading and at the pace chosen, in minutes."
  [{:keys [story lang]
    :as state-value}
   level]
  (max 1
       (js/Math.round (/ (sim-story/duration story level lang) 60 (sim-player/pace state-value)))))

(defn- start-page
  "The page before the story."
  [state tr]
  (let [{:keys [story lang level voice? voice-refused? scene chosen?]
         :as state-value}
        @state
        {:keys [title text]} (:intro story)]
    [sim-start/start {:tr tr
                      :title (get title lang)
                      :text (get text lang)
                      :levels (:levels story)
                      :level level
                      :on-level #(swap! state assoc :level %)
                      :minutes (minutes state-value level)
                      :on-listen (when (sim-voice/available?) #(sim-reader/start! state true))
                      :on-read #(sim-reader/start! state false)
                      :voice-refused? voice-refused?
                      :resume-title (when (pos? scene)
                                      (get-in (sim-story/scene story scene) [:title lang]))
                      :on-restart #(sim-reader/show! state (sim-player/start-of @state 0))
                      :focus (when (and chosen? (not voice-refused?)) (if voice? :listen :read))}]))

(defn- lang-buttons
  "The page chooses the language: these buttons only help to check both in the dev build."
  [state]
  (let [lang (:lang @state)]
    [:div {:style {:display "flex"
                   :justify-content "flex-end"}}
     (for [l (:langs (:story @state))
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
   {:keys [label title title-hidden? keeps-colors? revealed? content style]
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
                                :keeps-colors? keeps-colors?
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
                   "touchmove" on-scroll
                   "keydown" (partial on-key! state on-choice)}]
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
                                              (local-storage/keep-edn! storage-key value)))))
                             (add-watch state
                                        ::bar-known
                                        (fn [_ _ _ new]
                                          (when (and (not (:bar-known? new)) (bar-told? new))
                                            (swap! state assoc :bar-known? true))))
                             (when-not (:start? @state) (sim-reader/play! state)))
      :component-will-unmount (fn []
                                (doseq [[e f] listeners] (js/window.removeEventListener e f))
                                (.removeEventListener forced-colors-query "change" on-forced-colors)
                                (remove-watch state ::save)
                                (remove-watch state ::bar-known)
                                (sim-reader/dispose! state))
      :reagent-render
      (fn [{:keys [views columns credits status]}]
        (let [{i :scene
               :keys [lang width height print? forced-colors? start?]}
              @state
              tr #(get-in texts [% lang])
              context {:state state
                       :tr tr
                       :print? print?
                       :kind (sim-views/layout-of width print?)
                       :shown (sim-story/revealed story i)}
              narrow? (= :narrow (:kind context))
              views (views context)]
          [:div {:on-click-capture
                 (fn [e] (when (.closest (.-target e) "button, input, label") (on-choice)))
                 ;; The slider by the keyboard
                 :on-change-capture on-choice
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
           (if (and start? (not print?))
             [start-page state tr]
             [:<>
              (when-not print? [announced state context status])
              [sim-views/layout
               (:kind context)
               columns
               (fn [k] ^{:key k} [view-panel state context k (views k)])
               [story-box state tr context]
               ;; Low, the screen would show nothing but the story
               (and (not narrow?) (>= height 700))]
              (when-not print? [bottom state tr narrow?])])
           (when credits
             [:footer {:style {:font-size "0.75rem"
                               :color (color :muted)
                               :border-top (str "1px solid " (color :line))
                               :padding-top "0.6rem"}}
              (tr credits)])]))})))

(defn story-screen
  "The screen telling a story, described by:

  * `:story`, and `:pilot`, the pilot of its simulation at its start;
  * `:lang`, one of the `:langs` of the story, among `:fr`, `:en` and `:pl`;
  * `:voice-dir`, where the recorded voice is served;
  * `:storage-key`, where the browser keeps its state;
  * `:dic`, the texts of its views;
  * `:view-of`, the view showing each part of the screen the scenes reveal;
  * `:columns`, the places of its views, see `auto-sim.ui.story-views/layout`;
  * `:views`, a function returning its views by key, each one a map of its `:content`, its `:label`, shown when it is
    folded, its `:title`, both keys of the texts, `:title-hidden?` when it is for the screen readers only,
    `:keeps-colors?` when it keeps them out of the focus, `:revealed?`, and `:style`, of the box around it. It is called with
    a map of the `:state` (an atom, where the views may keep their own data), `:tr`, `:kind` of the layout, and `:shown`,
    the parts of the screen revealed;
  * `:status`, optional, a function of the same map returning the sentence a screen reader tells once the draws of a
    scene are over, what they gave;
  * `:credits`, optional, the key of the text under the screen.

  It starts by a page of its own, `auto-sim.ui.story-start`: the `:intro` of the story, the level of reading, and
  one button per mode to start it: the voice reads the scenes one after the other, or the visitor goes at their own pace. A
  loudspeaker goes from a mode to the other at any time. A visitor whose level is known, by the address or a previous visit, goes straight to the story,
  unless the browser refuses the voice. A story with anomalies (`auto-sim.story/anomalies`) is not shown: a warning names
  them, once."
  [{:keys [story]}]
  (let [valid? (sim-anomalies/none? (sim-story/anomalies story) `story-screen)]
    (fn [params] (when valid? [screen params]))))

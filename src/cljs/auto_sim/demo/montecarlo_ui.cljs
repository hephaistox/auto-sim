(ns auto-sim.demo.montecarlo-ui
  "Screen of the Monte-Carlo demonstrator (#47): one React component, written with reagent.

  It shows the drawing of the points, the counter of green and red points with the estimation of π they give, the
  table of the last ten draws and the convergence chart, the control bar, the slider of the scenes, the speed
  and the three modes of play, and the story. The scene and the number of draws shown are the shared state: the
  story and the views follow them, the slider and the buttons move them.

  The story is told in scenes (`auto-sim.demo.montecarlo-scene/story`, read by `auto-sim.story`). Played, a scene is read, with the time to read
  it or the voice reading it, then its draws are played at its speed, very slowly at first; the screen appears part
  by part, the text alone at the very start. Each scene puts the focus on some views: they are outlined, the others
  fade. The slider runs over the scenes, each one taking the same length, so the start is as reachable as the end.

  Every view keeps its place from the start, and numbers sit in boxes of fixed width: nothing moves when a view
  appears or a number changes. Three layouts follow the width of the screen: three columns, the story beside the
  views, or the story above them; on a narrow screen, the view in focus is brought into sight.

  The voice is recorded by `bb voice` and served with the demonstrator; the voice of the browser stands in for a
  missing file. It is on by default; when the browser refuses to play a sound before the visitor has touched the page
  (autoplay policy), the story goes on at the pace of reading and the voice starts at the first touch of the visitor
  (a click, a tap or a key anywhere on the page).

  The simulation is piloted by the pure functions of `auto-sim.engine.pilot`; only the timer of the automatic mode
  lives here. Everything is drawn in SVG, styles are inline (CSP compatible); colors are CSS variables `--mc-*`, with
  the palette of the landing as default, so the page holding the component can change them.

  The component fills the HTML element of id `demo-montecarlo`; its attribute `data-lang` (`fr` or `en`) chooses
  the language (buttons FR / EN in the dev build only, never in the webjar), the parameter `scene` of the address (`?scene=6`) the scene it starts at. The browser keeps where the visitor
  stopped, the voice and the settings (`localStorage`): the demonstrator starts again from there.

  At the first visit, the level of reading is asked and the story waits for the answer, unless the address gives it
  (`?level=expert`)."
  (:require
   ["react-dom"                    :as react-dom]
   [auto-opti.problems.montecarlo  :as opt-mc]
   [auto-sim                       :as-alias sim]
   [auto-sim.demo.montecarlo       :as mc]
   [auto-sim.demo.montecarlo-scene :as mcs]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.story                 :as sim-story]
   [cljs.reader                    :as reader]
   [clojure.string                 :as str]
   [reagent.core                   :as r]
   [reagent.dom.client             :as rdc]))

(def ^:private story "The story told, its scenes read by `auto-sim.story`." mcs/story)

(def ^:private scenes "The scenes of the story." (:scenes story))

;; ********************************************************************************
;; Texts and colors
;; ********************************************************************************

(def dic
  {:rewind {:fr "Retour au début"
            :en "Back to start"}
   :back {:fr "Un pas en arrière"
          :en "One step back"}
   :close {:fr "Fermer"
           :en "Close"}
   :play {:fr "Lecture"
          :en "Play"}
   :pause {:fr "Pause"
           :en "Pause"}
   :step {:fr "Un pas en avant"
          :en "One step forward"}
   :fast-forward {:fr "Aller à la fin"
                  :en "Go to the end"}
   :draws {:fr "Tirages"
           :en "Draws"}
   :pace {:fr "Rythme"
          :en "Pace"}
   :controls {:fr "Commandes"
              :en "Controls"}
   :drawing-title {:fr "Le dessin"
                   :en "The drawing"}
   :counter-title {:fr "L'estimation de π"
                   :en "The estimation of π"}
   :green {:fr "verts"
           :en "green"}
   :red {:fr "rouges"
         :en "red"}
   :in-circle {:fr "dans le cercle"
               :en "in the circle"}
   :out-circle {:fr "hors du cercle"
                :en "out of the circle"}
   :gap {:fr "écart à π"
         :en "gap to π"}
   :last-draws {:fr "Les derniers tirages"
                :en "The last draws"}
   :no-draw {:fr "Aucun tirage pour l'instant."
             :en "No draw yet."}
   :distance {:fr "distance"
              :en "distance"}
   :formula {:fr "π = surface du cercle ≈ surface du carré × part des verts"
             :en "π = area of the circle ≈ area of the square × share of green"}
   :estimate {:fr "estimation de π"
              :en "estimation of π"}
   :chart {:fr "Estimation de π après chaque tirage"
           :en "Estimation of π after each draw"}
   :drawing-label
   {:fr
    "Le carré de côté 2, le cercle de rayon 1 inscrit et les fléchettes tirées : vertes dans le cercle, rouges dehors"
    :en
    "The square of side 2, the inscribed circle of radius 1 and the darts thrown: green inside the circle, red outside"}
   :chart-label
   {:fr
    "Courbe de l'estimation de π selon le nombre de tirages, avec son intervalle de confiance et la vraie valeur de π"
    :en
    "Curve of the estimation of π by the number of draws, with its confidence interval and the true value of π"}
   :story {:fr "Le récit"
           :en "The story"}
   :previous-page {:fr "← Page précédente"
                   :en "← Previous page"}
   :next-page {:fr "Page suivante →"
               :en "Next page →"}
   :voice-on {:fr "Voix activée"
              :en "Voice on"}
   :voice-off {:fr "Écouter"
               :en "Listen"}
   :discovery {:fr "Découverte"
               :en "Discovery"}
   :school {:fr "Lycée"
            :en "High school"}
   :expert {:fr "Expert"
            :en "Expert"}
   :total {:fr "total"
           :en "total"}
   :target {:fr "La cible"
            :en "The target"}
   :estimate-title {:fr "Notre estimation"
                    :en "Our estimation"}
   :tutorial {:fr "Mode d'emploi"
              :en "How to use"}
   :tutorials {:fr "Mode d'emploi"
               :en "How-to"}
   :level {:fr "Niveau de lecture"
           :en "Reading level"}
   :ask-level {:fr "Quel niveau de lecture ?"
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
   :voice-credit
   {:fr
    "Voix de synthèse Piper : SIWIS (CC BY 4.0) en français, LJ Speech (domaine public) en anglais."
    :en
    "Voice synthesized by Piper: SIWIS (CC BY 4.0) in French, LJ Speech (public domain) in English."}
   :scene {:fr "Scène"
           :en "Scene"}
   :previous-scene {:fr "Scène précédente"
                    :en "Previous scene"}
   :next-scene {:fr "Scène suivante"
                :en "Next scene"}
   :settings {:fr "Réglages"
              :en "Settings"}
   :step-of {:fr "Étape"
             :en "Step"}
   :ci {:fr "intervalle de confiance à 95 %"
        :en "95% confidence interval"}
   :true-value {:fr "vraie valeur de π"
                :en "true value of π"}})

(defn- color
  "A color of the palette, a CSS variable the page can set, with the landing palette as default."
  [k]
  (get {:text "var(--mc-text, #2c3e50)"
        :muted "var(--mc-muted, #5b6470)"
        ;; #a65200 and not the #b35900 of the landing: 5:1 on the soft accent, the 4.5:1 of WCAG AA (4.4 with #b35900)
        :accent "var(--mc-accent, #a65200)"
        :accent-soft "var(--mc-accent-soft, #fff3e0)"
        ;; Text and icons drawn on the accent: white on the dark orange, dark on the light orange of a dark mode
        :on-accent "var(--mc-on-accent, #ffffff)"
        :green "var(--mc-green, #2e7d32)"
        :red "var(--mc-red, #c62828)"
        :faded-green "var(--mc-faded-green, #a5d6a7)"
        :faded-red "var(--mc-faded-red, #ef9a9a)"
        :line "var(--mc-line, #e3e6ea)"
        :card "var(--mc-card, #ffffff)"
        :soft "var(--mc-soft, #f7f8fa)"
        :band "var(--mc-band, #ffe0b2)"
        :curve "var(--mc-curve, #2c3e50)"}
       k))

(def paces
  "The paces of the story the user can choose: the whole story, voice, pauses and draws, read slower or faster."
  [0.75 1 1.5])

(defn- pace "The pace chosen, 1 by default." [state-value] (or (:pace state-value) 1))

(defn- css-color
  "The value of the color `k` of the palette, for a canvas, which does not read CSS variables."
  [k]
  (let [[_ var-name fallback] (re-find #"var\((--[\w-]+), ([^)]+)\)" (color k))
        v (some-> (js/getComputedStyle js/document.documentElement)
                  (.getPropertyValue var-name)
                  str/trim)]
    (if (seq v) v fallback)))

;; ********************************************************************************
;; State: the scene shown and the draws shown, the pilot holding the simulation
;; ********************************************************************************

(def scene-steps "Steps of the slider in each scene: every scene takes the same length." 1000)

(defn- n-shown "Number of draws shown." [pilot] (dec (::sim/iteration (sim-pilot/current pilot))))

(defn- draws-of
  "The points drawn in `snapshot` and the indicator of the green ones: their number `:n`, and `:at`, the number of green
  points among the `i`+1 first ones, read from the indicator of the simulation (a tb-var of auto-opti)."
  [snapshot]
  (let [points (mc/points snapshot)]
    {:points points
     :greens {:n (count points)
              :at #(mc/green-at snapshot %)}}))

(defn- count-at
  "The green and red points among the `i`+1 first ones."
  [greens i]
  (let [g ((:at greens) i)]
    {:green g
     :red (- (inc i) g)}))

(defn- estimate-at
  "The estimation of π with the `i`+1 first points."
  [greens i]
  (mc/estimate ((:at greens) i) (inc i)))

(defn- scene [state-value] (scenes (:scene state-value)))

(defn- shown-scene
  "The scene `i` if the visitor sees it, else the nearest one seen in the direction `dir` (1 or -1), else the nearest
  one seen in the other direction: the tutorial scenes may be left out."
  [{:keys [tutorial?]} i dir]
  (let [seen? #(or tutorial? (not (:tutorial? (scenes %))))
        in? #(< -1 % (count scenes))
        from-i (fn [d] (first (filter seen? (take-while in? (iterate #(+ % d) i)))))]
    (or (from-i dir) (from-i (- dir)) i)))

(def ^:private chunk-draws
  "The draws computed at once when going far: the page shows the ones already computed between two chunks, so it never
  freezes, and a jump to the end plays the convergence fast."
  20000)

(defonce ^:private going-to (atom nil))

(defonce ^:private jumping? (r/atom false))

(defn- advance!
  "Shows the snapshot at `iteration`, computed by chunks of [[chunk-draws]], one per frame; a new call stops the previous
  one. While a far jump is computed, and a moment after, the views appear without fading in: a page opened at a far
  scene is shown as it is, not half faded (and checked so by axe)."
  [state iteration]
  (let [token #js {}]
    (reset! going-to token)
    (when (> (- iteration (inc (n-shown (:pilot @state)))) chunk-draws) (reset! jumping? true))
    ((fn step []
       (when (identical? token @going-to)
         (let [shown (inc (n-shown (:pilot @state)))
               next-iteration
               (if (> iteration shown) (min iteration (+ shown chunk-draws)) iteration)]
           (swap! state update :pilot sim-pilot/advance-to-iteration next-iteration)
           (if (< next-iteration iteration)
             (js/requestAnimationFrame step)
             (js/setTimeout #(when (identical? token @going-to) (reset! jumping? false)) 100))))))))

(defn- show!
  "Shows the scene `i` with `n` draws, kept in the draws of the scene; a scene left out gives its place to the next
  one seen in the direction `dir` (1 by default). The scene is read again when played from its start."
  ([state i n] (show! state i n 1))
  ([state i n dir]
   (let [i (shown-scene @state (max 0 (min (dec (count scenes)) i)) dir)
         [from to] (:draws (scenes i))
         n (max from (min to n))]
     (swap! state assoc :scene i :phase (if (> n from) :looked :start))
     (advance! state (inc n)))))

(defn- position
  "The position of the slider."
  [{:keys [scene pilot]}]
  (let [[from to] (:draws (scenes scene))
        n (n-shown pilot)]
    (+ (* scene scene-steps)
       (if (= from to) 0 (js/Math.round (* scene-steps (/ (- n from) (- to from))))))))

(defn- show-position!
  [state v]
  (let [i (min (dec (count scenes)) (quot v scene-steps))
        [from to] (:draws (scenes i))]
    (show! state
           i
           (+ from (js/Math.round (* (- to from) (/ (- v (* i scene-steps)) scene-steps)))))))

(defn- reading-ms
  "Time to read and understand `text`: 2.5 words a second, plus 2 seconds."
  [text]
  (+ 2000 (* 400 (count (str/split (str/trim text) #"\s+")))))

;; ********************************************************************************
;; Voice: recorded by `bb voice`, else the speech synthesis of the browser
;; ********************************************************************************

(def voice-dir "Where the recorded voice is served." "/demos/montecarlo/voice/")

(defonce ^:private audio (atom nil))

(defn- synthesis? [] (exists? js/window.speechSynthesis))

(defn- silence!
  []
  (some-> @audio
          .pause)
  (reset! audio nil)
  (when (synthesis?) (.cancel js/window.speechSynthesis)))

(defn- voice-rank
  "The best voices of the systems first: natural (Edge), premium or enhanced (macOS), Google (Chrome)."
  [voice]
  (let [n (str/lower-case (.-name voice))]
    (cond
      (str/includes? n "natural") 0
      (str/includes? n "premium") 1
      (or (str/includes? n "enhanced") (str/includes? n "amélioré")) 2
      (str/includes? n "google") 3
      :else 4)))

(defn- best-voice
  [lang]
  (->> (.getVoices js/window.speechSynthesis)
       (filter #(str/starts-with? (.-lang %) (name lang)))
       (sort-by voice-rank)
       first))

(defn- synthesize!
  "Reads `text` with the best voice of the browser at `rate`, then calls `on-end`; when there is none, calls `on-end` at
  once."
  [text lang rate on-end]
  (if-not (synthesis?)
    (on-end)
    (let [u (js/SpeechSynthesisUtterance. text)]
      (set! (.-lang u) (if (= lang :en) "en-US" "fr-FR"))
      (set! (.-rate u) rate)
      (some->> (best-voice lang)
               (set! (.-voice u)))
      (set! (.-onend u) on-end)
      (.speak js/window.speechSynthesis u))))

(defn- speak!
  "Reads aloud the scene `i` in `lang` at the pace `rate`, with its recorded voice, else the browser's, then calls
  `on-end`; `on-duration` is called with the seconds of the recorded voice when they are known, at its normal pace.
  `on-allowed` is called with true when the recording plays, with false when the browser refuses to play it before
  the visitor has touched the page: the voice of the browser would be refused as well, it is not tried."
  [i level lang rate on-duration on-end on-allowed]
  (silence!)
  (let [a (js/Audio. (str voice-dir (sim-story/voice-file story level lang i)))
        fallback (fn []
                   (when (identical? a @audio)
                     (synthesize! (sim-story/spoken story i level lang) lang rate on-end)))]
    (reset! audio a)
    (set! (.-playbackRate a) rate)
    (set! (.-onloadedmetadata a) #(when (identical? a @audio) (on-duration (.-duration a))))
    (set! (.-onended a) #(when (identical? a @audio) (on-end)))
    (set! (.-onerror a) fallback)
    (-> (.play a)
        (.then #(when (identical? a @audio) (on-allowed true)))
        (.catch (fn [e]
                  (if (= "NotAllowedError" (.-name e))
                    (when (identical? a @audio) (reset! audio nil) (on-allowed false))
                    (fallback)))))))

;; ********************************************************************************
;; Play
;; ********************************************************************************

(defn- stop-timer!
  [state]
  (some-> (:timer @state)
          js/clearTimeout)
  (silence!)
  (swap! state assoc :timer nil :playing? false :utterance nil))

(declare tick!)

(defn- after!
  "The next tick, in `ms` milliseconds."
  [state ms]
  (some-> (:timer @state)
          js/clearTimeout)
  (swap! state assoc :timer (js/setTimeout #(tick! state) ms)))

(defonce ^:private user-scrolled-at (atom 0))

(def ^:private view-of
  "The view showing each part of the screen."
  {:square :drawing
   :circle :drawing
   :points :drawing
   :table :table
   :counter :counter
   :chart :chart
   :band :chart})

(defn- scroll-to-focus!
  "Brings into sight the view the scene reveals, else the first one it puts the focus on, when it is out of sight,
  unless the user scrolled lately."
  [state]
  (let [{:keys [reveal focus]} (scene @state)]
    (when (< 4000 (- (js/Date.now) @user-scrolled-at))
      (when-let [k (or (some view-of reveal) (first (sort focus)))]
        (some-> (js/document.getElementById (str "mc-" (name k)))
                (.scrollIntoView #js {:behavior "smooth"
                                      :block "nearest"}))))))

(defn- read!
  "Reads the scene shown: aloud, or in the time to read it. Its end is first estimated, then, with the voice, set by
  the length of the recording: the draws of the scene are played to end with the reading."
  [state]
  (let [{:keys [lang voice?]
         i :scene}
        @state
        token (js-obj)
        now (js/Date.now)]
    (swap! state assoc
      :phase :read
      :utterance token
      :heard? false
      :after? false
      :read-end (+ now
                   (/ (reading-ms (sim-story/text story i (:level @state) lang)) (pace @state))))
    (when voice?
      (speak! i
              (:level @state)
              lang
              (pace @state)
              (fn [seconds]
                (when (and (identical? token (:utterance @state)) (js/isFinite seconds))
                  (swap! state assoc :read-end (+ now (/ (* 1000 seconds) (pace @state))))))
              #(when (identical? token (:utterance @state)) (swap! state assoc :heard? true))
              #(when (identical? token (:utterance @state))
                 (swap! state assoc :voice-blocked? (not %)))))
    (tick! state)))

(defn- draw! [state] (swap! state assoc :utterance nil) (swap! state update :pilot sim-pilot/step))

(defn- draws!
  "Plays the next draws of the scene, at the speed ending them with the reading: one at a time, or, when they are too
  fast for one at each tick, the draws of 20 milliseconds together."
  [state to]
  (let [{:keys [read-end pilot]} @state
        n (n-shown pilot)
        speed (/ (* 1000 (- to n)) (max 50 (- read-end (js/Date.now))))
        interval (max 20 (/ 1000 speed))
        k (max 1 (js/Math.round (/ (* speed interval) 1000)))
        n (min to (+ k n))]
    (swap! state update :pilot sim-pilot/advance-to-iteration (inc n))
    (after! state interval)))

(defn- tick!
  "One step of the play. A scene shows its point if it draws first, leaves the time to look at what it reveals, is
  read while its draws are played, or, for a scene `:draws-after` some seconds, before its draws played in these
  seconds; then, after a short silence, comes the next scene."
  [state]
  (let [{:keys [pilot phase voice? voice-blocked? heard? read-end after?]
         i :scene
         :as state-value}
        @state
        {[_ to] :draws
         :keys [draw-first? look draws-after]}
        (scene state-value)
        n (n-shown pilot)]
    (case phase
      :start (if (and draw-first? (< n to))
               (do (draw! state)
                   (swap! state assoc :phase :drawn)
                   (after! state (/ 300 (pace state-value))))
               (do (swap! state assoc :phase :drawn) (tick! state)))
      :drawn (do (swap! state assoc :phase :looked)
                 (after! state (/ (* 1000 (or look 0)) (pace state-value))))
      :looked (read! state)
      :read (let [now (js/Date.now)
                  read? (or heard?
                            (and (or (not voice?) voice-blocked?) (>= now read-end))
                            (> now (+ read-end 8000)))]
              (cond
                (and draws-after (not after?))
                (if read?
                  (do (swap! state assoc
                        :after? true
                        :heard? true
                        :read-end (+ now (/ (* 1000 draws-after) (pace state-value))))
                      (tick! state))
                  (after! state 200))
                (< n to) (draws! state to)
                read? (do (swap! state assoc :phase :pause)
                          (after! state (/ (* 1000 sim-story/pause-seconds) (pace state-value))))
                :else (after! state 200)))
      (let [j (if (< i (dec (count scenes))) (shown-scene state-value (inc i) 1) i)]
        (if (> j i)
          (do (swap! state assoc :scene j :phase :start) (scroll-to-focus! state) (tick! state))
          (stop-timer! state))))))

(defn- play! [state] (stop-timer! state) (swap! state assoc :playing? true) (tick! state))

(defn- pause! [state] (stop-timer! state))

(defn- go-to-scene!
  "Shows the start of the scene `i`; played, it is read again."
  [state i]
  (pause! state)
  (show! state i (first (:draws (scenes i))))
  (scroll-to-focus! state))

(defn- step-forward!
  [state]
  (pause! state)
  (let [{i :scene
         :keys [pilot]
         :as state-value}
        @state
        n (n-shown pilot)]
    (if (< n (second (:draws (scene state-value))))
      (show! state i (inc n))
      (show! state (inc i) n))))

(defn- step-back!
  [state]
  (pause! state)
  (let [{i :scene
         :keys [pilot]
         :as state-value}
        @state
        n (n-shown pilot)]
    (if (> n (first (:draws (scene state-value))))
      (show! state i (dec n))
      (show! state (dec i) n -1))))

;; ********************************************************************************
;; Helpers
;; ********************************************************************************

(defn- fmt
  "`x` with `digits` decimals, in the number format of `lang`."
  [lang x digits]
  (.toLocaleString x
                   (if (= lang :fr) "fr-FR" "en-US")
                   #js {:minimumFractionDigits digits
                        :maximumFractionDigits digits}))

(defn- rich-text
  "`text` with the words between `**` emphasized, and the French punctuation kept on the line of its word."
  [text]
  (into [:<>]
        (map-indexed (fn [i part]
                       (if (odd? i)
                         ^{:key i}
                         [:strong {:style {:color (color :accent)}}
                          part]
                         ^{:key i} [:span part]))
                     (str/split (str/replace text #" ([?:;!])" "\u00a0$1") #"\*\*" -1))))

(defn- panel
  "A view of the screen, lifted by a shadow when the story puts the focus on it, faded when the focus is elsewhere; no
  colored frame, which would be one more square around the drawing. Before the story reveals it, it is only a ghost,
  barely seen, so that nothing moves when it appears or takes the focus; or, on a narrow screen, where every view has
  the width of the screen, it is not there at all.
  `seen` is `:shown`, `:ghost`, `:gone` or, on a narrow screen, `{:folded label :on-unfold f}`: a view the story does
  not look at shrinks to its label, so the one it looks at comes up under the text; a touch unfolds it; `focus` is `:print` when the page is printed: no focus, no transition."
  [focus seen k title & children]
  (if (map? seen)
    [:button {:on-click (:on-unfold seen)
              :style {:display "flex"
                      :justify-content "space-between"
                      :width "100%"
                      :padding "0.6rem 1.2rem"
                      :background (color :card)
                      :border (str "1px solid " (color :line))
                      :border-radius "10px"
                      :color (color :muted)
                      :font-size "1rem"
                      :font-weight 600
                      :cursor "pointer"}}
     [:span (:folded seen)]
     [:span "▾"]]
    (let [print? (= :print focus)
          focus (if print? #{} focus)
          visible? (= :shown seen)
          focused? (contains? focus k)
          faded? (and (seq focus) (not focused?))]
      (into [:section {:id (str "mc-" (name k))
                       :inert (not visible?)
                       :aria-hidden (not visible?)
                       :style {:background (color :card)
                               :border (str "1px solid " (color :line))
                               :border-radius "10px"
                               :padding "1rem 1.2rem"
                               :box-shadow (if focused? "0 6px 24px rgba(44, 62, 80, 0.16)" "none")
                               ;; A view not shown yet is a silhouette, out of reach (inert, hidden from assistive
                               ;; technologies); a view out of focus loses its colors, not its contrast (WCAG AA).
                               :opacity (if visible? 1 0.25)
                               :filter (if (and visible? faded?) "grayscale(1)" "none")
                               :pointer-events (if visible? "auto" "none")
                               :display (if (= :gone seen) "none" "block")
                               :transition (if (or print? @jumping?)
                                             "none"
                                             "opacity 0.8s, filter 0.8s, box-shadow 0.6s")
                               :min-width 0}}
             (when title
               [:h2 {:style {:font-size "1.1rem"
                             :margin "0 0 0.6rem"
                             :color (color :text)}}
                title])]
            children))))

;; ********************************************************************************
;; Views
;; ********************************************************************************

(def ^:private digits
  "Numbers in figures of equal width, so a number changing does not move what is around it."
  {:font-variant-numeric "tabular-nums"})

(defn- tr-distance [lang] (if (= lang :en) "distance to the center" "distance au centre"))

(defn- tr-tirage [lang] (if (= lang :en) "Draw" "Tirage"))

(defn- old-points
  "The faded points, all but the 10 last ones, drawn on a canvas under the drawing, with the square and the circle
  colored under them: a new point draws only itself, so half a million points stay smooth. Everything is drawn again
  only when points go away or the square or the circle appears."
  [_points _n-old _square? _circle?]
  (let [canvas (atom nil)
        drawn (atom nil)
        size 1000
        px (fn [v] (* size (/ (+ v 1.06) 2.12)))
        py (fn [v] (* size (/ (- 1.06 v) 2.12)))
        paint! (fn [points n-old square? circle?]
                 (when-let [c @canvas]
                   (let [ctx (.getContext c "2d")
                         {:keys [k bg]} @drawn
                         bg-now [square? circle?]
                         from (if (and (= bg bg-now) k (<= k n-old)) k 0)
                         green (css-color :faded-green)
                         red (css-color :faded-red)
                         r 3]
                     (when (zero? from)
                       (.clearRect ctx 0 0 size size)
                       (when square?
                         (set! (.-fillStyle ctx) (css-color :soft))
                         (.fillRect ctx (px -1) (py 1) (- (px 1) (px -1)) (- (py -1) (py 1))))
                       (when circle?
                         (set! (.-fillStyle ctx) "rgba(46, 125, 50, 0.06)")
                         (.beginPath ctx)
                         (.arc ctx (px 0) (py 0) (- (px 1) (px 0)) 0 (* 2 js/Math.PI))
                         (.fill ctx)))
                     (loop [i from]
                       (when (< i n-old)
                         (let [{::opt-mc/keys [x y in?]} (points i)]
                           (set! (.-fillStyle ctx) (if in? green red))
                           (.fillRect ctx (- (px x) r) (- (py y) r) (* 2 r) (* 2 r)))
                         (recur (inc i))))
                     (reset! drawn {:k n-old
                                    :bg bg-now}))))
        paint-args! (fn [this]
                      (let [[_ points n-old square? circle?] (r/argv this)]
                        (paint! points n-old square? circle?)))]
    (r/create-class {:display-name "old-points"
                     :component-did-mount paint-args!
                     :component-did-update paint-args!
                     :reagent-render (fn [_ _ _ _] [:canvas {:ref #(reset! canvas %)
                                                             :width size
                                                             :height size
                                                             :style {:position "absolute"
                                                                     :inset 0
                                                                     :width "100%"
                                                                     :height "100%"
                                                                     :pointer-events "none"}}])})))

(defn- nearest
  "The number of the point of `points` nearest to (`px`, `py`) within `radius`: looked for among all the points when
  they are few, among the 10 last ones else; nil when none."
  [points px py radius]
  (let [n (count points)]
    (loop [i (if (<= n 20000) 0 (max 0 (- n 10)))
           best nil
           best-d (* radius radius)]
      (if (< i n)
        (let [{::opt-mc/keys [x y]} (points i)
              d (+ (* (- x px) (- x px)) (* (- y py) (- y py)))]
          (if (<= d best-d) (recur (inc i) i d) (recur (inc i) best best-d)))
        best))))

(defn- rope
  "π told with a rope, at the level of discovery: a rope of length π winds into a perfect circle 1 wide, when `read?`
  turns true, as the scene is read. The rope and the circle are drawn by dashes of their exact length, the one of the
  circle a hair longer, so that it closes. Animated by `element.animate`, not by a `<style>` of keyframes, that the
  policy of the landing forbids (`style-src 'self'`); it is started once, a new rendering does not start it again."
  [_read?]
  (let [d 0.6
        c (* js/Math.PI d)
        cy -0.25
        circle (atom nil)
        line (atom nil)
        started? (atom false)
        animate (fn [el from to]
                  (.animate el
                            (clj->js [{:strokeDashoffset from} {:strokeDashoffset to}])
                            #js {:duration 4000
                                 :easing "ease-in-out"
                                 :fill "forwards"}))
        start! (fn [read?]
                 (when (and read? (not @started?) @circle @line)
                   (reset! started? true)
                   (animate @circle c 0)
                   (animate @line 0 (- c))))
        label (fn [x y text color] [:text {:x x
                                           :y y
                                           :text-anchor "middle"
                                           :font-size 0.13
                                           :font-weight 700
                                           :fill color}
                                    text])]
    (r/create-class
     {:display-name "rope"
      :component-did-mount (fn [this] (start! (second (r/argv this))))
      :component-did-update (fn [this] (start! (second (r/argv this))))
      :reagent-render (fn [_read?] [:g
                                    [:line {:x1 (- (/ d 2))
                                            :y1 cy
                                            :x2 (/ d 2)
                                            :y2 cy
                                            :stroke (color :muted)
                                            :stroke-width 0.012
                                            :stroke-dasharray "0.03 0.03"}]
                                    (label 0 (- cy 0.05) "1" (color :muted))
                                    [:circle {:cx 0
                                              :cy cy
                                              :r (/ d 2)
                                              :fill "none"
                                              :stroke (color :accent)
                                              :stroke-width 0.03
                                              :stroke-linecap "round"
                                              :stroke-dasharray (str (+ c 0.01) " " c)
                                              :stroke-dashoffset c
                                              :transform (str "rotate(90 0 " cy ")")
                                              :data-mc-rope true
                                              :ref #(reset! circle %)}]
                                    [:line {:x1 (- (/ c 2))
                                            :y1 0.55
                                            :x2 (/ c 2)
                                            :y2 0.55
                                            :stroke (color :accent)
                                            :stroke-width 0.03
                                            :stroke-linecap "round"
                                            :stroke-dasharray (str c " " c)
                                            :ref #(reset! line %)}]
                                    (label 0 0.78 "π ≈ 3,14" (color :accent))])})))

(defn- drawing
  "The square, the circle and the points: the 10 last ones vivid, the last one circled, the older ones faded. The scene
  presenting the square, then the circle, draws it in the accent color with its measures."
  [state lang points revealed scene-id]
  (let [points (if (:points revealed) points [])
        n (count points)
        hover (:hover @state)
        n-old (max 0 (- n 10))]
    [:div {:style {:position "relative"}}
     [old-points points n-old (boolean (:square revealed)) (boolean (:circle revealed))]
     [:svg {:view-box "-1.06 -1.06 2.12 2.12"
            :role "img"
            :aria-label (get-in dic [:drawing-label lang])
            :style {:width "100%"
                    :display "block"
                    :position "relative"}
            :on-mouse-move
            (fn [e]
              (let [box (.getBoundingClientRect (.-currentTarget e))
                    x (- (* 2.12 (/ (- (.-clientX e) (.-left box)) (.-width box))) 1.06)
                    y (- 1.06 (* 2.12 (/ (- (.-clientY e) (.-top box)) (.-height box))))
                    i (nearest points x y 0.04)]
                (when (not= i (:hover @state)) (swap! state assoc :hover i))))
            :on-mouse-leave #(swap! state assoc :hover nil)}
      (when-not (:square revealed)
        (if (= :discovery (:level @state))
          ;; The rope winds as the scene is read
          [rope (let [{:keys [phase playing?]} @state] (and playing? (= :read phase)))]
          [:text {:x 0
                  :y 0.12
                  :text-anchor "middle"
                  :font-size 0.42
                  :font-weight 700
                  :fill (color :line)}
           "π = ?"]))
      [:g {:transform "scale(1,-1)"
           :style {:opacity (if (:square revealed) 1 0)
                   :transition "opacity 1s"}}
       [:rect {:x -1
               :y -1
               :width 2
               :height 2
               :fill "none"
               :stroke (color (if (= scene-id :square) :accent :text))
               :stroke-width (if (= scene-id :square) 0.03 0.01)
               :style {:transition "stroke 0.6s, stroke-width 0.6s"}}]
       (when (:circle revealed)
         [:circle {:cx 0
                   :cy 0
                   :r 1
                   :fill "none"
                   :stroke (color (if (= scene-id :circle) :accent :text))
                   :stroke-width (if (= scene-id :circle) 0.03 0.01)
                   :style {:transition "stroke 0.6s, stroke-width 0.6s"}}])
       (when (= scene-id :circle)
         [:line {:x1 0
                 :y1 0
                 :x2 1
                 :y2 0
                 :stroke (color :accent)
                 :stroke-width 0.02}])
       (for [i (range n-old n)
             :let [{::opt-mc/keys [x y in?]} (points i)
                   last? (= i (dec n))]]
         ^{:key i}
         [:circle {:cx x
                   :cy y
                   :r (if last? 0.045 0.03)
                   :fill (color (if in? :green :red))
                   :stroke (when last? (color :text))
                   :stroke-width 0.014
                   :style {:cursor "pointer"}}])
       (when-let [{::opt-mc/keys [x y in?]} (and hover (< hover n) (points hover))]
         [:circle {:cx x
                   :cy y
                   :r 0.06
                   :fill (color (if in? :green :red))
                   :stroke (color :accent)
                   :stroke-width 0.02
                   :style {:pointer-events "none"}}])]
      (let [label (fn [x y size text] [:text {:x x
                                              :y y
                                              :text-anchor "middle"
                                              :font-size size
                                              :font-weight 700
                                              :fill (color :accent)}
                                       text])]
        (case scene-id
          :square [:g
                   (label 0 0.94 0.09 (if (= lang :en) "side 2" "côté 2"))
                   (label 0 0.05 0.16 (if (= lang :en) "area 4" "surface 4"))]
          :circle [:g
                   (label 0.5 -0.05 0.09 (if (= lang :en) "radius 1" "rayon 1"))
                   (label 0 0.3 0.16 (if (= lang :en) "area π" "surface π"))]
          nil))]
     (when-let [{::opt-mc/keys [x y distance in?]} (and hover (< hover n) (points hover))]
       [:div {:style (merge digits
                            {:position "absolute"
                             :left (str (* 100 (/ (+ x 1.06) 2.12)) "%")
                             :top (str (* 100 (/ (- 1.06 y) 2.12)) "%")
                             :transform (str "translate("
                                             (if (> x 0.2) "calc(-100% - 14px)" "14px")
                                             ", "
                                             (if (> y 0.6) "10px" "calc(-100% - 10px)")
                                             ")")
                             :pointer-events "none"
                             :white-space "nowrap"
                             :background (color :card)
                             :border (str "1px solid " (color :line))
                             :border-left (str "4px solid " (color (if in? :green :red)))
                             :border-radius "8px"
                             :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                             :padding "0.5rem 0.75rem"
                             :font-size "1rem"
                             :line-height 1.5
                             :color (color :text)})}
        [:div {:style {:font-weight 700}}
         (str (tr-tirage lang) " " (inc hover))]
        [:div (str "x = " (fmt lang x 3) "   y = " (fmt lang y 3))]
        [:div {:style {:color (color (if in? :green :red))}}
         (str (tr-distance lang) " : " (fmt lang distance 3) (if in? " < 1" " ≥ 1"))]])]))

(defn- slot
  "`content` in a box of `width`, aligned on its right: a number changing does not move its neighbours."
  [width style content]
  [:span {:style (merge digits
                        {:display "inline-block"
                         :width width
                         :text-align "right"}
                        style)}
   content])

(defn- counter
  "The estimation of π given by the green and red points counted in the totals of the table, on the right under them,
  beside π, the target; the estimation hovered, or
  touched, tells its formula: the area of the circle is about the area of the square times the share of green points."
  [_lang _tr _greens]
  (let [formula? (r/atom false)]
    (fn [lang tr greens]
      (let [n (:n greens)
            green (if (pos? n) ((:at greens) (dec n)) 0)
            mean (when (pos? n) (:mean (mc/estimate green n)))]
        [:div
         [:div {:style {:padding "0.8rem"
                        :border-radius "8px"
                        :background (color :accent-soft)
                        :color (color :text)}}
          [:div {:style {:font-size "1.5rem"
                         :font-weight 800
                         :color (color :text)
                         :text-align "center"}}
           "π"]
          (let [heading (fn [text] [:div {:style {:font-size "0.8rem"
                                                  :font-weight 700
                                                  :letter-spacing "0.05em"
                                                  :text-transform "uppercase"
                                                  :color (color :muted)}}
                                    text])
                side {:flex "1 1 13rem"
                      :text-align "center"
                      :padding "0.5rem"
                      :border-radius "8px"
                      :min-width 0}]
            [:div {:style {:display "flex"
                           :flex-direction "row-reverse"
                           :align-items "stretch"
                           :flex-wrap "wrap-reverse"
                           :gap "0.8rem"
                           :margin-top "0.4rem"
                           :white-space "nowrap"}}
             [:div {:style (merge side
                                  {:position "relative"
                                   :cursor "help"})
                    :on-mouse-enter #(reset! formula? true)
                    :on-mouse-leave #(reset! formula? false)
                    :on-click #(swap! formula? not)}
              [heading (tr :estimate-title)]
              (when (and @formula? mean)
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
                 [:div (tr :formula)]
                 [:div {:style {:font-weight 700}}
                  "= 4 × " [:span {:style {:color (color :green)}}
                            green]
                  " / " n
                  " = " [:span {:style {:color (color :accent)}}
                         (fmt lang mean 4)]]])
              [:div {:style (merge digits
                                   {:font-size "clamp(1.8rem, 6.5vw, 2.8rem)"
                                    :font-weight 800
                                    :line-height 1.1
                                    :color (color :accent)})}
               (if mean (fmt lang mean 5) "—")]]
             [:div {:style (merge side
                                  {:background (color :card)
                                   :border (str "1px solid " (color :line))
                                   :display "flex"
                                   :flex-direction "column"
                                   :justify-content "space-between"})}
              [heading (str "◎ " (tr :target))]
              [:div {:style (merge digits
                                   {:font-size "clamp(1.8rem, 6.5vw, 2.8rem)"
                                    :font-weight 800
                                    :line-height 1.1
                                    :color (color :text)})}
               (str (fmt lang 3.14159 5) "…")]]])
          [:div {:style (merge digits
                               {:font-size "0.95rem"
                                :color (color :muted)
                                :text-align "center"
                                :margin-top "0.2rem"})}
           (str (tr :gap) " : " (if mean (fmt lang (abs (- mean js/Math.PI)) 5) "—"))]]]))))

(defn- draw-told
  "The draw `k` told in words, under its row at `top`: where it fell, why it is green or red, and the estimation of
  π it gives with the draws before it; in darts and a round at the level of discovery."
  [lang level top {::opt-mc/keys [distance in?]} {:keys [green]} {:keys [mean]} k]
  (let [en? (= lang :en)
        darts? (= level :discovery)
        c (color (if in? :green :red))
        strong (fn [text] [:strong {:style {:color c}}
                           text])
        d (fmt lang distance 3)]
    [:div {:style (merge digits
                         {:position "absolute"
                          :top top
                          :left "8%"
                          :right "8%"
                          :z-index 2
                          :pointer-events "none"
                          :background (color :card)
                          :border (str "1px solid " (color :line))
                          :border-left (str "4px solid " c)
                          :border-radius "8px"
                          :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                          :padding "0.5rem 0.75rem"
                          :font-size "0.95rem"
                          :line-height 1.5
                          :color (color :text)})}
     [:div {:style {:font-weight 700}}
      (str (cond
             darts? (if en? "Dart " "Fléchette n° ")
             en? "Draw "
             :else "Tirage n° ")
           k)]
     [:div
      (if en? (str "At " d " from the center, ") (str "À " d " du centre, "))
      (strong (if in? (if en? "less than 1" "moins de 1") (if en? "1 or more" "1 ou plus")))
      " : "
      (if in?
        (if en?
          (str "in the " (if darts? "round" "circle") ", green.")
          (str "dans le " (if darts? "rond" "cercle") ", vert."))
        (if en?
          (str "out of the " (if darts? "round" "circle") ", red.")
          (str "hors du " (if darts? "rond" "cercle") ", rouge.")))]
     [:div {:style {:color (color :muted)}}
      (if en?
        (str green " green out of " k " so far: π ≈ 4 × " green " / " k " = " (fmt lang mean 4))
        (str green
             " vert" (when (> green 1) "s")
             " sur " k
             " jusque-là : π ≈ 4 × " green
             " / " k
             " = " (fmt lang mean 4)))]]))

(defn- last-draws
  "The 10 last draws, newest first, hover linked with the drawing; a row hovered tells its draw in words.

  On a 320 px phone, the gaps between columns and the totals shrink, so that numbers of 6 digits stay in the frame."
  [state lang tr points greens rows]
  (let [n (count points)
        {:keys [hover row-top level]} @state
        padding "0.35em clamp(1px, calc(2cqi - 4px), 0.3em)"
        th {:text-align "right"
            :padding padding
            :white-space "nowrap"
            :font-weight 600
            :font-size "0.85em"
            :color (color :muted)
            :border-bottom (str "2px solid " (color :line))}
        td {:text-align "right"
            :padding padding
            :white-space "nowrap"
            :font-variant-numeric "tabular-nums"}]
    [:div {:style {:position "relative"
                   :container-type "inline-size"}}
     [:table {:style {:border-collapse "collapse"
                      :table-layout "auto"
                      :width "100%"
                      :white-space "nowrap"
                      :font-size "clamp(0.72rem, 3.1cqi, 1rem)"
                      :color (color :text)}}
      [:thead
       [:tr
        [:th {:style th}
         "#"]
        [:th {:style th}
         (tr :distance)]
        [:th {:style (assoc th :color (color :green))}
         (tr :green)]
        [:th {:style (assoc th :color (color :red))}
         (tr :red)]
        [:th {:style th}
         "π ≈"]]]
      [:tbody
       (for [i (range (dec n) (max -1 (- n (inc rows))) -1)
             :let [{::opt-mc/keys [distance in?]} (points i)
                   {:keys [green red]} (count-at greens i)
                   newest? (= i (dec n))]]
         ^{:key i}
         [:tr {:style {:background (cond
                                     (= hover i) (color :accent-soft)
                                     newest? (color :soft)
                                     :else "transparent")
                       :font-weight (if newest? 700 400)
                       :border-bottom (str "1px solid " (color :line))
                       :cursor "pointer"}
               :on-mouse-enter
               #(let [row (.-currentTarget %)]
                  (swap! state assoc :hover i :row-top (+ (.-offsetTop row) (.-offsetHeight row))))
               :on-mouse-leave #(swap! state assoc :hover nil :row-top nil)}
          [:td {:style td}
           (inc i)]
          [:td {:style (assoc td :color (color (if in? :green :red)))}
           (str (fmt lang distance 3) (if in? " < 1" " ≥ 1"))]
          [:td {:style (assoc td :color (color :green))}
           green]
          [:td {:style (assoc td :color (color :red))}
           red]
          [:td {:style td}
           (fmt lang (:mean (estimate-at greens i)) 4)]])
       (for [row (range rows)
             :let [i (- n 1 row)]
             :when (neg? i)]
         ^{:key (str "empty-" row)}
         [:tr {:style {:border-bottom (str "1px solid " (color :line))}}
          [:td {:style td
                :col-span 5}
           "\u00a0"]])]
      [:tfoot
       (let [{:keys [green red]} (if (pos? (:n greens))
                                   (count-at greens (dec n))
                                   {:green 0
                                    :red 0})
             total (assoc td
                          :font-weight 800
                          :font-size "clamp(1em, 3.6cqi, 1.15em)"
                          :border-top (str "2px solid " (color :text)))]
         [:tr
          [:td {:style total}
           n]
          [:td {:style (assoc total :color (color :muted) :font-size "0.95em")}
           (tr :total)]
          [:td {:style (assoc total :color (color :green))}
           green]
          [:td {:style (assoc total :color (color :red))}
           red]
          [:td {:style (assoc total :color (color :muted) :font-size "0.95em")}
           "↓"]])]]
     (when (and row-top hover (< hover n))
       [draw-told
        lang
        level
        row-top
        (points hover)
        (count-at greens hover)
        (estimate-at greens hover)
        (inc hover)])]))

(defn- convergence-chart
  "The estimation after each replication, its confidence interval and the true value of π."
  [lang tr greens band?]
  (let [w 520
        h 300
        left 60
        bottom 36
        top 10
        right 12
        y-min 2.4
        y-max 4.2
        total (:n greens)
        n (max 10 total)
        sx #(+ left (* (- w left right) (/ % n)))
        sy #(let [v (max y-min (min y-max %))]
              (- h bottom (* (- h bottom top) (/ (- v y-min) (- y-max y-min)))))
        sampled (map (fn [i] [(sx (inc i)) (estimate-at greens i)])
                     (if (<= total 600)
                       (range total)
                       (distinct (map #(js/Math.round (* % (/ (dec total) 599))) (range 600)))))
        pts (map (fn [[x e]] [x (:mean e)]) sampled)
        band (filter (comp :ci second) sampled)
        poly (fn [ps] (str/join " " (map (fn [[x y]] (str x "," y)) ps)))
        x-ticks (let [raw (/ n (if (>= n 100000) 3 5))
                      magnitude (js/Math.pow 10 (js/Math.floor (js/Math.log10 raw)))
                      r (/ raw magnitude)
                      step (* magnitude
                              (cond
                                (<= r 1) 1
                                (<= r 2) 2
                                (<= r 5) 5
                                :else 10))]
                  (range 0 (inc n) step))]
    [:div
     [:svg {:view-box (str "0 0 " w " " h)
            :role "img"
            :aria-label (tr :chart-label)
            :style {:width "100%"
                    :display "block"}}
      (when (and band? (seq band))
        [:polygon {:points (poly (concat (map (fn [[x e]] [x (sy (second (:ci e)))]) band)
                                         (reverse (map (fn [[x e]] [x (sy (first (:ci e)))])
                                                       band))))
                   :fill (color :band)}])
      (for [v [2.5 3 3.5 4]]
        ^{:key v}
        [:g
         [:line {:x1 left
                 :x2 (- w right)
                 :y1 (sy v)
                 :y2 (sy v)
                 :stroke (color :line)}]
         [:text {:x (- left 6)
                 :y (+ 4 (sy v))
                 :text-anchor "end"
                 :font-size 16
                 :fill (color :muted)}
          (fmt lang v 1)]])
      (for [t x-ticks]
        ^{:key t}
        [:text {:x (sx t)
                :y (- h bottom -16)
                :text-anchor (if (> (sx t) (- w right 40)) "end" "middle")
                :font-size 16
                :fill (color :muted)}
         (fmt lang t 0)])
      [:line {:x1 left
              :x2 (- w right)
              :y1 (sy js/Math.PI)
              :y2 (sy js/Math.PI)
              :stroke (color :accent)
              :stroke-width 1.5
              :stroke-dasharray "6 4"}]
      [:polyline {:points (poly (map (fn [[x v]] [x (sy v)]) pts))
                  :fill "none"
                  :stroke (color :curve)
                  :stroke-width 2}]
      [:line {:x1 left
              :x2 left
              :y1 top
              :y2 (- h bottom)
              :stroke (color :text)}]
      [:line {:x1 left
              :x2 (- w right)
              :y1 (- h bottom)
              :y2 (- h bottom)
              :stroke (color :text)}]
      [:text {:x (- w right)
              :y (- h 2)
              :text-anchor "end"
              :font-size 16
              :fill (color :muted)}
       (tr :draws)]
      [:text {:x 14
              :y (/ (- h bottom) 2)
              :text-anchor "middle"
              :font-size 16
              :fill (color :muted)
              :transform (str "rotate(-90 14 " (/ (- h bottom) 2) ")")}
       (tr :estimate)]]
     [:div {:style {:display "flex"
                    :gap "1.2rem"
                    :flex-wrap "wrap"
                    :font-size "0.9rem"
                    :color (color :muted)
                    :margin-top "0.3rem"}}
      [:span
       [:span {:style {:color (color :curve)}}
        "━━ "]
       (tr :estimate)]
      [:span
       [:span {:style {:color (color :accent)}}
        "╍╍ "]
       (tr :true-value)]
      (when band?
        [:span
         [:span {:style {:color (color :band)}}
          "███ "]
         (tr :ci)])]]))

(def icons
  "Small inline SVG paths, in a 16x16 box."
  {:rewind "M3 3h2v10H3zM13 3v10L6 8z"
   :back "M12 3v10L5 8z"
   :play "M4 3l9 5-9 5z"
   :pause "M4 3h3v10H4zM9 3h3v10H9z"
   :step "M4 3v10l7-5z"
   :fast-forward "M3 3v10l7-5zM11 3h2v10h-2z"})

(defn- button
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

(defn- phone?
  "Whether the screen is a phone's: narrow, or low as a phone held flat. The controls and the levels of reading are
  then folded, to give their room to the story and the views."
  [{:keys [width height]}]
  (or (< width 600) (< height 500)))

(defn- control-bar
  "The buttons, the bar of the story and the settings. On a phone, the bar takes the whole width on top, the buttons
  share the row under it, the settings come last."
  [state tr]
  (let [{:keys [pilot playing? settings?]
         i :scene
         :as state-value}
        @state
        phone? (phone? state-value)
        tutorials [:label {:style {:color (color :text)
                                   :order (if phone? 2 0)
                                   :white-space "nowrap"}}
                   [:input {:type "checkbox"
                            :checked (boolean (:tutorial? state-value))
                            :on-change #(swap! state (fn [v]
                                                       (-> v
                                                           (update :tutorial? not)
                                                           (assoc :menu? false
                                                                  :menu-closed (:scene v)))))
                            :style {:margin-right "0.4rem"}}]
                   (tr :tutorials)]
        n (n-shown pilot)
        at-start? (and (zero? i) (zero? n))
        at-end? (and (= i (dec (count scenes))) (>= n mc/n-max))
        select-style {:padding "0.3rem"
                      :border-radius "6px"
                      :border (str "1px solid " (color :line))
                      :font-size "0.95rem"}]
    [:div {:style {:display "flex"
                   :flex-wrap "wrap"
                   :align-items "center"
                   :gap (if phone? "0.6rem 0.4rem" "1rem")
                   :padding "0.7rem 1rem"
                   :background (color :card)
                   :border (str "1px solid " (color :line))
                   :border-radius "10px"
                   :box-shadow (if (contains? (:focus (scene state-value)) :controls)
                                 (str "0 0 0 3px " (color :accent))
                                 "none")
                   :transition "box-shadow 0.6s"}}
     [:div {:style (merge {:display "flex"
                           :align-items "center"}
                          (when phone?
                            {:order 2
                             :flex "1 1 auto"
                             :justify-content "space-around"}))}
      [button :rewind tr at-start? #(go-to-scene! state 0)]
      [button :back tr at-start? #(step-back! state)]
      (if playing?
        [button :pause tr false #(pause! state) true]
        [button :play tr at-end? #(play! state) true])
      [button :step tr at-end? #(step-forward! state)]
      [button
       :fast-forward
       tr
       at-end?
       #(do (pause! state) (show! state (dec (count scenes)) mc/n-max))]]
     [:label {:style {:flex (if phone? "1 1 100%" "1 1 240px")
                      :order (if phone? 1 0)
                      :min-width 0
                      :color (color :text)}}
      [:span {:style {:display "flex"
                      :justify-content "space-between"
                      :gap "0.5rem"
                      :white-space "nowrap"
                      :font-weight 600}}
       [:span (tr :scene) " " (inc i) (str " / " (count scenes))]
       [:span {:style {:color (color :muted)}}
        (tr :draws)
        " : "
        [slot "4.2em" {} n]
        (when-not phone? (str " / " mc/n-max))]]
      [:input {:type "range"
               :min 0
               :max (dec (* scene-steps (count scenes)))
               :value (position state-value)
               :style {:width "100%"
                       :accent-color (color :accent)}
               :on-change #(do (pause! state)
                               (show-position! state (js/parseInt (.. % -target -value))))}]]
     (when phone? tutorials)
     (when-not phone?
       [:button {:title (tr :settings)
                 :aria-label (tr :settings)
                 :aria-expanded (boolean settings?)
                 :on-click #(swap! state update :settings? not)
                 :style {:order (if phone? 2 0)
                         :padding "0.4rem 0.6rem"
                         :border-radius "8px"
                         :border (str "1px solid " (color :line))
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
         [:select {:value (pace state-value)
                   :style select-style
                   :on-change #(let [p (js/parseFloat (.. % -target -value))]
                                 (swap! state
                                   (fn [v] (assoc v :pace p :menu? false :menu-closed (:scene v))))
                                 (some-> @audio
                                         (set! -playbackRate p)))}
          (for [p paces]
            ^{:key p}
            [:option {:value p}
             (str "×"
                  (cond-> (str p)
                    (= :fr (:lang state-value)) (str/replace "." ",")))])]]
        (when-not phone? tutorials)])]))

(defn- unblock-voice!
  "After a touch of the visitor, plays the voice the browser refused (autoplay policy): at once when the scene is being
  read, else at the next one."
  [state]
  (let [{:keys [voice-blocked? playing? phase]} @state]
    (when voice-blocked?
      (swap! state assoc :voice-blocked? false)
      (when (and playing? (= :read phase)) (read! state)))))

(defn- voice-button
  "Turns the voice on or off. A voice the browser refused to play (autoplay policy) shows off: the button, as any touch
  of the visitor, plays it."
  [state tr]
  (let [{:keys [voice-blocked?]
         :as state-value}
        @state
        voice? (and (:voice? state-value) (not voice-blocked?))
        label (tr (if voice? :voice-on :voice-off))
        phone? (phone? state-value)]
    (when (exists? js/Audio)
      ;; Read when clicked, not when drawn: the state may have changed since
      [:button {:data-mc-voice true
                :on-click #(let [{:keys [voice? voice-blocked?]} @state]
                             (cond
                               voice-blocked? (unblock-voice! state)
                               voice? (do (swap! state assoc :voice? false) (silence!))
                               :else (swap! state assoc :voice? true)))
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
       (str (if voice? "🔊" "🔈") (when-not phone? (str " " label)))])))

(defn- face
  "A face drawn with a line of `stroke`: a child, a pupil with a pencil, or a graduate with the cap of the American
  universities."
  [level stroke]
  (let [line {:fill "none"
              :stroke stroke
              :stroke-width 1.6
              :stroke-linecap "round"
              :stroke-linejoin "round"}]
    (into
     [:svg {:view-box "0 0 32 32"
            :width 30
            :height 30
            :aria-hidden true}]
     (case level
       :discovery [[:circle
                    (merge line
                           {:cx 16
                            :cy 18
                            :r 10})]
                   [:path (merge line {:d "M13 8 C12 4 17 3 17 6"})]
                   [:circle {:cx 12.5
                             :cy 17
                             :r 1.6
                             :fill stroke}]
                   [:circle {:cx 19.5
                             :cy 17
                             :r 1.6
                             :fill stroke}]
                   [:path (merge line {:d "M12 22 Q16 26 20 22"})]]
       :school [[:circle
                 (merge line
                        {:cx 15
                         :cy 17
                         :r 10})]
                [:path (merge line {:d "M7 13 Q15 4 23 13"})]
                [:circle {:cx 11.5
                          :cy 16.5
                          :r 1.2
                          :fill stroke}]
                [:circle {:cx 18.5
                          :cy 16.5
                          :r 1.2
                          :fill stroke}]
                [:path (merge line {:d "M12 22 L18 22"})]
                [:path (merge line {:d "M25 30 L31 18 L29.5 17 L23.5 29 Z"})]]
       :expert [[:circle
                 (merge line
                        {:cx 16
                         :cy 20
                         :r 9})]
                [:path {:d "M3 9 L16 4 L29 9 L16 14 Z"
                        :fill stroke}]
                [:path (merge line {:d "M9 11.5 L9 15 Q16 18 23 15 L23 11.5"})]
                [:path (merge line {:d "M27 9.5 L27 16"})]
                [:circle {:cx 12.5
                          :cy 20
                          :r 1.2
                          :fill stroke}]
                [:circle {:cx 19.5
                          :cy 20
                          :r 1.2
                          :fill stroke}]
                [:path (merge line {:d "M13 24.5 Q16 26.5 19 24.5"})]]))))

(defn- level-picker
  "The three levels of reading, each shown by a face and a word; the chosen one in the accent color."
  [state tr]
  (let [chosen (:level @state)]
    [:div {:role "group"
           :aria-label (tr :level)
           :title (tr :level)
           :style {:display "flex"
                   :gap "0.3rem"}}
     (for [l (:levels story)
           :let [on? (= l chosen)
                 c (color (if on? :accent :muted))]]
       ^{:key l}
       [:button {:on-click #(do (silence!) (swap! state assoc :level l :levels? false))
                 :aria-pressed on?
                 :style {:display "flex"
                         :flex-direction "column"
                         :align-items "center"
                         :gap "0.1rem"
                         :padding "0.25rem 0.45rem"
                         :border-radius "8px"
                         :border (str "1px solid " (if on? (color :accent) "transparent"))
                         :background (if on? (color :accent-soft) "transparent")
                         :color c
                         :font-size "0.72rem"
                         :font-weight (if on? 700 400)
                         :cursor (if on? "default" "pointer")}}
        [face l c]
        (tr l)])]))

(defn- minutes
  "How long the story lasts at the `level` of reading and at the pace chosen, in minutes."
  [{:keys [lang]
    :as state-value}
   level]
  (max 1 (js/Math.round (/ (sim-story/duration story level lang) 60 (pace state-value)))))

(defn- answer-level!
  "The visitor has chosen the `level` of reading asked at the start: the story plays."
  [state level]
  (swap! state assoc :level level :ask-level? false)
  (play! state))

(defn- level-question
  "Asks the level of reading before the story starts (#79), in the modal dialog of the browser: the page behind is out of
  reach and the keyboard stays in the dialog. The default level is chosen at first, and kept when the visitor leaves the
  dialog with Escape."
  [_state _tr]
  (let [dialog (atom nil)
        chosen (r/atom (:default-level story))]
    (r/create-class
     {:display-name "level-question"
      :component-did-mount #(.showModal @dialog)
      ;; Gives the focus back to the page
      :component-will-unmount #(some-> @dialog
                                       .close)
      :reagent-render
      (fn [state tr] [:dialog {:ref #(when % (reset! dialog %))
                               :aria-labelledby "mc-level-question"
                               ;; Closed by the state, not by the browser
                               :on-cancel (fn [e]
                                            (.preventDefault e)
                                            (answer-level! state (:default-level story)))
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
                                       ;; The backdrop can't have an inline style
                                       :box-shadow "0 0 0 100vmax rgba(20, 30, 40, 0.55)"}}
                      [:h2 {:id "mc-level-question"
                            :style {:margin "0 0 0.4rem"
                                    :font-size "1.4rem"
                                    :color (color :text)}}
                       (tr :ask-level)]
                      [:p {:style {:margin "0 0 1rem"
                                   :color (color :muted)}}
                       (tr :lasts)
                       " " (minutes @state @chosen)
                       " minutes. " (tr :ask-level-help)]
                      [:form {:on-submit (fn [e] (.preventDefault e) (answer-level! state @chosen))}
                       [:div {:role "radiogroup"
                              :aria-labelledby "mc-level-question"
                              :style {:display "flex"
                                      :flex-direction "column"
                                      :gap "0.5rem"}}
                        (doall
                         (for [l (:levels story)
                               :let [on? (= l @chosen)]]
                           ^{:key l}
                           [:label {:style {:display "flex"
                                            :align-items "center"
                                            :gap "0.8rem"
                                            :padding "0.6rem 0.8rem"
                                            :border-radius "8px"
                                            :border (str "1px solid "
                                                         (color (if on? :accent :line)))
                                            :background (color (if on? :accent-soft :card))
                                            :cursor "pointer"}}
                            [:input {:type "radio"
                                     :name "mc-level"
                                     :value (name l)
                                     :checked on?
                                     :auto-focus on?
                                     :on-change #(reset! chosen l)
                                     :style {:accent-color (color :accent)}}]
                            [face l (color (if on? :accent :muted))]
                            [:span
                             [:strong (tr l)]
                             [:br]
                             [:span {:style {:color (color (if on? :text :muted))
                                             :font-size "0.9rem"}}
                              (tr (keyword (str (name l) "-help")))]]]))]
                       [:button {:type "submit"
                                 :style {:display "block"
                                         :margin "1.2rem 0 0 auto"
                                         :padding "0.6rem 1rem"
                                         :border-radius "8px"
                                         :border (str "1px solid " (color :accent))
                                         :background (color :accent)
                                         :color (color :on-accent)
                                         :font-size "1rem"
                                         :font-weight 600
                                         :cursor "pointer"}}
                        (tr :start)]]])})))

(defn- level-toggle
  "On a phone, the level of reading chosen, by its face alone: a touch shows the three levels to choose another one."
  [state tr]
  (let [l (:level @state)
        label (str (tr :level) " : " (tr l))]
    [:button {:on-click #(swap! state assoc :levels? true)
              :aria-label label
              :aria-expanded false
              :title label
              :style {:display "flex"
                      :align-items "center"
                      :gap "0.15rem"
                      :padding "0.2rem 0.35rem"
                      :border-radius "8px"
                      :border (str "1px solid " (color :accent))
                      :background (color :accent-soft)
                      :color (color :accent)
                      :cursor "pointer"}}
     [face l (color :accent)]
     [:span {:style {:font-size "0.7rem"}}
      "▾"]]))

(defn- tutorial-tag
  "The mark of a scene telling how to use the demonstrator."
  [tr]
  [:div {:style {:display "inline-block"
                 :margin-bottom "0.3rem"
                 :padding "0.1rem 0.5rem"
                 :border-radius "999px"
                 :background (color :soft)
                 :border (str "1px solid " (color :line))
                 :color (color :muted)
                 :font-size "0.75rem"
                 :font-weight 600}}
   (str "ⓘ " (tr :tutorial))])

(defn- story-box
  "The scene shown: its title and text, and the button of the voice. The control bar shows its number and moves from
  scene to scene."
  [state lang tr]
  (let [{i :scene
         :keys [level levels?]
         :as state-value}
        @state
        {:keys [title tutorial?]} (scene state-value)
        phone? (phone? state-value)]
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
        (when (and tutorial? (not levels?)) [tutorial-tag tr])
        [:div {:style {:display "flex"
                       :align-items "center"
                       :gap "0.4rem"
                       :margin-left "auto"}}
         (if levels?
           [:div {:id "mc-levels"
                  :style {:display "flex"
                          :align-items "center"}}
            [level-picker state tr]
            [:button {:on-click #(swap! state assoc :levels? false)
                      :aria-label (tr :close)
                      :title (tr :close)
                      :style {:align-self "stretch"
                              :padding "0 0.3rem"
                              :background "none"
                              :border "none"
                              :color (color :muted)
                              :cursor "pointer"}}
             "▴"]]
           [level-toggle state tr])
         [voice-button state tr]]]
       [:div {:style {:display "flex"
                      :flex-wrap "wrap"
                      :justify-content "space-between"
                      :align-items "center"
                      :gap "0.8rem"
                      :margin-bottom "0.8rem"}}
        [level-picker state tr]
        [voice-button state tr]])
     [:div {:style {:display "flex"
                    :align-items "flex-start"
                    :justify-content "space-between"
                    :gap "0.8rem"}}
      [:h2 {:style {:font-size "1.7rem"
                    :margin "0 0 0.8rem"
                    :color (color :text)}}
       (when (and tutorial? (not phone?)) [:<> [tutorial-tag tr] [:br]])
       (title lang)]]
     [:p {:style {:font-size "1.2rem"
                  :line-height 1.65
                  :color (color :text)
                  :margin 0}}
      [rich-text (sim-story/text story i level lang)]]]))

(defn- whole-story
  "The whole story, on the full height of a wide screen: every scene with its title and text, the scene shown
  highlighted and kept in sight, the others muted; a click on a scene goes to it. The bar of the levels and of the voice
  stays: hiding it when the story or the page went down made the text shake."
  [state _lang _tr]
  (let [scroller (atom nil)
        bring-into-sight! (fn [smooth?]
                            (when-let [box @scroller]
                              (when-let [el (.querySelector box (str "#mc-scene-" (:scene @state)))]
                                (.scrollTo box
                                           #js {:top (+ (.-scrollTop box)
                                                        (- (.-top (.getBoundingClientRect el))
                                                           (.-top (.getBoundingClientRect box)))
                                                        -24)
                                                :behavior (if smooth? "smooth" "auto")}))))]
    (r/create-class
     {:display-name "whole-story"
      :component-did-mount #(js/setTimeout (fn [] (bring-into-sight! false)) 300)
      :component-did-update (fn [_ [_ _ _ _ old-scene]]
                              (when (not= old-scene (:scene @state)) (bring-into-sight! true)))
      :reagent-render
      (fn [state lang tr _]
        (let [state-value @state
              i (:scene state-value)]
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
            (for [j (range (count scenes))
                  :when (= j (shown-scene state-value j 1))
                  :let [{:keys [title tutorial?]} (scenes j)
                        current? (= i j)]]
              ^{:key j}
              [:section {:id (str "mc-scene-" j)
                         :on-click #(when-not current? (go-to-scene! state j))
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
                             :transition "font-size 0.4s"}}
                (when tutorial? [:<> [tutorial-tag tr] [:br]])
                (title lang)]
               [:p {:style {:font-size (if current? "1.15rem" "0.95rem")
                            :line-height 1.6
                            :color (color :text)
                            :margin 0}}
                [rich-text (sim-story/text story j (:level state-value) lang)]]])]]))})))

(defn- layout
  "The screen for its width: three columns on a wide screen; on a medium one, two columns, the story with the chart
  under it beside the drawing, the table and the estimation, so no side stays empty; on a narrow one, the story above
  the views. The estimation is always under the table, whose totals it uses. Every view keeps its place from the
  start."
  [width print? story whole drawing counter table chart]
  (let [column {:display "flex"
                :flex-direction "column"
                :gap "1rem"
                :min-width 0}
        row {:display "flex"
             :gap "1rem"
             :align-items "flex-start"}
        sticky {:position "sticky"
                :top "1rem"}]
    (cond
      (and (not print?) (>= width 1300)) [:div {:style row}
                                          [:div {:style (assoc column :flex "1 1 0")}
                                           drawing
                                           chart]
                                          [:div {:style (assoc column :flex "1 1 0")}
                                           table
                                           counter]
                                          [:div {:style (merge sticky {:flex "0 0 420px"})}
                                           whole]]
      (and (not print?) (>= width 800)) [:div {:style row}
                                         [:div {:style (assoc column :flex "0 0 380px")}
                                          story
                                          chart]
                                         [:div {:style (assoc column :flex "1 1 0")}
                                          drawing
                                          table
                                          counter]]
      :else [:div {:style column}
             story
             drawing
             table
             counter
             chart])))

(def ^:private storage-key
  "Where the browser keeps the state of the demonstrator."
  "auto-sim.demo.montecarlo")

(defn- saved
  "What `state-value` keeps between visits: the scene and the draws reached, the voice, the pace, the settings shown,
  the level of reading once it is chosen, not under `:level`, where the default one was kept before it was asked (#79).
  The language is the page's."
  [{:keys [scene pilot voice? pace settings? level ask-level? tutorial?]}]
  (cond-> {:scene scene
           :n (n-shown pilot)
           :voice? voice?
           :pace pace
           :settings? settings?
           :tutorial? tutorial?}
    (not ask-level?) (assoc :chosen-level level)))

(defn- save!
  [state-value]
  (try (.setItem js/localStorage storage-key (pr-str (saved state-value))) (catch :default _ nil)))

(defn- restore!
  "Brings back the state kept by the browser, if any; a scene or a level given in the address (`?scene=6&level=expert`)
  wins over it. Without any level, it is to be asked."
  [state]
  (let [kept (try (some-> (.getItem js/localStorage storage-key)
                          reader/read-string)
                  (catch :default _ nil))
        asked (some-> (js/URLSearchParams. js/window.location.search)
                      (.get "scene")
                      js/parseInt)]
    (when (map? kept)
      (swap! state merge (select-keys kept [:voice? :settings? :tutorial?]))
      (when (some #{(:pace kept)} paces) (swap! state assoc :pace (:pace kept)))
      (when (int? (:scene kept)) (show! state (:scene kept) (or (:n kept) 0))))
    (if-let [level (some (set (:levels story))
                         [(some-> (js/URLSearchParams. js/window.location.search)
                                  (.get "level")
                                  keyword)
                          (:chosen-level kept)])]
      (swap! state assoc :level level)
      (swap! state assoc :ask-level? true))
    (when (and asked (<= 1 asked (count scenes)))
      (show! state (dec asked) (first (:draws (scenes (dec asked))))))))

(defn montecarlo
  "The demonstrator. At start, once the level of reading is known, the story plays by itself: first the text alone, then the screen appears part by part."
  [lang]
  (let [state (r/atom {:pilot (sim-pilot/start (mc/model))
                       :scene 0
                       :level (:default-level story)
                       :tutorial? true
                       :phase :start
                       :lang (if (#{"en" :en} lang) :en :fr)
                       :pace 1
                       :voice? true
                       :width js/window.innerWidth
                       :height js/window.innerHeight
                       :playing? false})
        on-resize #(swap! state assoc :width js/window.innerWidth :height js/window.innerHeight)
        ;; The page is laid out for print before the browser prints it: rendered at once, in React's flushSync.
        printing (fn [print?]
                   (fn [] (react-dom/flushSync #(do (swap! state assoc :print? print?) (r/flush)))))
        on-before-print (printing true)
        on-after-print (printing false)
        on-scroll #(reset! user-scrolled-at (js/Date.now))
        ;; The first touch of the visitor lets the browser play a sound: the voice it refused starts then. The voice
        ;; button handles its own clicks.
        on-gesture (fn [e]
                     (let [t (.-target e)]
                       (when-not (and (instance? js/Element t) (.closest t "[data-mc-voice]"))
                         (unblock-voice! state))))
        gesture-events ["pointerup" "keydown"]]
    (r/create-class
     {:display-name "montecarlo"
      :component-did-mount
      (fn []
        (js/window.addEventListener "resize" on-resize)
        (js/window.addEventListener "beforeprint" on-before-print)
        (js/window.addEventListener "afterprint" on-after-print)
        (js/window.addEventListener "wheel" on-scroll)
        (js/window.addEventListener "touchmove" on-scroll)
        (doseq [e gesture-events] (js/window.addEventListener e on-gesture true))
        (restore! state)
        (add-watch state
                   ::save
                   (fn [_ _ old new] (when (not= (saved old) (saved new)) (save! new))))
        (save! @state)
        (when-not (:ask-level? @state) (play! state)))
      :component-will-unmount (fn []
                                (js/window.removeEventListener "resize" on-resize)
                                (js/window.removeEventListener "beforeprint" on-before-print)
                                (js/window.removeEventListener "afterprint" on-after-print)
                                (js/window.removeEventListener "wheel" on-scroll)
                                (js/window.removeEventListener "touchmove" on-scroll)
                                (doseq [e gesture-events]
                                  (js/window.removeEventListener e on-gesture true))
                                (remove-watch state ::save)
                                (stop-timer! state))
      :reagent-render
      (fn [_]
        (let [{:keys [pilot lang height print?]
               i :scene
               :as state-value}
              @state
              width (if print? 700 (:width state-value))
              menu? (or (:menu? state-value)
                        (and (contains? (:focus (scene state-value)) :controls)
                             (not= i (:menu-closed state-value))))
              tr #(get-in dic [% lang])
              {:keys [points greens]} (draws-of (sim-pilot/current pilot))
              rows (if (>= width 1300) (max 5 (min 40 (js/Math.floor (/ (- height 510) 30.5)))) 10)
              focus (if print? :print (:focus (scene state-value)))
              narrow? (and (< width 800) (not print?))
              seen (fn [revealed? k label]
                     (cond
                       (not revealed?) (if narrow? :gone :ghost)
                       (and narrow?
                            (set? focus)
                            (seq focus)
                            (not (contains? focus k))
                            (not (contains? (get-in state-value [:unfolded i]) k)))
                       {:folded label
                        :on-unfold #(swap! state update-in [:unfolded i] (fnil conj #{}) k)}
                       :else :shown))
              shown (sim-story/revealed story i)]
          [:div {:on-click-capture #(let [target (.. % -target)]
                                      (when (and menu?
                                                 (or (not (.closest target "#mc-controls"))
                                                     (.closest target "#mc-controls button")))
                                        (swap! state assoc :menu? false :menu-closed i))
                                      (when (and (:levels? state-value)
                                                 (not (.closest target "#mc-levels")))
                                        (swap! state assoc :levels? false)))
                 :style {:font-family "ui-sans-serif, system-ui, sans-serif"
                         :color (color :text)
                         :display "flex"
                         :flex-direction "column"
                         :gap "1rem"}}
           (when (and (:ask-level? state-value) (not print?)) [level-question state tr])
           ;; No title: the host page gives the titles. The page chooses the language (`data-lang`): the buttons
           ;; only help to check both in the dev build, never in the release bundle of the webjar.
           (when ^boolean goog.DEBUG
             [:div {:style {:display "flex"
                            :justify-content "flex-end"}}
              [:div
               (for [l [:fr :en]]
                 ^{:key l}
                 [:button {:disabled (= l lang)
                           :on-click #(do (silence!) (swap! state assoc :lang l))
                           :style {:padding "0.3rem 0.7rem"
                                   :margin-left "0.3rem"
                                   :border-radius "6px"
                                   :border (str "1px solid " (color :accent))
                                   :background (if (= l lang) (color :accent) (color :card))
                                   :color (if (= l lang) (color :on-accent) (color :accent))
                                   :cursor (if (= l lang) "default" "pointer")}}
                  (str/upper-case (name l))])]])
           (cond
             print? nil
             (not (phone? state-value)) [control-bar state tr]
             menu? [:div {:id "mc-controls"}
                    [control-bar state tr]]
             :else (let [at-end? (and (= i (dec (count scenes))) (>= (n-shown pilot) mc/n-max))]
                     [:div {:style {:display "flex"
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
                        (inc i)
                        (str " / " (count scenes))]]
                      (if (:playing? state-value)
                        [button :pause tr false #(pause! state) true]
                        [button :play tr at-end? #(play! state) true])]))
           (when (and menu? (phone? state-value) (not print?))
             [:button {:on-click #(swap! state assoc :menu? false :menu-closed i)
                       :aria-expanded true
                       :style {:align-self "flex-end"
                               :margin-top "-0.6rem"
                               :padding "0.2rem 0.8rem"
                               :background "none"
                               :border "none"
                               :color (color :muted)
                               :cursor "pointer"}}
              "▲ "
              (tr :controls)])
           [layout
            width
            print?
            [story-box state lang tr]
            [whole-story state lang tr (:scene state-value)]
            [panel
             focus
             (seen true :drawing (tr :drawing-title))
             :drawing
             nil
             [:div {:style {:max-width "520px"
                            :margin "0 auto"}}
              [drawing state lang points shown (:id (scene state-value))]]]
            [:div {:style (when (>= width 1300)
                            {:position "sticky"
                             :bottom "1rem"
                             :z-index 1})}
             [panel
              focus
              (seen (:counter shown) :counter (tr :counter-title))
              :counter
              nil
              [counter lang tr greens]]]
            [panel
             focus
             (seen (:table shown) :table (tr :last-draws))
             :table
             (tr :last-draws)
             [last-draws state lang tr points greens rows]]
            [panel
             focus
             (seen (:chart shown) :chart (tr :chart))
             :chart
             (tr :chart)
             [convergence-chart lang tr greens (:band shown)]]]
           [:footer {:style {:font-size "0.75rem"
                             :color (color :muted)
                             :border-top (str "1px solid " (color :line))
                             :padding-top "0.6rem"}}
            (tr :voice-credit)]]))})))

(defonce ^:private root (atom nil))

(defn ^:export init
  "Fills the element of id `demo-montecarlo` with the demonstrator, from its start."
  []
  (when-let [el (js/document.getElementById "demo-montecarlo")]
    (some-> @root
            .unmount)
    (reset! root (rdc/create-root el))
    (rdc/render @root [montecarlo (.. el -dataset -lang)])))

(defn ^:dev/after-load reload
  "In development, after the code is reloaded: the demonstrator starts again with the new code, its model and seed
  included, rather than keeping the simulation drawn by the previous code."
  []
  (init))

(ns auto-sim.ui.story-screen.reader
  "Reads a story in the browser (#75): the timer, the voice and the scrolling around the pure player
  `auto-sim.story-player`.

  Every function takes `state`, an atom holding the state of the player, plus `:voice-dir`, where the recorded voice is
  served, `:audio`, an atom of `nil` where the voice being played is kept, and `:on-scene`, optional, called with the state when the play or the visitor comes to a scene.

  One timer and one voice at most: each action stops the previous ones. Moving in the story keeps it playing if it
  plays, paused if it is paused (#79)."
  (:require
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.story                 :as sim-story]
   [auto-sim.story-player          :as sim-player]
   [auto-sim.ui.story-screen.voice :as sim-voice]))

(def ^:private chunk-draws
  "Beyond these draws, a jump is far: the views appear at once, without fading in."
  20000)

(def ^:private frame-budget-ms
  "The time the draws computed in one frame may take when going far: the page shows the ones already computed between
  two frames, so it never freezes, and a jump to the end plays the convergence fast, as fast as the device allows."
  30)

(defn- timed!
  "Updates `state` by `(f state-value)`, measuring the draws it makes and the time they take: what a draw costs on this
  device (`auto-sim.story-player/draw-cost`). Returns the value of `f`."
  [state f]
  (let [n (sim-player/n-shown @state)
        started (js/performance.now)
        [state-value :as result] (f @state)
        k (- (sim-player/n-shown state-value) n)]
    (reset! state (cond-> state-value
                    (pos? k) (sim-player/draw-cost k (- (js/performance.now) started))))
    result))

(def ^:private resume-ms
  "The time a move leaves before the story goes on: moves made in a row (slider dragged, button pressed several times)
  do not start to read each scene they go through."
  300)

(defn- clear-timer!
  [state]
  (some-> (:timer @state)
          js/clearTimeout)
  (swap! state assoc :timer nil))

(defn stop!
  "Pauses the story: no timer, no voice. Going back to it reads its scene again."
  [state]
  (clear-timer! state)
  (sim-voice/silence! (:audio @state))
  (swap! state assoc :playing? false :reading nil))

(defn open-start!
  "Opens the page before the story: the story is paused, its place kept."
  [state]
  (stop! state)
  (swap! state assoc :start? true))

(declare tick!)

(defn- after!
  [state ms]
  (clear-timer! state)
  (swap! state assoc :timer (js/setTimeout #(tick! state) ms)))

(defn- speak!
  [state]
  (let [{:keys [story voice-dir level lang voice?]
         i :scene
         :as state-value}
        @state
        reading (js-obj)
        started (js/Date.now)
        ;; The answers of a reading interrupted since are left
        current? #(identical? reading (:reading @state))]
    (when voice?
      (swap! state assoc :reading reading)
      (sim-voice/speak!
       (:audio state-value)
       {:url (str voice-dir (sim-story/voice-file story level lang i))
        :text (sim-story/spoken story i level lang)
        :lang lang
        :rate (sim-player/pace state-value)
        :on-duration #(when (current?) (swap! state sim-player/voice-length started %))
        :on-end #(when (current?) (swap! state assoc :heard? true))
        :on-refused
        #(when (current?) (swap! state assoc :voice-refused? true) (open-start! state))}))))

(defn- come-to-scene! [state] (when-let [on-scene (:on-scene @state)] (on-scene @state)))

(defn- tick!
  [state]
  (let [[_ {:keys [wait read scene end]}] (timed! state #(sim-player/tick % (js/Date.now)))]
    (cond
      wait (after! state wait)
      read (do (speak! state) (tick! state))
      scene (do (come-to-scene! state) (tick! state))
      end (stop! state))))

(defn play!
  "Plays the story from where it is."
  [state]
  (stop! state)
  (swap! state sim-player/play)
  (tick! state))

(defn- advance!
  "Shows the snapshot at `iteration`, computed by chunks of [[frame-budget-ms]], one per frame, as many draws as this
  device makes in that time; a new call stops the previous one. While a far jump is computed, and a moment after, `:jumping?` tells the views to appear without fading in: a page
  opened at a far scene is shown as it is, not half faded (and checked so by axe)."
  [state iteration]
  (let [token (js-obj)
        going? #(identical? token (:going @state))
        shown #(inc (sim-player/n-shown @state))]
    (swap! state assoc
      :going token
      :advancing? true
      :jumping? (or (:jumping? @state) (> (- iteration (shown)) chunk-draws)))
    ((fn step []
       (when (going?)
         (let [n (shown)
               {:keys [draw-ms]} @state
               chunk (if draw-ms (max 100 (long (/ frame-budget-ms draw-ms))) 1000)
               next-iteration (if (> iteration n) (min iteration (+ n chunk)) iteration)]
           (timed! state #(vector (update % :pilot sim-pilot/advance-to-iteration next-iteration)))
           (if (< next-iteration iteration)
             (js/requestAnimationFrame step)
             (do (swap! state assoc :advancing? false)
                 (js/setTimeout #(when (going?) (swap! state assoc :jumping? false)) 100)))))))))

(defn show!
  "Shows `place`, see `auto-sim.story-player/place`, without playing nor stopping anything."
  [state
   {:keys [n]
    :as place}]
  (swap! state sim-player/go-to place)
  (advance! state (inc n)))

(defn go!
  "Moves to the place given by `(to state-value)`, e.g. `auto-sim.story-player/forward`. A story playing goes on from
  there, its scene read from the start; a story paused stays paused."
  [state to]
  (let [{:keys [playing?]
         :as state-value}
        @state]
    (stop! state)
    (swap! state assoc :start? false)
    (show! state (to state-value))
    (when playing? (swap! state assoc :playing? true) (after! state resume-ms))))

(defn go-to-scene!
  "Moves to the start of the scene `i`, and brings it into sight."
  [state i]
  (go! state #(sim-player/start-of % i))
  (come-to-scene! state))

(defn tell-scene!
  "Moves to the start of the scene `i` and tells it, even if the story was paused or waiting for the visitor."
  [state i]
  (swap! state assoc :playing? true)
  (go-to-scene! state i))

(defn mode
  "The state of the mode where the visitor listens, `listening?`: the voice reads the scenes one after the other; else, of
  the one where the visitor reads, and goes from a scene to the next one."
  [listening?]
  {:voice? (boolean listening?)
   :step-by-step? (not listening?)})

(defn start!
  "Leaves the page before the story, for the mode `listening?`: the scene the story is at is told. The click allows the
  voice, if the browser refused it."
  [state listening?]
  (swap! state merge
    (mode listening?)
    {:start? false
     :chosen? true
     :voice-refused? false})
  (if (sim-player/told? @state) (tell-scene! state (:scene @state)) (play! state)))

(defn go-on!
  "Plays the story: the next scene when the one shown is told, else the one shown."
  [state]
  (let [{:keys [start?]
         :as state-value}
        @state
        next-scene (sim-player/next-scene state-value)]
    (cond
      start? (start! state (:voice? state-value))
      (and (sim-player/told? state-value) next-scene) (tell-scene! state next-scene)
      :else (play! state))))

(defn toggle-mode!
  "From listening to reading: the voice stops, the scene goes on. From reading to listening: the scene is read aloud from
  its start, even if the story was paused or waiting for the visitor."
  [state]
  (if (:voice? @state)
    (do (swap! state merge (mode false)) (sim-voice/silence! (:audio @state)))
    (do (swap! state merge (mode true)) (tell-scene! state (:scene @state)))))

(defn set-pace!
  [state pace]
  (swap! state assoc :pace pace)
  (sim-voice/set-rate! (:audio @state) pace))

(defn set-text!
  "Changes the text told, a map of `:level` or `:lang`: a story playing reads its scene again in this one."
  [state text]
  (let [{:keys [playing?]} @state]
    (stop! state)
    (swap! state merge text)
    (when playing? (play! state))))

(defn dispose!
  "Stops everything, the far jump being computed included: the screen goes away."
  [state]
  (stop! state)
  (swap! state assoc :going nil))

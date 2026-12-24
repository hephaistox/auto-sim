(ns auto-sim.story-player
  "Plays a story (`auto-sim.story`) over a simulation (`auto-sim.engine.pilot`): pure functions (#75).

  No atom, no timer, no voice, no clock: [[tick]] takes the date and returns what the interface has to do next.

  The state is a map:

  * `:story`, and `:pilot`, the pilot of its simulation; a draw is an event of the simulation;
  * `:scene`, the index of the scene shown;
  * `:phase`, where the play of the scene is: `:start`, `:drawn` (its first point is drawn, time to look at what it
    reveals), `:looked` (to be read), `:read` (being read) and `:pause` (read, the silence before the next one);
  * `:step-by-step?`, the play stops at the end of each scene, until the visitor asks for the next one;
  * `:playing?`; `:pace`, 1 by default, the story told faster or slower;
  * `:level` and `:lang`, the text told; `:tutorial?`, whether the tutorial scenes are shown;
  * `:voice?`, whether the scenes are read aloud; `:heard?`, the voice ended; `:voice-blocked?`, the browser refused to
    play it;
  * `:ask-level?`, the level of reading is still to be chosen;
  * `:read-end`, the date, in milliseconds, at which the scene is expected to be read;
  * `:after?`, for a scene `:draws-after`, its reading is over;
  * `:advancing?`, a far jump is being computed: the play waits for it;
  * `:draw-ms`, what a draw costs on this device, in milliseconds, as measured by the interface: the draws of a tick
    are kept within [[draw-budget-ms]], so a slow device draws behind the reading rather than freezing.

  Played, a scene leaves `:look` seconds to look at what it reveals, then is read, aloud or in the time to read it: its
  draws are played during this reading, to end with it, or, for a scene `:draws-after` some seconds, in these seconds
  after the reading; a scene `:draw-first?` makes its first draw before all of this."
  (:require
   [auto-sim              :as-alias sim]
   [auto-sim.engine.pilot :as sim-pilot]
   [auto-sim.story        :as sim-story]
   [clojure.string        :as str]))

(def pause-ms
  "The silence between the reading of a scene and the next one."
  (int (* 1000 sim-story/pause-seconds)))

(def scene-steps "Steps of the slider in each scene: every scene takes the same length." 1000)

(def draw-budget-ms
  "The time the draws of a tick may take: the rest of the interval is left to the page, to show them and to stay
  responsive."
  12)

(def behind-wait-ms
  "The wait between two ticks whose draws are behind the reading: time enough for the page to show them and to answer
  the visitor."
  10)

(def voice-patience-ms
  "How long after its expected end a voice which does not tell its end is waited for, before going on without it."
  8000)

(defn pace "The pace of the story, 1 by default." [state] (or (:pace state) 1))

(defn n-shown
  "The number of draws shown."
  [state]
  (dec (::sim/iteration (sim-pilot/current (:pilot state)))))

(defn nb-scenes "The number of scenes of the story." [state] (sim-story/scene-count (:story state)))

(defn scene
  "The scene shown, or the scene `i`."
  ([state] (scene state (:scene state)))
  ([state i] (sim-story/scene (:story state) i)))

(defn- round "The integer nearest to the positive number `x`." [x] (long (+ 0.5 x)))

(defn draws
  "The draws `[from to]` the visitor may see in the scene `i`: a scene `:draw-first?` is never shown before its first
  draw, which it is about, so a visitor coming to it, by a click, the slider or the arrows, sees its point."
  [state i]
  (let [{[from to] :draws
         :keys [draw-first?]}
        (scene state i)]
    [(if (and draw-first? (< from to)) (inc from) from) to]))

;; ********************************************************************************
;; Where the story is
;; ********************************************************************************

(defn shown-scene
  "The scene `i` if the visitor sees it, else the nearest one seen in the direction `dir` (1 or -1), else the nearest
  one seen in the other direction: the tutorial scenes may be left out."
  [{:keys [tutorial?]
    :as state}
   i
   dir]
  (let [seen? #(or tutorial? (not (:tutorial? (scene state %))))
        in? #(< -1 % (nb-scenes state))
        from-i (fn [d] (first (filter seen? (take-while in? (iterate #(+ % d) i)))))]
    (or (from-i dir) (from-i (- dir)) i)))

(defn seen-scenes
  "The indexes of the scenes the visitor sees, in order."
  [state]
  (filterv #(= % (shown-scene state % 1)) (range (nb-scenes state))))

(defn next-scene
  "The index of the next scene the visitor sees, `nil` at the last one."
  [{i :scene
    :as state}]
  (first (filter #(> % i) (seen-scenes state))))

(defn previous-scene
  "The index of the previous scene the visitor sees, `nil` at the first one."
  [{i :scene
    :as state}]
  (last (filter #(< % i) (seen-scenes state))))

(defn told?
  "True when the scene shown is told, and the story waits for the visitor to go on."
  [{:keys [phase playing?]}]
  (and (= :pause phase) (not playing?)))

(defn at-start?
  "True at the very start of the story."
  [state]
  (and (zero? (:scene state)) (zero? (n-shown state))))

(defn at-end?
  "True when the last scene is shown with all its draws."
  [state]
  (and (= (:scene state) (dec (nb-scenes state)))
       (>= (n-shown state) (second (:draws (scene state))))))

(defn ended?
  "True when the story is told: its last scene is read."
  [state]
  (and (at-end? state) (= :pause (:phase state))))

(defn position
  "The position of the slider."
  [{i :scene
    :as state}]
  (let [[from to] (draws state i)
        n (n-shown state)]
    (+ (* i scene-steps) (if (= from to) 0 (round (/ (* scene-steps (- n from)) (- to from)))))))

;; ********************************************************************************
;; Places to go: a map of the `:scene`, its number `:n` of draws, and `:dir`, the direction of the move
;; ********************************************************************************

(defn place
  "The place of the scene `i` with `n` draws, kept among the scenes seen and the draws of the scene."
  ([state i n] (place state i n 1))
  ([state i n dir]
   (let [i (shown-scene state (max 0 (min (dec (nb-scenes state)) i)) dir)
         [from to] (draws state i)]
     {:scene i
      :n (max from (min to n))})))

(defn start-of
  "The place of the start of the scene `i`: with its first point for a scene `:draw-first?`."
  [state i]
  (place state i 0))

(defn end
  "The place of the end of the story."
  [state]
  (place state (dec (nb-scenes state)) (second (:draws (peek (:scenes (:story state)))))))

(defn forward
  "The place one step forward: one more draw, else the next scene."
  [{i :scene
    :as state}]
  (let [n (n-shown state)]
    (if (< n (second (:draws (scene state)))) (place state i (inc n)) (place state (inc i) n))))

(defn backward
  "The place one step backward: one draw less, else the previous scene."
  [{i :scene
    :as state}]
  (let [n (n-shown state)]
    (if (> n (first (draws state i))) (place state i (dec n)) (place state (dec i) n -1))))

(defn at-position
  "The place at the position `v` of the slider."
  [state v]
  (let [i (min (dec (nb-scenes state)) (quot v scene-steps))
        [from to] (draws state i)]
    (place state i (+ from (round (/ (* (- to from) (- v (* i scene-steps))) scene-steps))))))

(defn go-to
  "Shows the scene of `place`; its draws are left to the caller, which may compute them step by step. The scene is read
  again when played."
  [state
   {i :scene
    :keys [n]}]
  (assoc state :scene i :phase (if (> n (first (draws state i))) :looked :start)))

;; ********************************************************************************
;; Play
;; ********************************************************************************

(defn question
  "What the story waits for before going on, `nil` when nothing: `:level`, the level of reading is to be chosen, or
  `:voice`, the browser refused to play the voice, the visitor allows it or goes on without it. One at a time."
  [{:keys [ask-level? voice? voice-blocked? playing?]}]
  (cond
    ask-level? :level
    (and playing? voice? voice-blocked?) :voice))

(defn play
  "The story played from where it is; a scene whose reading was interrupted is read again from its start."
  [state]
  (cond-> (assoc state :playing? true)
    (= :read (:phase state)) (assoc :phase :looked)))

(defn reading-ms
  "Time to read and understand `text`: 2.5 words a second, plus 2 seconds."
  [text]
  (+ 2000 (* 400 (count (str/split (str/trim text) #"\s+")))))

(defn voice-length
  "The reading started at `started` lasts `seconds` at its normal pace, the length of its recording."
  [state started seconds]
  (assoc state :read-end (+ started (/ (* 1000 seconds) (pace state)))))

(defn- read-scene
  [{:keys [story level lang]
    i :scene
    :as state}
   now]
  (assoc state
         :phase :read
         :heard? false
         :after? false
         :read-end (+ now (/ (reading-ms (sim-story/text story i level lang)) (pace state)))))

(defn draws-in-budget
  "The most draws a tick may make on this device: those of [[draw-budget-ms]], as its `:draw-ms` tells; no limit while
  it is not measured."
  [{:keys [draw-ms]}]
  (if (and draw-ms (pos? draw-ms)) (max 1 (long (/ draw-budget-ms draw-ms))) ##Inf))

(defn draw-cost
  "`state` knowing that `k` draws took `ms` milliseconds: an average weighted toward the last measures. A measure of
  few draws, where the cost of the tick itself weighs, is left out."
  [{:keys [draw-ms]
    :as state}
   k
   ms]
  (if (< k 20)
    state
    (let [measure (/ ms k)]
      (assoc state :draw-ms (if draw-ms (+ (* 0.7 draw-ms) (* 0.3 measure)) measure)))))

(defn- draw
  "Plays the next draws up to `to`, at the speed ending them with the reading: one at a time, or, when they are too fast
  for one at each tick, the draws of 20 milliseconds together, no more than [[draws-in-budget]]: a device too slow for
  this speed draws in the budget at each tick, [[behind-wait-ms]] apart, and goes on drawing after the reading."
  [{:keys [read-end]
    :as state}
   to
   now]
  (let [n (n-shown state)
        speed (/ (* 1000 (- to n)) (max 50 (- read-end now)))
        interval (max 20 (/ 1000 speed))
        wanted (round (/ (* speed interval) 1000))
        k (max 1 (min (draws-in-budget state) wanted))]
    [(update state :pilot sim-pilot/advance-to-iteration (inc (min to (+ k n))))
     {:wait (if (< k wanted) behind-wait-ms interval)}]))

(defn tick
  "One step of the play at the date `now`, in milliseconds. Returns the new state and what to do, a map of one key:

  * `:wait`, the milliseconds before the next tick;
  * `:read`, read the scene aloud, then tick;
  * `:scene`, a new scene is shown: bring it into sight, then tick;
  * `:end`, the story is told, or its scene when the visitor goes on `:step-by-step?`: stop;
  * `:ask`, wait for the answer of the visitor to the [[question]], then play."
  [{:keys [phase voice? heard? read-end after? advancing? step-by-step?]
    :as state}
   now]
  (let [{[_ to] :draws
         :keys [draw-first? look draws-after]}
        (scene state)
        in-pace #(/ % (pace state))
        asked (question state)]
    (cond
      asked [state {:ask asked}]
      advancing? [state {:wait 50}]
      :else (case phase
              :start (if (and draw-first? (< (n-shown state) to))
                       [(-> state
                            (update :pilot sim-pilot/step)
                            (assoc :phase :drawn))
                        {:wait (in-pace 300)}]
                       (recur (assoc state :phase :drawn) now))
              :drawn [(assoc state :phase :looked) {:wait (in-pace (* 1000 (or look 0)))}]
              :looked [(read-scene state now) {:read true}]
              :read (let [read? (or heard?
                                    (and (not voice?) (>= now read-end))
                                    (> now (+ read-end voice-patience-ms)))]
                      (cond
                        (and draws-after (not after?) read?)
                        (recur (assoc state
                                      :after? true
                                      :heard? true
                                      :read-end (+ now (in-pace (* 1000 draws-after))))
                               now)
                        (and draws-after (not after?)) [state {:wait 200}]
                        (< (n-shown state) to) (draw state to now)
                        read? [(assoc state :phase :pause)
                               (if step-by-step? {:end true} {:wait (in-pace pause-ms)})]
                        :else [state {:wait 200}]))
              :pause (let [j (when-not step-by-step? (next-scene state))]
                       (if j
                         [(assoc state :scene j :phase :start) {:scene true}]
                         [state {:end true}]))))))

(ns auto-sim.story-player-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.engine.scheduler      :as sim-engine]
   [auto-sim.story                 :as sim-story]
   [auto-sim.story-player          :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- scene
  [id draws & {:as opts}]
  (merge {:id id
          :title {:en (name id)}
          ;; 5 words: read in 4 seconds
          :text {:en "one two three four five"}
          :draws draws}
         opts))

(def ^:private story
  {:scenes [(scene :intro [0 0])
            (scene :first [0 1] :look 2 :draw-first? true)
            (scene :help [1 1] :tutorial? true)
            (scene :many [1 101])
            (scene :after [101 111] :draws-after 10)]
   :langs [:en]
   :levels [:easy]
   :default-level :easy})

(def ^:private start
  "The story over a simulation of one event per date."
  {:story story
   :pilot (sim-pilot/start (sim-engine/initial-snapshot
                            #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                                   :event-registry
                                   {:tick (fn [event-return event bucket]
                                            (update event-return
                                                    ::sim/future-events
                                                    sim-queue/plan
                                                    (assoc event ::sim/bucket (inc bucket))))}}
                            0
                            {}
                            [#::sim{:type :tick
                                    :bucket 0}]))
   :scene 0
   :phase :start
   :level :easy
   :lang :en
   :tutorial? true})

(defn- at
  "The state showing the scene `i` with `n` draws."
  [i n]
  (-> (sut/go-to start
                 {:scene i
                  :n n})
      (update :pilot sim-pilot/advance-to-iteration (inc n))))

(defn- where [state] [(:scene state) (sut/n-shown state)])

(defn- playing
  "The states and effects of the play of `state` from the date 0, the clock following the waits, to its end or a
  question; at most 5000."
  [state]
  (loop [state state
         now 0
         steps []]
    (let [[state effect] (sut/tick state now)
          steps (conj steps
                      {:now now
                       :state state
                       :effect effect})]
      (if (or (:end effect) (:ask effect) (>= (count steps) 5000))
        steps
        (recur state (+ now (:wait effect 0)) steps)))))

(deftest story-valid-test (is (= [] (sim-story/anomalies story))))

(deftest places-test
  (is (= {:scene 1
          :n 1}
         (sut/forward start)
         (sut/start-of start 1)
         (sut/at-position start 1000))
      "Nothing more to draw: the next scene, shown with the point it draws first")
  (is (= {:scene 1
          :n 1}
         (sut/forward (at 1 0))))
  (is (= {:scene 0
          :n 0}
         (sut/backward start)
         (sut/backward (at 1 0))
         (sut/backward (at 1 1))
         (sut/start-of start -3)))
  (is (= {:scene 3
          :n 50}
         (sut/backward (at 3 51))
         (sut/place start 3 50)))
  (is (= {:scene 4
          :n 111}
         (sut/end start)
         (sut/forward (at 4 111))
         (sut/place start 12 1000))
      "Never after the end")
  (is (= {:scene 3
          :n 1}
         (sut/place start 3 0))
      "Never before the draws of the scene")
  (let [without-tutorial (assoc (at 1 1) :tutorial? false)]
    (is (= 3 (:scene (sut/forward without-tutorial))) "A tutorial left out")
    (is (= 1 (:scene (sut/backward (assoc (at 3 1) :tutorial? false))))
        "In the other direction too")
    (is (= [3 1] (mapv #(sut/shown-scene without-tutorial 2 %) [1 -1])))))

(deftest slider-test
  (is (= [0 1000 1000 2000 3500] (mapv sut/position [start (at 1 0) (at 1 1) (at 2 1) (at 3 51)])))
  (is (= {:scene 3
          :n 51}
         (sut/at-position start 3500)))
  (is (= {:scene 4
          :n 111}
         (sut/at-position start 4999)
         (sut/at-position start 5000)))
  (is (= [true false false] (mapv sut/at-start? [start (at 1 0) (at 1 1)])))
  (is (= [false false true] (mapv sut/at-end? [start (at 4 110) (at 4 111)]))))

(deftest go-to-test
  (is (= [:start :start :start :looked]
         (mapv #(:phase (sut/go-to start %))
               [{:scene 0
                 :n 0}
                (sut/start-of start 1)
                {:scene 3
                 :n 1}
                {:scene 3
                 :n 20}]))
      "In the middle of its draws, a scene has nothing to reveal any more"))

(deftest play-test
  (let [steps (playing (sut/play start))
        scene-at (fn [i] (first (filter #(= i (get-in % [:state :scene])) steps)))]
    (is (= {:end true} (:effect (last steps))))
    (is (sut/ended? (:state (last steps))))
    (is (= [4 111] (where (:state (last steps)))))
    (is (= [0 1 2 3 4] (dedupe (map (comp :scene :state) steps))) "Every scene, in order")
    (is (apply <= (map (comp sut/n-shown :state) steps)) "The draws only go forward")
    (is (= 5 (count (filter (comp :read :effect) steps))) "Each scene is read once")
    (is (= 4 (count (filter (comp :scene :effect) steps))))
    (is (= (+ 4000 sut/pause-ms) (:now (scene-at 1))) "Read, then silent")
    (is (= [1 1]
           (where (:state (first (filter #(= :drawn (get-in % [:state :phase])) (rest steps))))))
        "The point is drawn before the scene is read")
    (is (= 4000
           (- (:now (first (filter #(and (= 3 (get-in % [:state :scene]))
                                         (= 101 (sut/n-shown (:state %))))
                                   steps)))
              (:now (scene-at 3))
              ;; The last draw starts one interval before the end of the reading
              -40))
        "The draws end with the reading"))
  (is (= [0 1 3 4] (dedupe (map (comp :scene :state) (playing (assoc start :tutorial? false)))))
      "Without the tutorials"))

(deftest step-by-step-test
  (let [start (assoc start :step-by-step? true)
        told (assoc (:state (last (playing (sut/play start)))) :playing? false)]
    (is (= [0 0] (where told)) "The play stops at the end of the scene")
    (is (sut/told? told) "waiting for the visitor")
    (is (not (sut/told? (sut/play start))))
    (is (not (sut/told? start)) "Not told yet")
    (is (= [4 111] (where (:state (last (playing (sut/play (assoc told :step-by-step? false)))))))
        "The scenes follow one another again"))
  (is (= [[nil 1] [0 2] [1 3] [3 nil]]
         (mapv #((juxt sut/previous-scene sut/next-scene) (at % 111)) [0 1 2 4])))
  (let [without-tutorial (assoc (at 1 1) :tutorial? false)]
    (is (= [0 1 3 4] (sut/seen-scenes without-tutorial)))
    (is (= 3 (sut/next-scene without-tutorial)) "A tutorial left out")))

(deftest draws-after-test
  (let [steps (playing (sut/play (at 4 101)))
        drawing (filter #(< 101 (sut/n-shown (:state %)) 111) steps)]
    (is (every? #(get-in % [:state :after?]) drawing) "No draw during the reading")
    (is (<= 4000 (:now (first drawing)) (:now (last drawing)) 14200))))

(deftest pace-test
  (let [duration #(:now (last (playing (sut/play (assoc start :pace %)))))]
    (is (< 1.8 (/ (duration 1) (duration 2)) 2.2))))

(deftest voice-test
  (let [[read-state] (sut/tick (assoc start :phase :looked :voice? true) 1000)
        silent (sut/voice-length read-state 1000 10)]
    (is (= 11000 (:read-end silent)) "The length of the recording")
    (is (= {:wait 200} (second (sut/tick silent 12000))) "The voice is waited for")
    (is (= :pause (:phase (first (sut/tick (assoc silent :heard? true) 5000)))) "It ended")
    (is (= :pause (:phase (first (sut/tick silent 20000)))) "It is not waited for ever")
    (is (= :pause (:phase (first (sut/tick (assoc silent :voice? false) 12000))))
        "Turned off in the middle")))

(deftest question-test
  (is (nil? (sut/question start)))
  (is (= :level (sut/question (assoc start :ask-level? true))))
  (let [refused (assoc start :playing? true :voice? true :voice-blocked? true)]
    (is (= :voice (sut/question refused)))
    (is (nil? (sut/question (assoc refused :voice? false))) "A voice turned off asks nothing")
    (is (nil? (sut/question (assoc refused :playing? false))))
    (is (= :level (sut/question (assoc refused :ask-level? true))) "One question at a time")
    (is (= [refused {:ask :voice}]
           (sut/tick refused 0))
        "The story waits")))

(deftest interrupted-test
  (let [[read-state] (sut/tick (assoc start :phase :looked) 0)]
    (is (= :looked (:phase (sut/play read-state))) "Read again from its start")
    (is (= :pause (:phase (sut/play (assoc read-state :phase :pause)))) "Already read"))
  (is (= [(assoc start :advancing? true) {:wait 50}] (sut/tick (assoc start :advancing? true) 0))
      "A far jump is waited for"))

(deftest budget-test
  (is (= {:draw-ms 2} (sut/draw-cost {} 100 200)) "The cost of a draw, measured")
  (is (= {} (sut/draw-cost {} 5 200)) "Too few draws to tell")
  (is (< 1.29 (:draw-ms (sut/draw-cost {:draw-ms 1} 100 200)) 1.31)
      "Weighted toward the last measure")
  (is (= 12 (sut/draws-in-budget {:draw-ms 1})))
  (let [behind (assoc (at 3 1) :phase :read :read-end 1000 :draw-ms 2)
        [state effect] (sut/tick behind 900)]
    (is (= 7 (sut/n-shown state)) "Within the budget, though behind the reading")
    (is (= {:wait sut/behind-wait-ms} effect)))
  (let [steps (playing (sut/play (assoc (at 3 1) :draw-ms 4)))]
    (is (= [4 111] (where (:state (last steps)))) "A slow device tells the story to its end")
    (is (apply <= (map (comp sut/n-shown :state) steps)))))

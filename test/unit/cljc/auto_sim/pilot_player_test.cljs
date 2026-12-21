(ns auto-sim.pilot-player-test
  "The timer of the control bar: ClojureScript only."
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.pilot-player          :as sut]
   [cljs.test                      :refer          [async deftest is]
                                   :include-macros true]))

(defn- state-of
  "The state of a simulation of 20 events, one per date, played fast."
  [opts]
  (atom (merge {:speed 500
                :pilot (sim-pilot/start
                        (sim-engine/initial-snapshot
                         #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                                :event-registry {:a (fn [event-return _ _] event-return)}}
                         0
                         {}
                         (for [i (range 20)]
                           #::sim{:type :a
                                  :bucket i})))}
               opts)))

(defn- shown [state] (::sim/iteration (sim-pilot/current (:pilot @state))))

(deftest play-to-the-end-test
  (async done
         (let [state (state-of {:max-iteration 6})]
           (sut/play! state)
           ;; Played twice: still one timer
           (sut/play! state)
           (is (:playing? @state))
           (js/setTimeout
            (fn [] (is (= [6 false] [(shown state) (:playing? @state)]) "Stopped by itself") (done))
            300))))

(deftest pause-and-move-test
  (async done
         (let [state (state-of {})]
           (sut/go-to-iteration! state 4)
           (is (= [4 nil] [(shown state) (:timer @state)]) "Paused, it stays paused")
           (sut/play! state)
           (sut/go-to-iteration! state 10)
           (is (:playing? @state) "Playing, it goes on from there")
           (sut/pause! state)
           (js/setTimeout (fn [] (is (= 10 (shown state)) "Nothing moves once paused") (done))
                          100))))

(deftest bar-test
  (is (vector? (sut/pilot-bar (state-of {})
                              {:lang :fr
                               :speeds [1 2]}))))

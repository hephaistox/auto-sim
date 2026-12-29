(ns auto-sim.ui.pilot-player
  "Plays a simulation step by step (#70): the timer and the speed around the pilot of the engine
  (`auto-sim.engine.pilot`), and its control bar.

  `state` is an atom, a reagent one to be displayed, holding `:pilot`; `:max-iteration`, optional, where the simulation is
  stopped; `:speed`, in events per second, 1 by default; `:playing?`."
  (:require
   [auto-sim                :as-alias sim]
   [auto-sim.engine.pilot   :as sim-pilot]
   [auto-sim.ui.control-bar :as sim-bar]
   [auto-sim.ui.speed       :refer [time-speed]]))

(defn pause!
  [state]
  (some-> (:timer @state)
          js/clearTimeout)
  (swap! state assoc :timer nil :playing? false))

(defn- limits [{:keys [pilot max-iteration]}] (sim-bar/pilot-limits pilot max-iteration))

(defn play!
  "Executes one event after the other at the speed chosen, read again at each one, to the end of the simulation."
  [state]
  (pause! state)
  (when-not (:ended? (limits @state))
    (swap! state assoc :playing? true)
    ((fn step []
       (swap! state assoc
         :timer
         (js/setTimeout (fn []
                          (swap! state update :pilot sim-pilot/step)
                          (if (:ended? (limits @state)) (pause! state) (step)))
                        (/ 1000 (or (:speed @state) 1))))))))

(defn- move!
  "Moves the pilot with `f`; a simulation playing goes on from there."
  [state f]
  (let [{:keys [playing?]} @state]
    (pause! state)
    (swap! state update :pilot f)
    (when playing? (play! state))))

(defn go-to-iteration!
  [state iteration]
  (move! state #(sim-pilot/advance-to-iteration % iteration)))

(defn- iteration-cursor
  "Where the simulation is, from its first iteration to `max-iteration`; moved, the simulation goes there. Without
  `max-iteration`, the end is not known: the number only."
  [state tr]
  (let [{:keys [pilot max-iteration]} @state
        iteration (::sim/iteration (sim-pilot/current pilot))
        label [:span (tr :iteration) " " iteration]]
    (if max-iteration
      (sim-bar/cursor {:min (get-in pilot [::sim/history 0 ::sim/iteration] 0)
                       :max max-iteration
                       :value iteration
                       :style {:flex "1 1 12rem"}}
                      #(go-to-iteration! state %)
                      label
                      [:span "/ " max-iteration])
      label)))

(defn pilot-bar
  "The control bar of the simulation of `state`, in `lang`; `:speeds`, the speeds to choose from, in events per second."
  [state {:keys [lang speeds]}]
  (let [{:keys [playing? max-iteration speed]
         :as state-value}
        @state
        tr #(get-in sim-bar/dic [% lang])]
    (sim-bar/bar
     {}
     (sim-bar/buttons (merge (limits state-value)
                             {:tr tr
                              :playing? playing?
                              :actions (merge (sim-bar/pilot-actions (partial move! state)
                                                                     max-iteration)
                                              {:play #(play! state)
                                               :pause #(pause! state)})}))
     (iteration-cursor state tr)
     (when (seq speeds)
       [:label
        (tr :speed)
        " ×"
        (or speed 1)
        (time-speed {:aria-label (tr :speed)} speeds speed #(swap! state assoc :speed %) 1)]))))

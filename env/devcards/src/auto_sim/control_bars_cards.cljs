(ns auto-sim.control-bars-cards
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.pilot-player          :as sim-pilot-player]
   [auto-sim.ui.control-bar        :refer [iteration-input]]
   [devcards.core                  :refer [defcard-rg]]
   [reagent.core                   :as reagent]))

(def ^:private model
  "A simulation ticking at each date."
  (sim-engine/initial-snapshot
   #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
          :event-registry {:tick (fn [event-return event bucket]
                                   (update event-return
                                           ::sim/future-events
                                           sim-queue/plan
                                           (assoc event ::sim/bucket (inc bucket))))}}
   0
   {}
   [#::sim{:type :tick
           :bucket 0}]))

(defonce ^:private state
  (reagent/atom {:pilot (sim-pilot/start model)
                 :max-iteration 100}))

(defn- card
  [lang]
  [sim-pilot-player/pilot-bar
   state
   {:lang lang
    :speeds [1 4 20]}])

(defcard-rg control-bar-card
            "### Control bar of a simulation, stopped at its iteration 100"
            (fn [_ _] (reagent/as-element [card :en])))

(defcard-rg control-bar-fr-card
            "### The same simulation, in French"
            (fn [_ _] (reagent/as-element [card :fr])))

(defn- linked-input
  []
  [iteration-input {}
   (::sim/iteration (sim-pilot/current (:pilot @state)))
   #(sim-pilot-player/go-to-iteration! state %)])

(defcard-rg linked-iteration-input
            "### The iteration, typed"
            (fn [_ _] (reagent/as-element [linked-input])))

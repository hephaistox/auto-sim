(ns auto-sim.control-bar-scenes
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.engine.scheduler      :as sim-engine]
   [auto-sim.modal                 :refer [iteration-field]]
   [auto-sim.pilot-player          :as sim-pilot-player]
   [portfolio.reagent-18           :refer-macros [configure-scenes defscene]]
   [reagent.core                   :as reagent]))

(configure-scenes {:title "Control bar"
                   :collection :pilot})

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

(defscene control-bar-card
          "### Control bar of a simulation, stopped at its iteration 100"
          [(fn [] [card :en])])

(defscene control-bar-fr-card "### The same simulation, in French" [(fn [] [card :fr])])

(defn- linked-input
  []
  [iteration-field {}
   (::sim/iteration (sim-pilot/current (:pilot @state)))
   #(sim-pilot-player/go-to-iteration! state %)])

(defscene linked-iteration-input
          "### The iteration, typed
A text which is no iteration is refused, with what is expected."
          [(fn [] [linked-input])])

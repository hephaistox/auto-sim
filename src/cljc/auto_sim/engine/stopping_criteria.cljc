(ns auto-sim.engine.stopping-criteria
  "Stopping criterias model when the simulation should stop."
  (:refer-clojure :exclude [eval remove])
  (:require
   [auto-sim                    :as-alias sim-engine]
   [auto-sim.engine.anomalies   :as sim-anomalies]
   [auto-sim.engine.event-queue :as sim-queue]))

;; ********************************************************************************
;; Private API
;; ********************************************************************************

(defn add-to-stopping-definition
  [model f]
  (-> model
      (update ::sim-engine/stopping-definition (fnil conj []) f)))

(defn stop-bucket-sd
  "Stops before the first event dated after `stopping-bucket` (#63): the next event, head of the sorted future
  events, is looked at, so every event dated up to `stopping-bucket` is executed and none after."
  [stopping-bucket]
  (fn [snapshot]
    (let [{snapshot-bucket ::sim-engine/bucket
           future-events ::sim-engine/future-events}
          snapshot
          next-bucket (::sim-engine/bucket (sim-queue/next-event future-events))]
      (when (or (nil? stopping-bucket) (and (some? next-bucket) (> next-bucket stopping-bucket)))
        #::sim-engine{:doc ["Stops before bucket %d, as bucket %d is required"
                            next-bucket
                            stopping-bucket]
                      :id ::sim-engine/bucket-stopping
                      :context {:stopping-bucket stopping-bucket
                                :snapshot-bucket snapshot-bucket
                                :next-bucket next-bucket}}))))

(defn stop-iteration-sd
  [iteration]
  (fn [snapshot]
    (let [{snapshot-iteration ::sim-engine/iteration} snapshot]
      (when (or (nil? snapshot-iteration) (nil? iteration) (>= snapshot-iteration iteration))
        #::sim-engine{:doc (if (= iteration snapshot-iteration)
                             ["Stops at iteration %d as required" iteration]
                             ["Stops at iteration %d (requiring %d)" snapshot-iteration iteration])
                      :id ::sim-engine/iteration-stopping
                      :context {:stopping-iteration iteration
                                :snapshot-iteration snapshot-iteration}}))))

(defn stop-now-sd
  []
  (fn [_]
    #::sim-engine{:doc ["Stop now."]
                  :id ::sim-engine/stop-now
                  :context nil}))

(defn stop-state-contains-sd
  "Stops when the state contains a value at `state-path`; `nil` and `false` do not stop."
  [state-path]
  (fn [snapshot]
    (let [snapshot-state (get snapshot ::sim-engine/state {})]
      (when-let [state-entry (get-in snapshot-state state-path)]
        #::sim-engine{:doc ["Stops as state contains `%s` in `%s`" state-entry state-path]
                      :id ::state-contains
                      :context #::sim-engine{:snapshot-state snapshot-state
                                             :state-entry state-entry}}))))

;; ********************************************************************************
;; Public API
;; ********************************************************************************

(defn stop-now
  [model]
  (some-> model
          (add-to-stopping-definition (stop-now-sd))))

(defn stop-bucket
  "Stops before the first event dated after `stopping-bucket`.

  Returns `nil` and logs a warning when it is not an integer."
  [model stopping-bucket]
  (when (and (some? model)
             (sim-anomalies/none? (sim-anomalies/bucket stopping-bucket) `stop-bucket))
    (add-to-stopping-definition model (stop-bucket-sd stopping-bucket))))

(defn stop-iteration
  "Stops at iteration `iteration`.

  Returns `nil` and logs a warning when it is not an integer."
  [model iteration]
  (when (and (some? model)
             (sim-anomalies/none? (sim-anomalies/iteration iteration) `stop-iteration))
    (add-to-stopping-definition model (stop-iteration-sd iteration))))

(defn stop-state-contains
  "Stops when the state contains a value at `state-path`; `nil` and `false` do not stop.

  Returns `nil` and logs a warning when `state-path` is not a list of keys."
  [model state-path]
  (when (and (some? model)
             (sim-anomalies/none? (sim-anomalies/state-path state-path) `stop-state-contains))
    (add-to-stopping-definition model (stop-state-contains-sd state-path))))

(defn eval
  "Evaluates the `stopping-fns` on `snapshot`.

  Returns the vector of the stopping causes returned by the `stopping-fns`, empty when none is met."
  [stopping-fns snapshot]
  (reduce (fn [res stopping-fn]
            (if-let [v (stopping-fn snapshot)]
              (conj res v)
              res))
          []
          stopping-fns))


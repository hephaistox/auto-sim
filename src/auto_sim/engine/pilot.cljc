(ns auto-sim.engine.pilot
  "Pure pilot of a simulation (#54): step, advance to a bucket or an iteration, go back, go to a step.

  A pilot is a map holding the snapshots already computed (`::sim/history`), the position of the shown one
  (`::sim/position`) and the maximum number of snapshots kept (`::sim/max-history`, `nil` for no limit). Every
  function takes a pilot and returns a pilot: no atom, no timer. Real time (speed, play, pause) stays in the user
  interface, which calls these functions.

  Going forward reuses the snapshots already computed, else continues the simulation from the last one. Stopping
  criteria added to reach a bucket or an iteration are temporary (#63): they are not left in the snapshots.

  Running again from a snapshot of the history draws the same values (REQ-ALE-003): the pilot runs with a copy of its
  generator, `::sim/prng`. An event drawing from a distribution gives it this generator, see `auto-sim.alea/draw`.

  Specification: `specs/auto_sim.sysreq` REQ-CTL-006."
  (:require
   [auto-sim                    :as-alias sim]
   [auto-sim.alea               :as sim-alea]
   [auto-sim.engine.event-queue :as sim-queue]
   [auto-sim.engine.scheduler   :as sim-engine]))

(defn start
  "A pilot showing `snapshot`, keeping at most `max-history` snapshots (`nil` for no limit)."
  ([snapshot] (start snapshot nil))
  ([snapshot max-history]
   #::sim{:history [snapshot]
          :position 0
          :max-history max-history}))

(defn current
  "The snapshot shown by `pilot`."
  [{::sim/keys [history position]}]
  (get history position))

(defn last-snapshot
  "The last snapshot computed by `pilot`."
  [{::sim/keys [history]}]
  (peek history))

(defn ended?
  "True when the simulation of the last snapshot has no event left to execute, or stopped for any cause but a pause
  asked by the pilot (`::sim/pause`, to reach a bucket or an iteration): an error, or a stopping criterion of the model,
  e.g. `auto-sim.engine.stopping-criteria/stop-bucket` as the last date of the simulation."
  [pilot]
  (let [{::sim/keys [stopping-criteria future-events]} (last-snapshot pilot)]
    (or (nil? (sim-queue/next-event future-events))
        (some #(not (::sim/pause %)) stopping-criteria))))

(defn at-start?
  "True when `pilot` shows its first snapshot."
  [pilot]
  (zero? (::sim/position pilot)))

(defn at-end?
  "True when `pilot` shows its last snapshot and the simulation cannot go further."
  [{::sim/keys [history position]
    :as pilot}]
  (and (= position (dec (count history))) (boolean (ended? pilot))))

(defn- insert
  "Shows `snapshot`, inserted in the history in the order of the iterations (an iteration already there is kept); the
  snapshots farthest from it are dropped beyond `max-history`."
  [{::sim/keys [history max-history]
    :as pilot}
   snapshot]
  (let [iteration (::sim/iteration snapshot)
        [before after] (split-with #(< (::sim/iteration %) iteration) history)
        after (if (= iteration (::sim/iteration (first after))) after (cons snapshot after))
        history (vec (concat before after))
        position (count before)
        n (count history)
        from (if (and max-history (> n max-history))
               (-> (- position (quot max-history 2))
                   (max 0)
                   (min (- n max-history)))
               0)
        to (if (and max-history (> n max-history)) (+ from max-history) n)]
    (assoc pilot ::sim/history (subvec history from to) ::sim/position (- position from))))

(defn- last-position
  "Position in the history of the last snapshot satisfying `pred`, nil if none."
  [{::sim/keys [history]} pred]
  (some (fn [i] (when (pred (history i)) i)) (range (dec (count history)) -1 -1)))

(defn- next-bucket [snapshot] (::sim/bucket (sim-queue/next-event (::sim/future-events snapshot))))

(defn- to-run
  "`snapshot` of the history ready to run: with a copy of its generator, which advances at each draw, so that the one of
  the history stays as it is and running again from it draws the same values."
  [{::sim/keys [prng]
    :as snapshot}]
  (cond-> snapshot
    (some? prng) (assoc ::sim/prng (sim-alea/copy prng))))

(defn advance-to-iteration
  "Shows the snapshot at `iteration` (before the execution of the event of that number), computed from the closest
  snapshot of the history before it; the last one when the simulation ends before."
  [{::sim/keys [history]
    :as pilot}
   iteration]
  (if-let [i (last-position pilot #(<= (::sim/iteration %) iteration))]
    (let [snapshot (history i)]
      (if (= iteration (::sim/iteration snapshot))
        (assoc pilot ::sim/position i)
        (insert pilot (sim-engine/run-iteration (to-run snapshot) iteration))))
    (assoc pilot ::sim/position 0)))

(defn step
  "Shows the snapshot after one more event."
  [pilot]
  (advance-to-iteration pilot (inc (::sim/iteration (current pilot)))))

(defn back
  "Shows the previous snapshot of the history."
  [pilot]
  (update pilot ::sim/position #(max 0 (dec %))))

(defn rewind "Shows the first snapshot of the history." [pilot] (assoc pilot ::sim/position 0))

(defn advance-to-bucket
  "Shows the snapshot once every event dated up to `bucket` is executed, none after (#63), computed from the closest
  snapshot of the history before it."
  [{::sim/keys [history]
    :as pilot}
   bucket]
  (if-let [i (last-position pilot
                            #(some-> (next-bucket %)
                                     (<= bucket)))]
    (insert pilot (sim-engine/run-to (to-run (history i)) bucket))
    (assoc pilot ::sim/position 0)))

(defn fast-forward
  "Shows the last snapshot, after running the simulation to its end, at most up to `max-iteration` when given."
  ([pilot] (fast-forward pilot nil))
  ([pilot max-iteration]
   (let [last-snapshot (last-snapshot pilot)]
     (if (ended? pilot)
       (assoc pilot ::sim/position (dec (count (::sim/history pilot))))
       (insert pilot
               (if max-iteration
                 (sim-engine/run-iteration (to-run last-snapshot) max-iteration)
                 (sim-engine/continue (to-run last-snapshot))))))))

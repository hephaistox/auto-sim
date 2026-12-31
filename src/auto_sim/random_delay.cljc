(ns auto-sim.random-delay
  "Ready to use events with a random delay (REQ-ENT-015, AC-025-02, #69): an event is executed again, or another one is
  scheduled, after a duration drawn from a distribution of auto-opti.

  The duration is a distribution built by `auto-sim.alea/distribution` with the generator of the model, so the same seed
  gives the same dates on the JVM and in JavaScript; a number is a constant duration. The dates of a simulation being
  integers, the distribution should draw natural integers: `:uniform-int`, `:exponential-integer`, `:poisson`…

  The duration is drawn with the generator of the simulation, `::sim/prng` of the `event-return`: `auto-sim.engine.pilot`
  going back then forward again draws the same durations. A model without this generator draws with the one of the
  distribution, and does not have them again.

  The engine draws nothing, hence this namespace out of `auto-sim.engine`."
  (:require
   [auto-sim                    :as-alias sim]
   [auto-sim.alea               :as sim-alea]
   [auto-sim.engine.entity      :as sim-entity]
   [auto-sim.engine.event-queue :as sim-queue]))

(defn- after
  "Draws `duration` with the generator of `event-return` and returns `(f event-return new-bucket)`, the date after this duration. A duration which is not a
  natural integer is an error of the event: nothing is scheduled."
  [event-return bucket duration f]
  (let [drawn (some-> duration
                      (sim-alea/resolve (::sim/prng event-return)))]
    (if (and (integer? drawn) (not (neg? drawn)))
      (f event-return (+ bucket drawn))
      (update event-return
              ::sim/errors
              (fnil conj [])
              #::sim{:why ::sim/random-delay-wrong
                     :delay drawn
                     :bucket bucket}))))

(defn replay
  "To call in the execution of `event`: plans the same `event` again, `duration` after `bucket`, e.g. a breakdown that
  plans the next breakdown of the machine. The event is unchanged but its date.

  As each execution plans the next one, it never ends by itself: stop the simulation with a stopping criterion, or stop
  calling this function.

  Returns `event-return` updated.

  ```clojure
  {:breakdown (fn [event-return event bucket]
                (-> event-return
                    (update-in [::sim/state :nb-breakdowns] (fnil inc 0))
                    (replay event bucket time-between-breakdowns)))}
  ```"
  [event-return event bucket duration]
  (after event-return
         bucket
         duration
         (fn [event-return new-bucket]
           (update event-return
                   ::sim/future-events
                   sim-queue/plan
                   (assoc event ::sim/bucket new-bucket)))))

(defn schedule
  "To call in the execution of `event`: plans another event, `new-event`, `duration` after `bucket`, for the same entity
  as `event`, e.g. the start of an operation plans its end after a drawn processing time.

  Returns `event-return` updated, see `auto-sim.engine.entity/schedule`.

  ```clojure
  {:start (fn [event-return event bucket]
            (schedule event-return event bucket {::sim/type :end} processing-time))}
  ```"
  [event-return event bucket new-event duration]
  (after event-return
         bucket
         duration
         (fn [event-return new-bucket]
           (sim-entity/schedule event-return event bucket new-event new-bucket))))

(defn evt-replay
  "Not called in an execution, but builds one, to put in the event registry: it executes `(f event-return event bucket)`
  then [[replay]]s the event after `duration`. The breakdown of [[replay]] is written:

  ```clojure
  {:breakdown (evt-replay (fn [event-return _ _] (update-in event-return [::sim/state :nb-breakdowns] (fnil inc 0)))
                          time-between-breakdowns)}
  ```"
  [f duration]
  (fn [event-return event bucket]
    (-> (f event-return event bucket)
        (replay event bucket duration))))

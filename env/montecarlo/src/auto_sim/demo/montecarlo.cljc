(ns auto-sim.demo.montecarlo
  "Monte-Carlo demonstrator: estimation of π (#47).

  A discrete-event simulation throws a dart at each date (an integer, its bucket): a point of the square of side 2
  centered on the origin, green when its distance to the center is less than 1, inside the circle of radius 1, red
  otherwise. The proportion of green darts times 4 estimates π, and its convergence is read from one date to the next.

  It is a model of auto-sim as any other:

  * one event, throwing the dart of its date, drawn with the generator of the simulation, and planning the next one;
  * two indicators, time-based variables of auto-opti (tb-var), read at any date: `::darts`, the dart of each date, and
    `::greens`, the number of green ones up to each date.

  The simulation runs without any display, piloted by `auto-sim.engine.pilot`.

  A version written from scratch, with no auto-sim nor auto-opti, is its reference, test and documentation:
  `test/demo/auto_sim/demo/montecarlo_scratch_test.cljc`."
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-opti.sample               :as opt-sample]
   [auto-opti.tb-var               :as opt-tb-var]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.scheduler      :as sim-engine]
   [auto-sim.indicators            :as sim-indicators]))

(def master-seed
  "The seed of the demonstrator, chosen so that the story can tell what it shows: a green point first, then a red one,
  8 green points out of the 10 first ones (estimation 3,2), all of them away from each other and from the edge of the
  circle, so that their color is seen at once, and 3,14166 after the 500 000 draws."
  #uuid "ed131274-6d34-ed32-cd36-78e386257d24")

(def n-max "Number of darts thrown by the demonstrator, one per date." 500000)

(defn- dart
  "The next dart drawn with `prng`, uniformly in the square: `::x`, then `::y`, its `::distance` to the center, and
  `::in?`, true in the circle."
  [prng]
  (let [x (sim-alea/as-double prng -1.0 1.0)
        y (sim-alea/as-double prng -1.0 1.0)
        distance (opt-maths/sqrt (+ (* x x) (* y y)))]
    {::x x
     ::y y
     ::distance distance
     ::in? (< distance 1.0)}))

(defn- throw-dart-evt
  "The event throwing the dart of its date `bucket`, `::dart` in the state, and the next one at the next date, up to `n`
  darts."
  [n]
  (fn [{::sim/keys [prng]
        :as event-return}
       event
       bucket]
    (cond-> (assoc-in event-return [::sim/state ::dart] (dart prng))
      (< (inc bucket) n)
      (update ::sim/future-events sim-queue/plan (assoc event ::sim/bucket (inc bucket))))))

(def ^:private indicators
  "A dart is measured at each date: `contiguous`, a slot per date, is read at once."
  {::darts {:measure (fn [_event _before after] (::dart after))
            :tb-var (opt-tb-var/tb-var-latest-contiguous nil)}
   ::greens {:measure (fn [_event _before after] (when (::in? (::dart after)) 1))
             :tb-var (opt-tb-var/tb-var-cumulative-contiguous)}})

(defn model
  "The initial snapshot of the simulation throwing `n` darts, one per date from 0, drawn from `seed`, a uuid, with its
  indicators `::darts` and `::greens`, see `auto-sim.indicators/value`."
  [seed n]
  (-> #::sim{:prng (sim-alea/prng seed)
             :sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
             :event-registry {::throw (throw-dart-evt n)}}
      (sim-engine/initial-snapshot 0
                                   {}
                                   (when (pos? n)
                                     [#::sim{:type ::throw
                                             :bucket 0}]))
      (sim-indicators/track indicators)))

(defn nb-darts
  "The number of darts thrown in `snapshot`: one per event executed, the first iteration being the initial snapshot."
  [{::sim/keys [iteration]}]
  (dec iteration))

(defn estimate
  "The estimation of π after `n` darts, `green` of them in the circle, with its 95% confidence interval: 4 times their
  proportion, see `auto-opti.sample/proportion`."
  [green n]
  (opt-sample/proportion green n 4 opt-sample/z-95))

(ns auto-sim.demo.montecarlo
  "Monte-Carlo demonstrator: estimation of π (#47).

  A discrete-event simulation throws a dart at each date (an integer, its bucket): a point of the square of side 2
  centered on the origin, green when its distance to the center is less than 1, inside the circle of radius 1, red
  otherwise. An indicator, a time-based variable of auto-opti (tb-var), gives the number of green darts at each date;
  the proportion of green darts times 4 estimates π, and its
  convergence is read from one date to the next. The dart of date `d` is drawn with the child `d` of the master seed,
  so it is the same whatever the way the simulation got there.

  The simulation runs without any display, piloted by `auto-sim.engine.pilot`; the screen
  (`auto-sim.demo.montecarlo-ui`) only reads it.

  The story is told in scenes, each one with its text, in French and in English, and its range of draws:
  `auto-sim.demo.montecarlo-scene/story`, read by `auto-sim.story` (#74).

  This is the delivered version, drawing with auto-opti. A version written from scratch, with no auto-sim nor
  auto-opti, is its reference, test and documentation: `test/demo/cljc/auto_sim/demo/montecarlo_scratch_test.cljc`."
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-opti.sample               :as opt-sample]
   [auto-opti.tb-var               :as opt-tb-var]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]))

(def master-seed
  "The master seed of the demonstrator, chosen so that the story can tell what it shows: a green point first, then a
  red one, 8 green points out of the 10 first ones (estimation 3,2), and 3,14113 after the 500 000 draws."
  #uuid "45ca1701-cff2-4982-a369-e297e4dd7a77")

(def n-max "Number of darts thrown by the demonstrator, one per date." 500000)

(defn draw-point
  "The dart of `seed`: a point drawn uniformly in the square `[-1, 1[²`."
  [seed]
  (let [d (sim-alea/distribution {:auto-opti/dstb-name :uniform
                                  :auto-opti/a -1
                                  :auto-opti/b 1}
                                 (sim-alea/prng seed))
        x (sim-alea/draw d)
        y (sim-alea/draw d)
        distance (opt-maths/sqrt (+ (* x x) (* y y)))]
    {::x x
     ::y y
     ::distance distance
     ::in? (< distance 1)}))

(defn- throw-dart
  "The event throwing the dart of its date `bucket`, drawn with the child `bucket` of `seed`: the point is kept, the
  indicator measures at this date the number of green darts so far, and the next dart is thrown at the next date, up
  to `n` darts."
  [seed n]
  (fn [{::sim/keys [state future-events]} _event bucket]
    (let [point (draw-point (sim-alea/child-seed seed bucket))
          greens (::greens state)
          green (cond-> (if (pos? bucket) (opt-tb-var/get-measure greens (dec bucket)) 0)
                  (::in? point) inc)]
      #::sim{:state (-> state
                        (update ::points conj point)
                        (assoc ::greens (opt-tb-var/measure greens bucket green)))
             :future-events (cond-> future-events
                              (< (inc bucket) n) (conj #::sim{:type ::throw
                                                              :bucket (inc bucket)}))})))

(defn model
  "The initial snapshot of the simulation throwing `n` darts (default [[n-max]]), one per date from 0, with `seed`
  (default [[master-seed]]). The indicator is a time-based variable of auto-opti (tb-var), the number of green darts
  up to each date, the last measure holding until the next one; its storage takes the `n` dates at once, so measuring
  never copies it."
  ([] (model master-seed n-max))
  ([seed n]
   (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields
                                                                     ::sim/bucket))
                                       :event-registry {::throw (throw-dart seed n)}}
                                0
                                {::points []
                                 ::greens (opt-tb-var/tb-var-latest-contiguous 0 n)}
                                (when (pos? n)
                                  [#::sim{:type ::throw
                                          :bucket 0}]))))

(defn points
  "The darts thrown in `snapshot`, in the order of their dates."
  [snapshot]
  (get-in snapshot [::sim/state ::points] []))

(defn green-at
  "The number of green darts among those thrown up to date `d` included, read from the indicator of `snapshot`."
  [snapshot d]
  (opt-tb-var/get-measure (get-in snapshot [::sim/state ::greens]) d))

(defn indicator
  "The indicator of `snapshot` at its last date: the number of green and red darts thrown."
  [snapshot]
  (let [n (count (points snapshot))
        green (if (pos? n) (green-at snapshot (dec n)) 0)]
    {:green green
     :red (- n green)}))

(defn estimate
  "The estimation of π after `n` darts, `green` of them in the circle, read from the indicator: the mean of 4 for a dart
  in the circle and 0 outside, with its 95% confidence interval (none for a single dart), computed by auto-opti from
  the counts alone, in constant time (`auto-opti.sample/proportion`, auto-opti#98)."
  [green n]
  (opt-sample/proportion green n 4))

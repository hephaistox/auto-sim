(ns auto-sim.alea
  "Facade to the randomness of auto-opti: generators and probability distributions (#38).

  It is the only namespace of auto-sim requiring the randomness of auto-opti (`auto-opti.prng`, `auto-opti.proba-dist`, `auto-opti.seed`): the engine draws nothing, models and production draw
  through these functions. Errors follow the convention of auto-opti (option C, #61): a misconfigured generator or
  distribution returns `nil` and logs a warning, passed through as is.

  Generators are those of auto-opti: `xoroshiro128` by default, portable, so the same seed gives the same draws on the
  JVM and in JavaScript (REQ-NFR-001). A generator has a state, it advances at each draw: the same draws are had again
  from the seed, with a new generator, or from a [[copy]] taken before them, as `auto-sim.engine.pilot` does."
  (:refer-clojure :exclude [resolve])
  (:require
   [auto-opti            :as-alias opti]
   [auto-opti.prng       :as opt-prng]
   [auto-opti.proba-dist :as opt-dstb]
   [auto-opti.seed       :as opt-seed]))

(defn prng
  "A generator initialized with `seed`, a uuid, the default seed of auto-opti when `nil`. `prng-name` is a generator of
  auto-opti: `:xoroshiro128`, portable, by default (when `nil` too), or `:fastest`, the fastest of the platform, whose
  draws are not the same on the JVM and in JavaScript. Not `:built-in`, the one of the platform: it ignores the seed and
  can't be copied, so its draws are never had again.

  Returns `nil` and logs a warning when they build no generator."
  ([seed] (prng seed nil))
  ([seed prng-name]
   (opt-prng/prng (cond-> #::opti{:seed seed}
                    prng-name (assoc ::opti/prng-name prng-name)))))

(defn copy
  "A new generator in the state of `prng`, drawing the same values from now on, independently of it: to keep a state to
  start again from."
  [prng]
  (opt-prng/copy prng))

(defn distribution
  "A distribution of auto-opti, defined by `params` (`:auto-opti/dstb-name` and its parameters), drawing with `prng`.

  It keeps this generator: `auto-sim.engine.pilot`, which copies the one of the snapshot only, does not draw the same
  values again from it."
  [params prng]
  (opt-dstb/distribution (assoc params ::opti/prng prng)))

(defn valid-distribution
  "`nil` when `params` and `prng` build a [[distribution]], else a map describing the problem."
  [params prng]
  (opt-dstb/valid-distribution (assoc params ::opti/prng prng)))

(defn draw "A value drawn from `distribution`." [distribution] (opt-dstb/draw distribution))

(defn resolve
  "`value` as is when it is a number, else a value drawn from it, a distribution."
  [value]
  (opt-dstb/resolve value))

(defn as-double
  "A double drawn with `prng` in `[min-double; max-double[`."
  [prng min-double max-double]
  (opt-prng/as-double prng min-double max-double))

(defn as-int
  "An integer drawn with `prng` in `[min-int; max-int[`."
  [prng min-int max-int]
  (opt-prng/as-int prng min-int max-int))

(defn child-seed
  "The seed of the child number `k` (a natural integer) of `seed`, derived by auto-opti (seeds by address,
  auto-opti#31): computed directly, the same on every platform. A random variable drawn once per date of a simulation
  may take the child of its seed numbered by the date."
  [seed k]
  (opt-seed/child seed k))

(defn replication-seed
  "The seed of the replication number `n` (from 0), derived by auto-opti from `master-seed` and `n` (seeds by address,
  #40, auto-opti#31): computed directly, whatever the order of the replications, the same on every platform."
  [master-seed n]
  (opt-seed/child master-seed n))

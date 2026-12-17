(ns auto-sim.alea
  "Facade to the randomness of auto-opti: generators and probability distributions (decisions D-02, D-45).

  It is the only namespace of auto-sim requiring the randomness of auto-opti (`auto-opti.prng`, `auto-opti.proba-dist`, `auto-opti.seed`): the engine draws nothing, models and production draw
  through these functions. Errors follow the convention of auto-opti (option C, D-48): a misconfigured generator or
  distribution returns `nil` and logs a warning, passed through as is.

  Generators are those of auto-opti: `xoroshiro128` by default, portable, so the same seed gives the same draws on the
  JVM and in JavaScript (REQ-NFR-001). A generator advances at each draw."
  (:refer-clojure :exclude [resolve])
  (:require
   [auto-opti            :as-alias opti]
   [auto-opti.prng       :as opt-prng]
   [auto-opti.proba-dist :as opt-dstb]
   [auto-opti.seed       :as opt-seed]))

(defn prng
  "A generator initialized with `seed`, a uuid. `prng-name` is a generator of auto-opti,
  `:xoroshiro128` by default."
  ([seed] (prng seed :xoroshiro128))
  ([seed prng-name]
   (opt-prng/prng #::opti{:prng-name prng-name
                          :seed seed})))

(defn distribution
  "A distribution of auto-opti, defined by `params` (`:auto-opti/dstb-name` and its parameters), drawing with `prng`."
  [params prng]
  (opt-dstb/distribution (assoc params ::opti/prng prng)))

(defn draw "A value drawn from `distribution`." [distribution] (opt-dstb/draw distribution))

(defn critical-value
  "The critical value of the distribution of `params` at risk `alpha`, two-tailed: the quantile `1 - alpha/2`, 1,96 for
  the standard normal law at 5 %. It draws nothing: the generator of the distribution is the default one."
  [params alpha]
  (opt-dstb/critical-value (distribution params (prng opt-seed/default)) alpha))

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
  D-50 revised, auto-opti#31): computed directly, whatever the order of the replications, the same on every platform."
  [master-seed n]
  (opt-seed/child master-seed n))

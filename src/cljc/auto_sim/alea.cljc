(ns auto-sim.alea
  "Facade to the randomness of auto-opti: generators and probability distributions (decisions D-02, D-45).

  It is the only namespace of auto-sim requiring the randomness of auto-opti (`auto-opti.prng`, `auto-opti.proba-dist`): the engine draws nothing, models and production draw
  through these functions. Errors follow the convention of auto-opti (option C, D-48): a misconfigured generator or
  distribution returns `nil` and logs a warning, passed through as is.

  Generators are those of auto-opti: `xoroshiro128` by default, portable, so the same seed gives the same draws on the
  JVM and in JavaScript (REQ-NFR-001). A generator advances at each draw."
  (:refer-clojure :exclude [resolve])
  (:require
   [auto-opti            :as-alias opti]
   [auto-opti.prng       :as opt-prng]
   [auto-opti.proba-dist :as opt-dstb]))

(defn prng
  "A generator initialized with `seed`, a uuid or a string representing a uuid. `prng-name` is a generator of auto-opti,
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

(defn- hex4
  "Four hexadecimal digits drawn with `prng`, computed without any platform interop."
  [prng]
  (let [n (as-int prng 0 65536)]
    (apply str (map #(nth "0123456789abcdef" (bit-and (bit-shift-right n %) 15)) [12 8 4 0]))))

(defn seed
  "A new seed, a uuid, drawn with `prng`."
  [prng]
  (let [h (vec (repeatedly 8 #(hex4 prng)))]
    (parse-uuid (str (h 0) (h 1) "-" (h 2) "-" (h 3) "-" (h 4) "-" (h 5) (h 6) (h 7)))))

(defn replication-seeds
  "The lazy sequence of the seeds of the replications: the `k`-th replication gets the `k`-th seed drawn by a generator
  initialized with `master-seed` (decision D-50). The same master seed gives the same seeds, on every platform."
  [master-seed]
  (let [master (prng master-seed)] (repeatedly #(seed master))))

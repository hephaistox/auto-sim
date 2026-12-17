(ns auto-sim.replications
  "Replications of a model: one replication per seed, a result per replication, their aggregation (decision D-21).

  The model is a function `(run-fn seed)` returning the result of the replication of that seed; it creates its own
  generators from the seed, so a replication is entirely repeatable. Seeds are derived from a master seed and the number of the replication (D-50, see
  `auto-sim.alea/replication-seed`).

  In R1, replications run in a local sequential loop, behind the interface meant for the execution port of auto-opti
  (#39): a lazy sequence of results, consumed while a stopping rule, evaluated on the results already obtained, is
  not met.

  A replication runs the simulator again with its seed: the simulated time, its buckets, are inside each replication,
  never between them. Replications are independent and numbered; the replication `n` can be run alone, its seed
  derived directly from the master seed and `n`.

  Specification: `specs/auto_sim.sysreq` REQ-CTL-004, REQ-CTL-005."
  (:require
   [auto-opti.maths :as opt-maths]
   [auto-sim        :as-alias sim]
   [auto-sim.alea   :as sim-alea]))

(defn replication
  "The result of the replication number `n` (from 0) of `seed`."
  [run-fn n seed]
  #::sim{:replication n
         :seed seed
         :result (run-fn seed)})

(defn results
  "The lazy sequence of the replications of `run-fn`, one per seed of `seeds`."
  [run-fn seeds]
  (map-indexed (partial replication run-fn) seeds))

(defn run
  "Runs replications of `run-fn` with the seeds derived from `master-seed`, while `(stop? replications)`, evaluated on
  the vector of the replications already obtained, is falsy.

  `stop?` may be an integer, the number of replications. Returns the vector of the replications."
  [run-fn master-seed stop?]
  (let [stop? (if (integer? stop?) #(>= (count %) stop?) stop?)]
    (reduce (fn [acc r] (let [acc (conj acc r)] (if (stop? acc) (reduced acc) acc)))
            []
            (results run-fn (map #(sim-alea/replication-seed master-seed %) (range))))))

;; ********************************************************************************
;; Aggregation
;; ********************************************************************************

(def z-95
  "Quantile of the standard normal law for a 95% confidence interval, given by auto-opti."
  (sim-alea/critical-value {:auto-opti/dstb-name :normal
                            :auto-opti/location 0
                            :auto-opti/scale 1}
                           0.05))

(defn- add-value
  "Welford's update of the running aggregate `agg` with `x`."
  [{:keys [n mean m2]
    :or {n 0
         mean 0.0
         m2 0.0}}
   x]
  (let [n (inc n)
        delta (- x mean)
        mean (+ mean (/ delta n))
        m2 (+ m2 (* delta (- x mean)))
        variance (if (> n 1) (/ m2 (dec n)) 0.0)
        std-dev (opt-maths/sqrt variance)
        half-width (if (> n 1) (/ (* z-95 std-dev) (opt-maths/sqrt n)) nil)]
    {:n n
     :mean mean
     :m2 m2
     :std-dev std-dev
     :ci-half-width half-width
     :ci (when half-width [(- mean half-width) (+ mean half-width)])}))

(defn convergence
  "The aggregates after each of the `values`: number, mean, standard deviation, half width and bounds of the 95%
  confidence interval (normal approximation; nil for a single value)."
  [values]
  (mapv #(dissoc % :m2) (rest (reductions add-value {} values))))

(defn aggregate
  "The aggregate of `values`, see [[convergence]]."
  [values]
  (peek (convergence values)))

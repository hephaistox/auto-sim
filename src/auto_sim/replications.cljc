(ns auto-sim.replications
  "Replications of a model: one replication per seed, a result per replication, their aggregation (#39).

  The model is a function `(run-fn seed)` returning the result of the replication of that seed; it creates its own
  generators from the seed, so a replication is entirely repeatable. Seeds are derived from a master seed and the number of the replication (#40, see
  `auto-sim.alea/replication-seed`).

  In R1, replications run in a local sequential loop, behind the interface meant for the execution port of auto-opti
  (#39): a lazy sequence of results, consumed while a stopping rule, evaluated on the results already obtained, is
  not met.

  A replication runs the simulator again with its seed: the simulated time, its buckets, are inside each replication,
  never between them. Replications are independent and numbered; the replication `n` can be run alone, its seed
  derived directly from the master seed and `n`.

  Specification: `specs/auto_sim.sysreq` REQ-CTL-004, REQ-CTL-005."
  (:require
   [auto-opti.sample          :as opt-sample]
   [auto-sim                  :as-alias sim]
   [auto-sim.alea             :as sim-alea]
   [auto-sim.engine.anomalies :as sim-anomalies]))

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

(defn anomalies
  "The anomalies of the parameters of [[run]], as data; empty when there is none (see `auto-sim.engine.anomalies`)."
  [run-fn master-seed stop?]
  (cond-> []
    (not (fn? run-fn)) (conj (sim-anomalies/anomaly
                              ::sim/run-fn-wrong
                              ["The model should be a function of the seed, not `%s`" run-fn]
                              nil))
    (not (uuid? master-seed)) (conj (sim-anomalies/anomaly
                                     ::sim/master-seed-wrong
                                     ["The master seed should be a uuid, not `%s`" master-seed]
                                     nil))
    (not (or (ifn? stop?) (and (integer? stop?) (pos? stop?))))
    (conj
     (sim-anomalies/anomaly
      ::sim/stopping-rule-wrong
      ["The stopping rule should be a function of the replications or their number, at least 1, not `%s`"
       stop?]
      nil))))

(defn run
  "Runs replications of `run-fn` with the seeds derived from `master-seed`, while `(stop? replications)`, evaluated on
  the vector of the replications already obtained, is falsy.

  `stop?` may be an integer, the number of replications. Returns the vector of the replications, or `nil` with a logged
  warning when a parameter is wrong, see [[anomalies]]."
  [run-fn master-seed stop?]
  (when (sim-anomalies/none? (anomalies run-fn master-seed stop?) `run)
    (let [stop? (if (integer? stop?) #(>= (count %) stop?) stop?)]
      (reduce (fn [acc r] (let [acc (conj acc r)] (if (stop? acc) (reduced acc) acc)))
              []
              (results run-fn (map #(sim-alea/replication-seed master-seed %) (range)))))))

;; ********************************************************************************
;; Aggregation
;; ********************************************************************************

(defn convergence
  "The aggregates of the `values`, results of the replications, after each one: number, mean, sample standard
  deviation, half width and bounds of the 95% confidence interval (normal approximation; nil for a single value).
  Computed by auto-opti (`auto-opti.sample/convergence`, auto-opti#98)."
  [values]
  (opt-sample/convergence values))

(defn aggregate
  "The aggregate of `values`, see [[convergence]]."
  [values]
  (opt-sample/aggregate values))

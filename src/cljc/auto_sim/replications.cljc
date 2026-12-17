(ns auto-sim.replications
  "Replications of a model: one replication per seed, a result per replication, their aggregation (decision D-21).

  The model is a function `(run-fn seed)` returning the result of the replication of that seed; it creates its own
  generators from the seed, so a replication is entirely repeatable. Seeds are drawn from a master seed (D-50, see
  `auto-sim.alea/replication-seeds`).

  In R1, replications run in a local sequential loop, behind the interface meant for the execution port of auto-opti
  (#39): a lazy sequence of results, consumed while a stopping rule, evaluated on the results already obtained, is
  not met.

  `model` makes the replications a simulation of the engine, one replication per iteration, so they can be piloted
  step by step (`auto-sim.engine.pilot`).

  Specification: `specs/auto_sim.sysreq` REQ-CTL-004, REQ-CTL-005."
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]))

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
  "Runs replications of `run-fn` with the seeds drawn from `master-seed`, while `(stop? replications)`, evaluated on
  the vector of the replications already obtained, is falsy.

  `stop?` may be an integer, the number of replications. Returns the vector of the replications."
  [run-fn master-seed stop?]
  (let [stop? (if (integer? stop?) #(>= (count %) stop?) stop?)]
    (reduce (fn [acc r] (let [acc (conj acc r)] (if (stop? acc) (reduced acc) acc)))
            []
            (results run-fn (sim-alea/replication-seeds master-seed)))))

;; ********************************************************************************
;; Aggregation
;; ********************************************************************************

(def z-95 "Quantile of the normal law for a 95% confidence interval." 1.959963984540054)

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

;; ********************************************************************************
;; Replications as a simulation
;; ********************************************************************************

(defn- replicate-event
  "Execution of the event of replication number `n`: its result is added to `::sim/replications` in the state, the
  next one is scheduled until `n-max` replications."
  [run-fn seeds n-max]
  (fn [{::sim/keys [state future-events]} {::keys [n]} bucket]
    #::sim{:state
           (update state ::sim/replications (fnil conj []) (replication run-fn n (nth seeds n)))
           :future-events (cond-> future-events
                            (< (inc n) n-max) (conj #::sim{:type ::replicate
                                                           :bucket (inc bucket)
                                                           ::n (inc n)}))}))

(defn model
  "An initial snapshot of the engine running `n-max` replications of `run-fn`, one per iteration, with the seeds drawn
  from `master-seed`. The replications already done are in `[::sim/state ::sim/replications]`; the replication `n`
  is executed at bucket `n`."
  [run-fn master-seed n-max]
  (let [seeds (sim-alea/replication-seeds master-seed)]
    (sim-engine/initial-snapshot
     #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
            :event-registry {::replicate (replicate-event run-fn seeds n-max)}}
     0
     {::sim/replications []}
     (when (pos? n-max)
       [#::sim{:type ::replicate
               :bucket 0
               ::n 0}]))))

(defn replications
  "The replications already done in `snapshot`."
  [snapshot]
  (get-in snapshot [::sim/state ::sim/replications] []))

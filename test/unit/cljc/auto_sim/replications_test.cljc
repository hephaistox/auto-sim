(ns auto-sim.replications-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.replications          :as sut]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

(def master-seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")

(defn- run-fn
  "A replication: one double drawn in [0, 1[ with the seed."
  [seed]
  (sim-alea/as-double (sim-alea/prng seed) 0 1))

(defn- approx= [a b] (< (abs (- a b)) 1e-9))

(deftest run-test
  (is (= 5 (count (sut/run run-fn master-seed 5))) "An integer is the number of replications")
  (is (= (sut/run run-fn master-seed 5) (sut/run run-fn master-seed 5))
      "Same master seed, same replications")
  (is (= (take 3 (sim-alea/replication-seeds master-seed))
         (map ::sim/seed (sut/run run-fn master-seed 3)))
      "The replication k gets the k-th seed drawn from the master seed (D-50)")
  (is (= [0 1 2] (map ::sim/replication (sut/run run-fn master-seed 3)))
      "Replications are numbered")
  (is (= 7 (count (sut/run run-fn master-seed #(>= (count %) 7))))
      "The stopping rule sees the results obtained")
  (let [rs (sut/run run-fn master-seed (fn [rs] (> (reduce + (map ::sim/result rs)) 2)))]
    (is (> (reduce + (map ::sim/result rs)) 2) "Replications stop once the rule is met")
    (is (<= (reduce + (map ::sim/result (pop rs))) 2) "and not before")))

(deftest aggregate-test
  (let [{:keys [n mean std-dev ci-half-width ci]} (sut/aggregate [1 2 3 4])]
    (is (= 4 n))
    (is (approx= 2.5 mean))
    (is (approx= 1.2909944487358056 std-dev) "Sample standard deviation")
    (is (approx= (/ (* sut/z-95 std-dev) 2) ci-half-width) "95% confidence interval")
    (is (approx= (- 2.5 ci-half-width) (first ci))))
  (is (nil? (:ci (sut/aggregate [3]))) "No interval with one value")
  (is (= [1 2 3] (map :n (sut/convergence [5 6 7]))) "One aggregate per value")
  (is (approx= 5.5 (:mean (second (sut/convergence [5 6 7])))) "Cumulated mean"))

(deftest model-test
  (let [m (sut/model run-fn master-seed 4)]
    (testing "Replications run as a simulation, one per iteration"
      (is (= (sut/run run-fn master-seed 4) (sut/replications (sim-engine/continue m))))
      (is (= 2 (count (sut/replications (sim-engine/run-iteration m 3))))))
    (testing "and can be piloted"
      (let [p (-> (sim-pilot/start m)
                  sim-pilot/step
                  sim-pilot/step
                  sim-pilot/back)]
        (is (= 1 (count (sut/replications (sim-pilot/current p)))))
        (is (sim-pilot/at-end? (sim-pilot/fast-forward p)))))
    (is (empty? (sut/replications (sim-engine/continue (sut/model run-fn master-seed 0))))
        "No replication")))

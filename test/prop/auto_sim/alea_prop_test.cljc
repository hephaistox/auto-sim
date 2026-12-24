(ns auto-sim.alea-prop-test
  "Property tests of the randomness, and of what draws with it: the delays, the routings and the replications (REQ-NFR-001,
  REQ-ENT-015, REQ-CTL-004, REQ-CTL-005)."
  (:require
   [auto-sim                        :as-alias sim]
   [auto-sim.alea                   :as sut]
   [auto-sim.engine.event-queue     :as sim-queue]
   [auto-sim.production.routings    :as sim-routings]
   [auto-sim.random-delay           :as sim-random-delay]
   [auto-sim.replications           :as sim-replications]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(defn- draws [n f] (vec (repeatedly n f)))

(defspec same-seed-same-integers-in-range-test
         (prop/for-all [seed gen/uuid low (gen/choose -100 100) width (gen/choose 1 1000)]
                       (let [ints #(let [prng (sut/prng seed)]
                                     (draws 20 (fn [] (sut/as-int prng low (+ low width)))))]
                         (and (= (ints) (ints))
                              (every? #(and (<= low %) (< % (+ low width))) (ints))))))

(defspec same-seed-same-doubles-in-range-test
         (prop/for-all [seed gen/uuid low (gen/choose -100 100) width (gen/choose 1 1000)]
                       (let [doubles #(let [prng (sut/prng seed)]
                                        (draws 20 (fn [] (sut/as-double prng low (+ low width)))))]
                         (and (= (doubles) (doubles))
                              (every? #(and (<= low %) (< % (+ low width))) (doubles))))))

(defspec a-number-resolves-to-itself-test
         (prop/for-all [x
                        (gen/one-of [gen/small-integer
                                     (gen/double* {:NaN? false
                                                   :infinite? false})])]
                       (= x (sut/resolve x))))

(defspec replication-seeds-are-distinct-test
         (prop/for-all [seed gen/uuid n (gen/choose 1 40)]
                       (let [seeds (map #(sut/replication-seed seed %) (range n))]
                         (and (apply distinct? seeds)
                              (= seeds (map #(sut/replication-seed seed %) (range n)))))))

;; *********************************************
;; Delays
;; *********************************************

(defspec
 a-delay-schedules-after-the-date-test
 (prop/for-all
  [bucket (gen/choose 0 1000) delay (gen/choose -20 100)]
  (let [event #::sim{:type :a
                     :bucket bucket}
        {::sim/keys [future-events errors]}
        (sim-random-delay/replay {::sim/future-events (sim-queue/queue nil [])} event bucket delay)
        dates (map ::sim/bucket (sim-queue/events future-events))]
    (if (neg? delay)
      (and (empty? dates) (= [::sim/random-delay-wrong] (map ::sim/why errors)))
      (and (= [(+ bucket delay)] dates) (empty? errors))))))

;; *********************************************
;; Routings
;; *********************************************

(def ^:private gen-routes
  (gen/map gen/keyword
           (gen/hash-map
            :probability (gen/choose 1 5)
            :operations
            (gen/vector (gen/hash-map :m (gen/elements [:m1 :m2 :m3]) :pt (gen/choose 0 9)) 0 4))
           {:min-elements 1
            :max-elements 5}))

(defspec routes-drawn-are-the-ones-described-test
         (prop/for-all [routes gen-routes seed gen/uuid]
                       (let [entities #(let [routings (sim-routings/start routes (sut/prng seed))]
                                         (draws 10 (fn [] (sim-routings/draw routings))))
                             ids #(let [routings (sim-routings/start routes (sut/prng seed))]
                                    (draws 10 (fn [] (sim-routings/pick-route-id routings))))]
                         (and (= (entities) (entities)) (every? #(contains? routes %) (ids))))))

(defspec machines-are-the-ones-of-the-operations-test
         (prop/for-all
          [routes gen-routes]
          (let [machines (sim-routings/machines routes)]
            (and (= (sort (set machines)) machines)
                 (= (set machines)
                    (set (for [{:keys [operations]} (vals routes) {:keys [m]} operations] m)))))))

;; *********************************************
;; Replications
;; *********************************************

(defspec a-replication-is-run-again-alone-test
         (prop/for-all [seed gen/uuid n (gen/choose 1 15)]
                       (let [run-fn #(sut/as-int (sut/prng %) 0 1000000)
                             replications (sim-replications/run run-fn seed n)]
                         (and (= n (count replications))
                              (= (range n) (map ::sim/replication replications))
                              (every? (fn [{::sim/keys [replication result]
                                            replication-seed ::sim/seed}]
                                        (and (= replication-seed
                                                (sut/replication-seed seed replication))
                                             (= result (run-fn replication-seed))))
                                      replications)))))

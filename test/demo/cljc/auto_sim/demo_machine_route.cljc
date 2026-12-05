(ns auto-sim.demo-machine-route
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti.distribution         :as opt-distribution]
   [auto-opti.prng                 :as opt-prng]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.entity         :as sim-entity]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.production.machine    :as sim-machine]
   [auto-sim.production.route      :as sim-route]))

(def model-data
  #::sim{:first-bucket 0
         :waiting-time 100
         :max-nb-entity 4
         :routes {:blue [{:m :transport
                          :pt 5}
                         {:m :m4
                          :pt 1}
                         {:m :transport
                          :pt 4}
                         {:m :m2
                          :pt 3}
                         {:m :transport
                          :pt 7}
                         {:m :m1
                          :pt 2}]
                  :purple [{:m :transport
                            :pt 5}
                           {:m :m4
                            :pt 1}
                           {:m :transport
                            :pt 4}
                           {:m :m3
                            :pt 3}
                           {:m :transport
                            :pt 4}
                           {:m :m1
                            :pt 1}]}
         ::seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})

(comment
  (def p
    (-> {:prng (opt-prng/xoroshiro128 (::seed 210000))
         :params {:category-probabilities (update-vals (::sim/routes model-data) (constantly 0.5))}
         :dstb-name :categorical}
        opt-distribution/distribution))
  (opt-distribution/draw p)
  ;;
)

(defn create-model
  [{::sim-engine/keys [first-bucket waiting-time max-nb-entity routes]}]
  (let [route-prob-distribution (opt-distribution/distribution
                                 {:prng (opt-prng/xoroshiro128 (::seed model-data))
                                  :params {:category-probabilities
                                           (update-vals (::sim/routes model-data) (constantly 0.5))}
                                  :dst-name :categorical})]
    (-> model-data
        (sim-engine/initial-snapshot
         first-bucket
         {}
         [(sim-entity/create-entities-evt first-bucket max-nb-entity waiting-time :CE)])
        (assoc
         ::sim-engine/sorter (sim-ordering/sorter (sim-ordering/fields ::sim-engine/bucket)
                                                  (sim-ordering/types [:CE :PA :MA :MP :MT :PT])
                                                  (sim-ordering/fields ::product))
         ::sim-engine/event-registry
         {:CE (fn [event-return event bucket]
                (let [product-data (->> (opt-distribution/draw route-prob-distribution)
                                        (sim-route/entity-data routes))]
                  (-> event-return
                      (sim-entity/schedule-entity-every event bucket ::product product-data)
                      (sim-entity/schedule-new-entity event bucket #::sim{:type :MT}))))
          :MP (fn [event-return event bucket]
                (sim-machine/infinite-capacity event-return event bucket #::sim{:type :MT} :pt))
          :MT (fn [event-return event bucket]
                (if-let [route (sim-route/get-route event-return event bucket)]
                  (-> event-return
                      (sim-route/next-op event bucket route)
                      (sim-route/schedule event bucket #::sim{:type :MP}))
                  (-> event-return
                      (sim-entity/schedule event bucket #::sim{:type :PT}))))
          :PT sim-entity/evt-sink}))))

(deftest assembly-test
  (is (= (let [{::sim-engine/keys [routes max-nb-entity]} model-data
               nb-operations (-> routes
                                 first
                                 second
                                 count)
               nb-events-for-operations (* 2 nb-operations) ;; Each operation has MP and MT
               w-starting-and-ending (+ 2 nb-events-for-operations 1) ;; Each entity starts with CE and a MT and ends with PT
              ]
           (* max-nb-entity w-starting-and-ending))
         (-> (-> model-data
                 create-model
                 sim-engine/run)
             ::sim-engine/past-events
             count))))

(comment
  (-> model-data
      create-model
      sim-engine/run)
  ;
)

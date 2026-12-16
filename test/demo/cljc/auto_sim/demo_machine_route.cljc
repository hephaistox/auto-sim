(ns auto-sim.demo-machine-route
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti                      :as-alias opti]
   [auto-opti.prng                 :as opt-prng]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.entity         :as sim-entity]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.production.machine    :as sim-machine]
   [auto-sim.production.route      :as sim-route]
   [auto-sim.production.routings   :as sim-routings]))

(def model-data
  #::sim{:first-bucket 0
         :waiting-time 100
         :max-nb-entity 4
         :routes {:blue {:operations [{:m :transport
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
                                       :pt 2}]}
                  :purple {:operations [{:m :transport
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
                                         :pt 1}]}}
         :seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})

(defn create-model
  [{::sim/keys [first-bucket waiting-time max-nb-entity routes seed]
    :as model-data}]
  (let [routings (sim-routings/start routes
                                     (opt-prng/prng #::opti{:prng-name :xoroshiro128
                                                            :seed seed}))]
    (-> model-data
        (sim-engine/initial-snapshot
         first-bucket
         {}
         [(sim-entity/create-entities-evt first-bucket max-nb-entity waiting-time :CE)])
        (assoc
         ::sim/sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)
                                           (sim-ordering/types [:CE :PA :MA :MP :MT :PT])
                                           (sim-ordering/fields ::product))
         ::sim/event-registry
         {:CE (fn [event-return event bucket]
                (let [product-data (sim-routings/draw routings)]
                  (-> event-return
                      (sim-entity/schedule-entity-every event bucket ::product product-data)
                      (sim-entity/schedule-new-entity event bucket #::sim{:type :MT} bucket))))
          :MP (fn [event-return event bucket]
                (sim-machine/infinite-capacity event-return event bucket #::sim{:type :MT} :pt))
          :MT (fn [event-return event bucket]
                (if-let [route (sim-route/get-route event-return event bucket)]
                  (-> event-return
                      (sim-route/next-op event bucket route)
                      (sim-route/schedule event bucket #::sim{:type :MP} bucket))
                  (-> event-return
                      (sim-entity/schedule event bucket #::sim{:type :PT} bucket))))
          :PT sim-entity/evt-sink}))))

(deftest assembly-test
  (is
   (= (let [{::sim/keys [routes max-nb-entity]} model-data
            nb-operations (-> routes
                              first
                              second
                              :operations
                              count)
            nb-events-for-operations (* 2 nb-operations) ;; Each operation has MP and MT
            w-starting-and-ending (+ 2 nb-events-for-operations 1) ;; Each entity starts with CE and a MT and ends with PT
           ]
        (* max-nb-entity w-starting-and-ending))
      (-> (-> model-data
              create-model
              sim-engine/run)
          ::sim/past-events
          count))))

(comment
  (-> model-data
      create-model
      sim-engine/run)
  ;
)

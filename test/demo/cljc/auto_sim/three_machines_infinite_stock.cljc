(ns auto-sim.three-machines-infinite-stock
  "Example of three routings, with no intermediate stock. Routings are drawn with the seed of the model (N-18)."
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti                      :as-alias opti]
   [auto-opti.prng                 :as opt-prng]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.production.routings   :as sim-routings]))

(def order-stub
  (sim-ordering/sorter (sim-ordering/fields ::sim/bucket) (sim-ordering/types [:new-op :new-job])))

(def routes
  {:r1 {:operations [{:m :m2
                      :pt 3}
                     {:m :m1
                      :pt 4}
                     {:m :m3
                      :pt 2}]}
   :r2 {:operations [{:m :m3
                      :pt 2}
                     {:m :m2
                      :pt 4}
                     {:m :m1
                      :pt 3}]}})

(def seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")

(def max-jobs 2)

(defn new-job
  [routings]
  (fn [event-return _ bucket]
    (let [{::sim/keys [state future-events]} event-return
          {:keys [n-jobs]} state
          {::sim/keys [route]} (sim-routings/draw routings)]
      #::sim{:state (-> state
                        (assoc :n-jobs (inc n-jobs)))
             :future-events (cond-> future-events
                              (< n-jobs (dec max-jobs)) (conj #::sim{:type :new-job
                                                                     :bucket (+ 100 bucket)})
                              :else (conj #::sim{:type :new-op
                                                 :route route
                                                 :bucket bucket}))})))

(defn new-op
  [event-return event bucket]
  (let [{::sim/keys [route]} event
        [operation & roperations] route]
    (-> event-return
        (update ::sim/future-events
                #(cond-> %
                   operation (conj #::sim{:type :new-op
                                          :route (vec roperations)
                                          :bucket (+ bucket (:pt operation))}))))))

(defn run
  []
  (-> #::sim{:sorter order-stub
             :event-registry {:new-job (new-job (sim-routings/start
                                                 routes
                                                 (opt-prng/prng #::opti{:prng-name :xoroshiro128
                                                                        :seed seed})))
                              :new-op new-op}}
      (sim-engine/initial-snapshot 0
                                   {:n-jobs 0}
                                   [#::sim{:type :new-job
                                           :bucket 0}])
      sim-engine/continue))

(deftest run-test
  (is (= [::sim/no-future-events] (mapv ::sim/id (::sim/stopping-criteria (run))))
      "The model runs to its end")
  (is (= (::sim/past-events (run)) (::sim/past-events (run)))
      "Two executions with the same seed draw the same routes (N-18)"))

(comment
  (run)
  ;
)

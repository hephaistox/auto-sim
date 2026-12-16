(ns auto-sim.three-machines-infinite-stock
  "Example of thee routings, with no intermediate stock."
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]))

(def order-stub
  (sim-ordering/sorter (sim-ordering/fields ::sim/bucket) (sim-ordering/types [:new-op :new-job])))

(def routings
  [[{:m :m2
     :p 3}
    {:m :m1
     :p 4}
    {:m :m3
     :p 2}]
   [{:m :m3
     :p 2}
    {:m :m2
     :p 4}
    {:m :m1
     :p 3}]])

(def max-jobs 2)

(defn new-job
  [event-return _ bucket]
  (let [{::sim/keys [state future-events]} event-return
        {:keys [n-jobs]} state
        routing (rand-nth routings)]
    #::sim{:state (-> state
                      (assoc :n-jobs (inc n-jobs)))
           :future-events (cond-> future-events
                            (< n-jobs (dec max-jobs)) (conj #::sim{:type :new-job
                                                                   :bucket (+ 100 bucket)})
                            :else (conj #::sim{:type :new-op
                                               :routings routing
                                               :bucket bucket}))}))

(defn new-op
  [event-return event bucket]
  (let [{::sim/keys [routings]} event
        [routing & rroutings] routings]
    (-> event-return
        (update ::sim/future-events
                #(cond-> %
                   routing (conj #::sim{:type :new-op
                                        :routings (vec rroutings)
                                        :bucket (+ bucket (:p routing))}))))))

(-> #::sim{:sorter order-stub
           :event-registry {:new-job new-job
                            :new-op new-op}}
    (sim-engine/initial-snapshot 0
                                 {:n-jobs 0}
                                 [#::sim{:type :new-job
                                         :bucket 0}])
    (sim-engine/continue))

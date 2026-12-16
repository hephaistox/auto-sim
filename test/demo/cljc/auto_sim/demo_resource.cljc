(ns auto-sim.demo-resource
  (:require
   [auto-opti.prng                          :as opt-prng]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti.proba-dist                    :as opt-dstb]
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.discrete-event          :as sim-engine]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.event-ordering          :as sim-ordering]
   [auto-sim.engine.rc                      :as sim-rc]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo]]
   [auto-sim.production.machine             :as sim-machine]
   [auto-sim.production.route               :as sim-route]))

(def model-data
  #::sim{:starting-bucket 0
         ::resource-input {:m1 {}
                           :m2 {}
                           :m3 {}
                           :m4 {}}
         :waiting-time 0
         :max-nb-entity 2
         :routes {:blue [{:m :m4
                          :pt 1}
                         {:m :m2
                          :pt 3}
                         {:m :m1
                          :pt 2}]
                  :purple [{:m :m4
                            :pt 1}
                           {:m :m3
                            :pt 3}
                           {:m :m1
                            :pt 1}]}
         ::seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})

(defn event-types
  [model-data prng]
  (let [#::sim{:keys [routes]} model-data
        colors (-> routes
                   keys
                   vec)
        prio (sim-rc-consumption/compare-by-order [:high])
        color-distribution (opt-dstb/distribution #:auto-opti{:dstb-name :uniform-int
                                                              :prng prng
                                                              :a 0
                                                              :b (count colors)})]
    {:CE (fn [event-return event bucket]
           (let [product-data (->> (nth colors (opt-dstb/draw color-distribution))
                                   (sim-route/entity-data routes))]
             (-> event-return
                 (sim-entity/schedule-entity-every event bucket ::product product-data)
                 (sim-entity/schedule-new-entity event bucket #::sim{:type :PS} bucket))))
     :PS (fn [event-return event bucket]
           (if-let [route (sim-route/get-route event-return event bucket)]
             (-> event-return
                 (sim-route/next-op event bucket route)
                 (sim-route/schedule event bucket #::sim{:type :IS} bucket))
             (-> event-return
                 (sim-entity/schedule event bucket #::sim{:type :PT} bucket))))
     :IS (fn [event-return event bucket]
           (let [{:keys [m _pt]} (::sim/current-operation event)
                 evt (sim-route/add-current-operation event-return event bucket #::sim{:type :MP})]
             (-> event-return
                 (sim-rc/seize event bucket m 1 evt :high))))
     :MP (fn [event-return event bucket]
           (-> event-return
               (sim-machine/infinite-capacity event bucket #::sim{:type :OS} :pt)))
     :OS (fn [event-return event bucket]
           (let [{:keys [m _pt]} (::sim/current-operation event)]
             (-> event-return
                 (sim-rc/dispose event bucket m 1 fifo prio)
                 (sim-route/schedule event bucket #::sim{:type :MT} bucket))))
     :MT (fn [event-return event bucket]
           (if-let [route (sim-route/get-route event-return event bucket)]
             (-> event-return
                 (sim-route/next-op event bucket route)
                 (sim-route/schedule event bucket #::sim{:type :IS} bucket))
             (-> event-return
                 (sim-entity/schedule event bucket #::sim{:type :PT} bucket))))
     :PT sim-entity/evt-sink}))

(defn create-model
  [model-data]
  (let [{::sim/keys [starting-bucket waiting-time max-nb-entity]} model-data
        evt1 (sim-entity/create-entities-evt starting-bucket max-nb-entity waiting-time :CE)]
    (assoc (-> model-data
               (sim-engine/initial-snapshot starting-bucket {} [evt1])
               (sim-rc/define-resource nil nil :m1 {})
               (sim-rc/define-resource nil nil :m2 {})
               (sim-rc/define-resource nil nil :m3 {})
               (sim-rc/define-resource nil nil :m4 {}))
           ::sim/sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)
                                             (sim-ordering/types [:CE :PS :IS :MP :OS :MT :PT])
                                             (sim-ordering/fields ::product))
           ::sim/event-registry (event-types model-data
                                             (opt-prng/prng #:auto-opti{:prng-name :xoroshiro128
                                                                        :seed (::seed
                                                                               model-data)})))))

(deftest assembly-test
  (is (= (let [{::sim/keys [routes max-nb-entity]} model-data
               nb-operations (-> routes
                                 first
                                 second
                                 count)
               nb-events-for-operations (* 4 nb-operations) ;; Each operation has IS, MP, OS and MT
               w-starting-and-ending (+ 2 nb-events-for-operations 1) ;; Each entity starts with CE and a MT and ends with PT
              ]
           (* max-nb-entity w-starting-and-ending))
         (-> (-> model-data
                 create-model
                 sim-engine/run)
             ::sim/past-events
             count))))

(ns auto-sim.production.machine-test
  (:require
   [auto-sim                    :as-alias sim]
   [auto-sim.production.machine :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def event
  #::sim{:entity-id :e1
         :type :start})

(defn- event-return
  [entity-state]
  #::sim{:state #::sim{:entity {:e1 #::sim{:created 0
                                           :living 0
                                           :entity-state entity-state}}}})

(deftest infinite-capacity-test
  (is (= [#::sim{:type :end
                 :entity-id :e1
                 :bucket 13
                 :route-id :r1
                 :current-operation {:m :m1
                                     :pt 3}}]
         (-> (event-return #::sim{:route-id :r1
                                  :current-operation {:m :m1
                                                      :pt 3}})
             (sut/infinite-capacity event 10 {::sim/type :end} :pt)
             ::sim/future-events))
      "The end event is scheduled at the current bucket plus the duration of the current operation")
  (is (= {::sim/errors [#::sim{:why :current-operation-is-nil}]}
         (-> (event-return #::sim{:route-id :r1})
             (sut/infinite-capacity event 10 {::sim/type :end} :pt)
             (select-keys [::sim/errors ::sim/future-events])))
      "Without current operation, nothing is scheduled and an error is added")
  (doseq [pt [0 -2 nil :a]]
    (is (= [:buckets-cant-be-calculated]
           (-> (event-return #::sim{:current-operation {:m :m1
                                                        :pt pt}})
               (sut/infinite-capacity event 10 {::sim/type :end} :pt)
               ::sim/errors
               (->> (mapv ::sim/why))))
        "A duration that is not a strictly positive number schedules nothing and adds an error"))
  (is (nil? (-> (event-return #::sim{:current-operation {:m :m1
                                                         :pt 0}})
                (sut/infinite-capacity event 10 {::sim/type :end} :pt)
                ::sim/future-events))
      "Nothing is scheduled on an error"))

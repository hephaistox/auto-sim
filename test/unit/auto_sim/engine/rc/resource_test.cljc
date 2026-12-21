(ns auto-sim.engine.rc.resource-test
  (:require
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.rc.preemption-policy    :refer [no-preemption]]
   [auto-sim.engine.rc.resource             :as sut]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo]]))

(deftest defaulting-values-test
  (is (= #::sim{:capacity 1
                :consumption {}
                :queue []
                :renewable? true}
         (sut/defaulting-values nil))
      "A purely defaulted value resource")
  (is (= #::sim{:capacity 1
                :consumption {}
                :queue []
                :renewable? true
                :other-keys :are-allowed}
         (sut/defaulting-values #::sim{:other-keys :are-allowed}))
      "Other data are kept"))

(deftest nb-consumed-capacity-test
  (testing "With no currently seized resource, there is no consumed resource"
    (is (zero? (sut/nb-consumed-resources nil)))
    (is (zero? (sut/nb-consumed-resources #::sim{:queue []}))))
  (is (= 1 (sut/nb-consumed-resources #::sim{:consumption {:a {:a :b}}}))
      "When there is one currently seized resource")
  (is (= 8
         (sut/nb-consumed-resources #::sim{:consumption {:uuid-1 {::sim/consumption-quantity 3}
                                                         :uuid-2 {::sim/consumption-quantity 5}}}))
      "Currently seized are summed up"))

(deftest nb-available-resources-test
  (is (= 7 (sut/nb-available-resources #::sim{:capacity 7}))
      "With no currently seized, all the capacity is available")
  (is
   (= 9
      (sut/nb-available-resources #::sim{:capacity 17
                                         :consumption {#uuid "33497220-f844-11ee-9fa1-17acea14e9df"
                                                       {::sim/event #::sim{:type ::c
                                                                           :date 11}
                                                        ::sim/consumption-quantity 3}
                                                       #uuid "33497220-f844-11ee-9fa1-17acea14e9de"
                                                       {:sim/event #::sim{:type ::d
                                                                          :date 19}
                                                        ::sim/consumption-quantity 5}}}))
   "Currently seized events are deduced from capacity, their seized quantity is taken into account")
  (is (zero? (sut/nb-available-resources #::sim{:capacity 8
                                                :consumption
                                                {#uuid "33497220-f844-11ee-9fa1-17acea14e9df"
                                                 {::sim/event #::sim{:type ::c
                                                                     :date 11}
                                                  ::sim/consumption-quantity 3}
                                                 #uuid "33497220-f844-11ee-9fa1-17acea14e9de"
                                                 {::sim/event #::sim{:type ::d
                                                                     :date 19}
                                                  ::sim/consumption-quantity 5}}}))
      "If all resources are used, zero are available")
  (is (zero? (sut/nb-available-resources #::sim{:capacity 7
                                                :consumption
                                                {#uuid "33497220-f844-11ee-9fa1-17acea14e9df"
                                                 {::sim/event #::sim{:type ::c
                                                                     :date 11}
                                                  ::sim/consumption-quantity 3}
                                                 #uuid "33497220-f844-11ee-9fa1-17acea14e9de"
                                                 {::sim/event #::sim{:type ::d
                                                                     :date 19}
                                                  ::sim/consumption-quantity 5}}}))
      "If more than all resources are used, zero are available"))

(deftest seize-test
  (testing "Seizing with enough capacity is consuming all resources"
    (is (= #::sim{:entity-id :entity-uuid
                  :priority :medium
                  :consumption-quantity 9}
           (let [res (sut/seize #::sim{:capacity 13}
                                #::sim{:entity-id :entity-uuid}
                                9
                                :medium
                                #::sim{:a :b})
                 {:keys [consumption-uuid resource]} res]
             (get-in resource [::sim/consumption consumption-uuid])))
        "Seizing one resource with enough capacity available")
    (is (= #::sim{:entity-id :entity-uuid
                  :priority :medium
                  :consumption-quantity 9}
           (let [res (sut/seize #::sim{:capacity 9}
                                #::sim{:entity-id :entity-uuid}
                                9
                                :medium
                                #::sim{:a :b})
                 {:keys [consumption-uuid resource]} res]
             (get-in resource [::sim/consumption consumption-uuid])))
        "Seizing one resource with the exact capacity available")
    (is (= #::sim{:entity-id :entity-uuid
                  :priority :medium
                  :consumption-quantity 1}
           (let [res (sut/seize #::sim{} #::sim{:entity-id :entity-uuid} 1 :medium #::sim{:a :b})
                 {:keys [consumption-uuid resource]} res]
             (get-in resource [::sim/consumption consumption-uuid])))
        "No capacity defined for the resource is defaulted to 1")
    (is (= {:resource {}
            :errors [#::sim{:why :consumption-quantity-wrong
                            :resource {}
                            :consumption-quantity -1}]}
           (sut/seize #::sim{} #::sim{:entity-id :entity-uuid} -1 :medium #::sim{:a :b}))
        "Errors are returned"))
  (testing "Seizing with missing capacity returns `nil` consumption and adds it to the queue."
    (is (= {:resource #::sim{:capacity 0
                             :queue [#::sim{:event #::sim{:a :b
                                                          :entity-id :entity-uuid}
                                            :priority :high
                                            :consumption-quantity 1}]}}
           (sut/seize #::sim{:capacity 0} #::sim{:entity-id :entity-uuid} 1 :high #::sim{:a :b}))
        "A resource with zero capacity is queueing all events")
    (is (= {:resource #::sim{:capacity 12}
            :errors [#::sim{:why :consumption-quantity-wrong
                            :resource #::sim{:capacity 12}
                            :consumption-quantity -20}]}
           (sut/seize #::sim{:capacity 12} #::sim{:entity-id :entity-uuid} -20 :high #::sim{:a :b}))
        "An error is seizing is returned.")
    (is (= {:resource #::sim{:capacity 12
                             :queue [#::sim{:event #::sim{:a :b
                                                          :entity-id :entity-uuid}
                                            :priority :high
                                            :consumption-quantity 20}]}}
           (sut/seize #::sim{:capacity 12} #::sim{:entity-id :entity-uuid} 20 :high #::sim{:a :b}))
        "A too high capacity required is queueing all events")
    (is (= [[:event-miss-entity-id] nil]
           (let [{:keys [resource errors]} (sut/seize #::sim{:capacity 0} {} 1 :high #::sim{:a :b})]
             [(mapv ::sim/why errors) (::sim/queue resource)]))
        "An event without entity is not queued")
    (is (= [[:queuing-an-empty-event] nil]
           (let [{:keys [resource errors]}
                 (sut/seize #::sim{:capacity 0} #::sim{:entity-id :entity-uuid} 1 :high {})]
             [(mapv ::sim/why errors) (::sim/queue resource)]))
        "An empty event is not queued")))

(deftest dispose-consumption-uuid-test
  (is (= {:resource {}
          :errors [#::sim{:why :consumption-uuid-does-not-exist
                          :resource {}
                          :consumption-uuid :foo}]}
         (sut/dispose-consumption-uuid {} fifo :foo))
      "A non existing consumption uuid documents an error")
  (let [{:keys [resource events errors]}
        (-> #::sim{:queue [#::sim{:event {:a :b
                                          ::sim/entity-id :entity-2}}]
                   :capacity 14
                   :consumption {:uuid-stub #::sim{:consumption-quantity 12}}}
            (sut/dispose-consumption-uuid fifo :uuid-stub))]
    (is (= [#::sim{:event {:a :b
                           ::sim/entity-id :entity-2}}]
           events)
        "Consumption is removed from the resource, events returned in the `events` keyword")
    (is (= [#::sim{:entity-id :entity-2
                   :priority nil
                   :consumption-quantity 1}]
           (vals (::sim/consumption resource)))
        "The unqueued event seizes its items, 1 by default")
    (is (= [] (::sim/queue resource)))
    (is (nil? errors))))

(deftest dispose-test
  (is (= {:errors [#::sim{:why :resource-dont-have-capacity
                          :capacity nil}]}
         (sut/dispose {} :entity-id-stub (sim-rc-consumption/compare-by-order []) fifo 1))
      "Disposing a non-existing resource is noop on the resource and documents an error")
  (is (= {:errors [#::sim{:why :cant-dispose-quantity
                          :capacity 20
                          :quantity-to-dispose 1
                          :entity-id :entity-id-stub
                          :quantity 1}]}
         (sut/dispose #::sim{:capacity 20
                             :consumption {}
                             :queue []}
                      :entity-id-stub
                      (sim-rc-consumption/compare-by-order [])
                      fifo
                      1))
      "When too much is disposed, an error is documented")
  (is (= {:resource #::sim{:capacity 20
                           :consumption {}
                           :queue []}
          :events nil}
         (-> #::sim{:capacity 20
                    :consumption {:consumption-uuid-stub #::sim{:consumption-quantity 1
                                                                :entity-id :entity-id-stub}}
                    :queue []}
             (sut/dispose :entity-id-stub (sim-rc-consumption/compare-by-order []) fifo 1)))
      "Dispose the last consumption, no other event is pending")
  (is (= {:resource #::sim{:capacity 20
                           :consumption {:consumption-uuid-stub #::sim{:consumption-quantity 7
                                                                       :entity-id :entity-id-stub}}
                           :queue []}
          :events nil}
         (-> #::sim{:capacity 20
                    :consumption {:consumption-uuid-stub #::sim{:consumption-quantity 10
                                                                :entity-id :entity-id-stub}}
                    :queue []}
             (sut/dispose :entity-id-stub (sim-rc-consumption/compare-by-order []) fifo 3)))
      "Dispose a part of a consumption, so a part of that consumption remains")
  (let [{:keys [resource events]}
        (sut/dispose #::sim{:capacity 20
                            :consumption {:consumption-stub #::sim{:entity-id :entity-1
                                                                   :consumption-quantity 13}}
                            :queue [#::sim{:event {:a :b
                                                   ::sim/entity-id :entity-2}
                                           :consumption-quantity 12}]}
                     :entity-1
                     (sim-rc-consumption/compare-by-order [])
                     fifo
                     13)]
    (is (= [#::sim{:event {:a :b
                           ::sim/entity-id :entity-2}
                   :consumption-quantity 12}]
           events)
        "Dispose an event, another in the queue is to be executed.")
    (is (= [#::sim{:entity-id :entity-2
                   :priority nil
                   :consumption-quantity 12}]
           (vals (::sim/consumption resource)))
        "The unqueued event seizes its items")))

(deftest dispose-seize-test
  (is (= {:resource #::sim{:consumption {}
                           :capacity 1
                           :last-consumption-id 1
                           :queue [#::sim{:event #::sim{:a :b2
                                                        :entity-id :entity-uuid}
                                          :priority :high
                                          :consumption-quantity 2}
                                   #::sim{:event #::sim{:a :b3
                                                        :entity-id :entity-uuid}
                                          :priority :high
                                          :consumption-quantity 3}]}
          :events []}
         (-> #::sim{:capacity 1}
             (sut/seize #::sim{:entity-id :entity-uuid} 1 :high #::sim{:a :b1})
             :resource
             (sut/seize #::sim{:entity-id :entity-uuid} 2 :high #::sim{:a :b2})
             :resource
             (sut/seize #::sim{:entity-id :entity-uuid} 3 :high #::sim{:a :b3})
             :resource
             (sut/dispose :entity-uuid (sim-rc-consumption/compare-by-order []) fifo 1)))
      "Disposing 1 which is not enough for next event")
  (is
   (= {:events [#::sim{:event #::sim{:a :b2
                                     :entity-id :entity-uuid}
                       :priority :high
                       :consumption-quantity 2}]
       :consumption [#::sim{:entity-id :entity-uuid
                            :priority :high
                            :consumption-quantity 2}]
       :queue [#::sim{:event #::sim{:a :b3
                                    :entity-id :entity-uuid}
                      :priority :high
                      :consumption-quantity 3}]}
      (-> #::sim{:capacity 2}
          (sut/seize #::sim{:entity-id :entity-uuid} 1 :high #::sim{:a :b1})
          :resource
          (sut/seize #::sim{:entity-id :entity-uuid} 2 :high #::sim{:a :b2})
          :resource
          (sut/seize #::sim{:entity-id :entity-uuid} 3 :high #::sim{:a :b3})
          :resource
          (sut/dispose :entity-uuid (sim-rc-consumption/compare-by-order []) fifo 1)
          ((fn [{:keys [events resource]}]
             {:events events
              :consumption (vals (::sim/consumption resource))
              :queue (vec (::sim/queue resource))}))))
   "There is 1 capacity left, and 1 disposed, which is enough for the next one, which seizes its items"))

(deftest update-capacity-test
  (is (= {:resource #::sim{:capacity 7
                           :queue []}
          :events nil}
         (sut/update-capacity {} no-preemption fifo 7)
         (sut/update-capacity nil no-preemption fifo 7)
         (sut/update-capacity #::sim{:capacity 5} no-preemption fifo 7))
      "Empty resource is updated to 7")
  (is (= 14
         (-> #::sim{:capacity 1}
             (sut/update-capacity no-preemption fifo 14)
             :resource
             ::sim/capacity))
      "A resource is updated with the `new-capacity`")
  (is (= {:resource #::sim{:capacity 12
                           :queue []}
          :events nil}
         (sut/update-capacity #::sim{:capacity 5} no-preemption fifo 12))
      "Preemption is defaulted to no-preemption")
  (is (= {:resource #::sim{:capacity 2}
          :preempts []}
         (sut/update-capacity #::sim{:capacity 5} no-preemption fifo 2))
      "A decrease is stored, and the preemption policy is called"))

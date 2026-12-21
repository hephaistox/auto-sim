(ns auto-sim.engine.rc.resource.queue-test
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim                             :as-alias sim]
   [auto-sim.engine.rc.resource.queue    :as sut]
   [auto-sim.engine.rc.unqueueing-policy :refer [fifo lifo]]))

(deftest queue-event-test
  (is (= {:resource nil
          :errors [#::sim{:why :queuing-an-empty-event
                          :resource nil
                          :consumption-quantity 1
                          :priority :low
                          :event {}}]}
         (sut/queue-event nil {} 1 :low))
      "Empty events are not queued")
  (is (= {:resource nil
          :errors [#::sim{:why :consumption-quantity-wrong
                          :resource nil
                          :consumption-quantity -1
                          :priority :low
                          :event {::sim/type :a}}]}
         (sut/queue-event nil {::sim/type :a} -1 :low))
      "Wrong consumption-quantity are not queued")
  (is (= {:resource #::sim{:queue [#::sim{:event #::sim{:type :a
                                                        :bucket 1}
                                          :priority :low
                                          :consumption-quantity 13}]
                           :resource-name ::test}}
         (sut/queue-event #::sim{:resource-name ::test}
                          #::sim{:type :a
                                 :bucket 1}
                          13
                          :low))
      "Successfully queuing an event in an empty queue.")
  (is (= 3
         (-> (sut/queue-event #::sim{:resource-name ::test
                                     :queue [:stub1 :stub2]}
                              #::sim{:type :a
                                     :bucket 1}
                              13
                              :low)
             :resource
             ::sim/queue
             count))
      "Further events are queued"))

(deftest queue-after-unqueue-test
  (let [element (fn [id]
                  #::sim{:event {:id id}
                         :priority :low
                         :consumption-quantity 1})
        queue-after (fn [policy]
                      (-> {::sim/queue (mapv element [:a :b :c])}
                          (sut/unqueue-event 1 policy)
                          :resource
                          (sut/queue-event {:id :d} 1 :low)
                          (get-in [:resource ::sim/queue])
                          (->> (mapv (comp :id ::sim/event)))))]
    (is (= [:b :c :d] (queue-after fifo)) "The event queued after an unqueuing is the last one")
    (is (= [:a :b :d] (queue-after lifo)) "Whatever the policy")))

(deftest unqueue-event-test
  (is (= {:resource #::sim{:queue []}} (sut/unqueue-event {::sim/queue []} 1 fifo))
      "Unqueue an empty queue is noop")
  (is
   (= {:unqueued []
       :resource #::sim{:queue [{:a 2}]}}
      (sut/unqueue-event #::sim{:queue [{:a 2}]} 0 fifo))
   "If unqueue is triggered with a zero or negative availability, it is not modifying the resource")
  (is (= {:unqueued [#::sim{:event #::sim{:type :a
                                          :bucket 1}
                            :consumption-quantity 2}]
          :resource #::sim{:queue [#::sim{:event #::sim{:type :b
                                                        :bucket 2}
                                          :consumption-quantity 2}]}}
         (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                                :bucket 1}
                                                  :consumption-quantity 2}
                                           #::sim{:event #::sim{:type :b
                                                                :bucket 2}
                                                  :consumption-quantity 2}]}
                            2
                            fifo))
      "With FIFO, the first met event in the queue is released.")
  (is (= {:unqueued []
          :resource #::sim{:queue [#::sim{:event #::sim{:type :a
                                                        :bucket 1}
                                          :consumption-quantity 2}
                                   #::sim{:event #::sim{:type :b
                                                        :bucket 2}
                                          :consumption-quantity 2}]}}
         (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                                :bucket 1}
                                                  :consumption-quantity 2}
                                           #::sim{:event #::sim{:type :b
                                                                :bucket 2}
                                                  :consumption-quantity 2}]}
                            1
                            fifo))
      "If the released quantity is not enough, no event is returned")
  (is
   (= {:unqueued []
       :resource #::sim{:queue [#::sim{:event #::sim{:type :a
                                                     :bucket 1}
                                       :consumption-quantity 2}
                                #::sim{:event #::sim{:type :b
                                                     :bucket 2}
                                       :consumption-quantity 1}]}}
      (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                             :bucket 1}
                                               :consumption-quantity 2}
                                        #::sim{:event #::sim{:type :b
                                                             :bucket 2}
                                               :consumption-quantity 1}]}
                         1
                         fifo))
   "If the released quantity is not enough, no event is returned. Even if a further event is matching, unqueuing policy is more important")
  (is (= {:unqueued [#::sim{:event #::sim{:type :a
                                          :bucket 1}
                            :consumption-quantity 2}
                     #::sim{:event #::sim{:type :b
                                          :bucket 2}
                            :consumption-quantity 1}]
          :resource #::sim{:queue []}}
         (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                                :bucket 1}
                                                  :consumption-quantity 2}
                                           #::sim{:event #::sim{:type :b
                                                                :bucket 2}
                                                  :consumption-quantity 1}]}
                            100
                            fifo))
      "When quantity is big enough, all events are released.")
  (is (= {:unqueued [#::sim{:event #::sim{:type :a
                                          :bucket 1}
                            :consumption-quantity 2}
                     #::sim{:event #::sim{:type :b
                                          :bucket 2}
                            :consumption-quantity 1}]
          :resource #::sim{:queue []}}
         (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                                :bucket 1}
                                                  :consumption-quantity 2}
                                           #::sim{:event #::sim{:type :b
                                                                :bucket 2}
                                                  :consumption-quantity 1}]}
                            3
                            fifo))
      "Available quantity is matching exactly the sum of released quantity")
  (is (= {:unqueued [#::sim{:event #::sim{:type :a
                                          :bucket 0}}]
          :resource {::sim/queue []}}
         (sut/unqueue-event #::sim{:queue [#::sim{:event #::sim{:type :a
                                                                :bucket 0}}]}
                            1
                            fifo))
      "Unqueue can drop the last element and returns an empty queue"))


(deftest assembly
  (is (= {:unqueued [#::sim{:event {:event :a}
                            :priority :high
                            :consumption-quantity 1}]
          :resource #::sim{:queue []}}
         (-> (sut/queue-event {} {:event :a} 1 :high)
             :resource
             (sut/unqueue-event 1 fifo)))
      "Unqueue returns the element if the quantity is matching")
  (is (= {:unqueued [#::sim{:event {:a :b}
                            :priority :high
                            :consumption-quantity 17}]
          :resource {::sim/queue [#::sim{:event {:a :c}
                                         :priority :high
                                         :consumption-quantity 19}
                                  #::sim{:event {:d :b}
                                         :priority :high
                                         :consumption-quantity 11}]}}
         (-> {}
             (sut/queue-event {:a :b} 17 :high)
             :resource
             (sut/queue-event {:a :c} 19 :high)
             :resource
             (sut/queue-event {:d :b} 11 :high)
             :resource
             (sut/unqueue-event 17 fifo)))
      "Unqueue is exactly matching the first element")
  (is (= {:unqueued [#::sim{:event {:a :b}
                            :priority :high
                            :consumption-quantity 1}
                     #::sim{:event {:d :b}
                            :priority :high
                            :consumption-quantity 2}]
          :resource #::sim{:queue []}}
         (-> {}
             (sut/queue-event {:a :b} 1 :high)
             :resource
             (sut/queue-event {:d :b} 2 :high)
             :resource
             (sut/unqueue-event 5 fifo)))
      "Unqueue all events")
  (is (= {:unqueued []
          :resource #::sim{:queue [#::sim{:event {:a :b}
                                          :priority :high
                                          :consumption-quantity 10}
                                   #::sim{:event {:d :b}
                                          :priority :high
                                          :consumption-quantity 20}]}}
         (-> {}
             (sut/queue-event {:a :b} 10 :high)
             :resource
             (sut/queue-event {:d :b} 20 :high)
             :resource
             (sut/unqueue-event 5 fifo)))
      "No event is released if available capacity is less than what is seized")
  (is (= {:unqueued [#::sim{:event {:a :b}
                            :priority :high
                            :consumption-quantity 1}
                     #::sim{:event {:d :b}
                            :priority :high
                            :consumption-quantity 2}]
          :resource #::sim{:queue []}}
         (-> {}
             (sut/queue-event {:a :b} 1 :high)
             :resource
             (sut/queue-event {:d :b} 2 :high)
             :resource
             (sut/unqueue-event 3 fifo)))
      "unqueue exactly the expected capacity of two events"))

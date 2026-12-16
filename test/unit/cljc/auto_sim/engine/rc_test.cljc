(ns auto-sim.engine.rc-test
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.rc                      :as sut]
   [auto-sim.engine.rc.preemption-policy    :refer [no-preemption]]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.unqueueing-policy    :refer [fifo]]))

(deftest define-resource-test
  (is (= {::sim/state {::sim/resource {:foo #::sim{:resource :content
                                                   :capacity 1
                                                   :consumption {}
                                                   :queue []
                                                   :renewable? true}}}}
         (sut/define-resource {} nil 0 :foo #::sim{:resource :content}))))

(deftest seize-test
  (is (= {::sim/errors [#::sim{:why :resource-not-found
                               :resource-name :auto-sim.engine.rc-test/test
                               :quantity 1
                               :possible-resources []}]}
         (sut/seize {} nil 3 ::test 1 {} :high))
      "If the `resource-name` is not already defined in the `state`, the seizing is noop")
  (is
   (= #::sim{:state {::sim/resource {::test #::sim{:capacity 1
                                                   :consumption {}
                                                   :queue [#::sim{:event {:event :seizing
                                                                          ::sim/entity-id
                                                                          :entity-id-stub}
                                                                  :priority :high
                                                                  :consumption-quantity 2}]
                                                   :renewable? true}}}}
      (-> {}
          (sut/define-resource nil 0 ::test {})
          (sut/seize {::sim/entity-id :entity-id-stub} 3 ::test 2 {:event :seizing} :high)))
   "Seizing an non-available resource postpones the event execution. So it is in the queue and not in the future-events")
  (is
   (= #::sim{:state {::sim/resource {::test #::sim{:capacity 3
                                                   :consumption {1 #::sim{:entity-id :uuid-1
                                                                          :consumption-quantity 2
                                                                          :priority :high}}
                                                   :last-consumption-id 1
                                                   :queue []
                                                   :renewable? true}}}
             :future-events [#::sim{:type :a
                                    :bucket 3
                                    :entity-id :uuid-1}]}
      (-> {}
          (sut/define-resource nil nil ::test {::sim/capacity 3})
          (sut/seize {::sim/entity-id :uuid-1} 3 ::test 2 #::sim{:type :a} :high)))
   "When seizing an available resource, the state stores that consumption, and the event is scheduled now."))

(deftest dispose-test
  (is
   (=
    {::sim/errors [#::sim{:why :resource-not-found
                          :resource-name :auto-sim.engine.rc-test/non-existing-resource
                          :quantity 3}]}
    (->
      {}
      (sut/dispose nil 7 ::non-existing-resource 3 fifo (sim-rc-consumption/compare-by-order []))))
   "Disposing a non existing resource is noop")
  (is (= #::sim{:state #::sim{:resource {::test #::sim{:capacity 3
                                                       :consumption {}
                                                       :queue []
                                                       :renewable? true}}}
                :errors [#::sim{:why :cant-dispose-quantity
                                :capacity 3
                                :consumption-uuid nil
                                :quantity 3
                                :quantity-to-dispose 3}]}
         (-> {}
             (sut/define-resource nil nil ::test {::sim/capacity 3})
             (sut/dispose nil 7 ::test 3 fifo (sim-rc-consumption/compare-by-order []))))
      "Disposing more than what is seized")
  (is (= #::sim{:state {::sim/resource {::test #::sim{:capacity 3
                                                      :consumption {}
                                                      :last-consumption-id 1
                                                      :queue []
                                                      :renewable? true}}}
                :future-events [{:event :a
                                 ::sim/entity-id :entity-1
                                 ::sim/bucket 0}]}
         (-> {}
             (sut/define-resource nil nil ::test {::sim/capacity 3})
             (sut/seize {::sim/entity-id :entity-1} 0 ::test 3 {:event :a} :high)
             (sut/dispose nil 7 ::test 3 fifo (sim-rc-consumption/compare-by-order []))))
      "Disposing exactly what is seized")
  (is (= 2
         (-> {}
             (sut/define-resource nil nil ::test {::sim/capacity 5})
             (sut/seize {::sim/entity-id :entity-1} 0 ::test 5 {:event :a} :high)
             (sut/dispose nil 7 ::test 3 fifo (sim-rc-consumption/compare-by-order []))
             (sut/nb-consumed-resources nil nil ::test)))
      "Disposing a part of what is seized")
  (is (= [{:event :a
           ::sim/entity-id :entity-1
           ::sim/bucket 0}
          {:event :b
           ::sim/entity-id :entity-2
           ::sim/bucket 7}]
         (-> {}
             (sut/define-resource nil nil ::test {::sim/capacity 5})
             (sut/seize {::sim/entity-id :entity-1} 0 ::test 5 {:event :a} :high)
             (sut/seize {::sim/entity-id :entity-2} 1 ::test 2 {:event :b} :high)
             (sut/dispose nil 7 ::test 3 fifo (sim-rc-consumption/compare-by-order []))
             ::sim/future-events
             vec))
      "Disposing a resource with blocked events release them, at the disposing bucket"))

(deftest update-capacity-test
  (is (= {::sim/errors [#::sim{:why :resource-not-found
                               :resource-name :auto-sim.engine.rc-test/test
                               :new-capacity 7}]}
         (-> {}
             (sut/update-capacity {::sim/entity-id :entity-1} 2 ::test 7 no-preemption fifo)))
      "Non existing resource are documented as an error")
  (is (= #::sim{:state #::sim{:resource {::test #::sim{:capacity 7
                                                       :consumption {}
                                                       :renewable? true
                                                       :queue []}}}}
         (-> {}
             (sut/define-resource nil nil ::test {::sim/capacity 3})
             (sut/update-capacity #::sim{:resource {::test #::sim{:capacity 5
                                                                  :queue []}}}
                                  []
                                  ::test
                                  7
                                  no-preemption
                                  fifo)))
      "Existing resource is updated"))


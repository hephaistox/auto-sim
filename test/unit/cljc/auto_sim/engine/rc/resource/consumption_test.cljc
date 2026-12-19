(ns auto-sim.engine.rc.resource.consumption-test
  (:require
   [auto-sim                                :as-alias sim]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim.engine.rc.resource.consumption :as sut]))

(deftest start-test
  (is (= {:resource {}
          :errors [#::sim{:why :event-miss-entity-id
                          :consumption-quantity nil}]}
         (sut/start nil nil nil :a))
      "An event with no entity-id is documented as an error")
  (is (= {:resource {}
          :errors [#::sim{:why :consumption-quantity-wrong
                          :resource nil
                          :consumption-quantity nil}]}
         (sut/start nil {::sim/entity-id :entity-uuuid} nil :a))
      "A wrong consumption quantity is documented as an error")
  (is
   (= {:consumption-uuid 1
       :resource #::sim{:last-consumption-id 1
                        :consumption {1 #::sim{:entity-id :entity-uuid
                                               :priority :a
                                               :consumption-quantity 1}}}}
      (sut/start {}
                 #::sim{:a :b
                        :entity-id :entity-uuid}
                 1
                 :a))
   "The consumption stores `entity-id` and `consumption-quantity` under the next id of the counter of the resource (#63)")
  (is (= [1 2]
         (let [{:keys [resource]} (sut/start {} #::sim{:entity-id :e1} 1 :a)]
           [(get resource ::sim/last-consumption-id)
            (:consumption-uuid (sut/start resource #::sim{:entity-id :e2} 1 :a))]))
      "Consumption ids follow the counter of the resource"))

(deftest ended-test
  (is (= {:resource #::sim{:consumption {}}}
         (sut/ended #::sim{:consumption {#uuid "33497220-f844-11ee-9fa1-17acea14e9df"
                                         #::sim{:entity-id :entity-uuid
                                                :consumed-quantity 3}}}
                    #uuid "33497220-f844-11ee-9fa1-17acea14e9df"))
      "An event that has been successfully removed is not the consumption list anymore")
  (is (let [resource #::sim{:consumption {#uuid "33497220-f844-11ee-9fa1-17acea14e9df"
                                          #::sim{:event {:a :b}
                                                 :consumed-quantity 3}}}]
        (= {:resource resource
            :errors [#::sim{:why :consumption-uuid-does-not-exist
                            :resource resource
                            :consumption-uuid #uuid "33497220-f844-11ee-9fa1-17acea14e8ee"}]}
           (sut/ended resource #uuid "33497220-f844-11ee-9fa1-17acea14e8ee")))
      "A non existing consumption-uuid does not modify the resource but returns an error"))

(deftest compare-by-order-test
  (is (neg? ((sut/compare-by-order [:a :b]) :a :b)) "a is before b -> negative value")
  (is (pos? ((sut/compare-by-order [:a :b]) :b :a)) "b is before a -> positive value")
  (is (zero? ((sut/compare-by-order [:a :b]) :b :b)) "b equals b -> zero")
  (is (pos? ((sut/compare-by-order [:a :b]) :unlisted :b)) "unlisted is after the listed ones")
  (is (pos? ((sut/compare-by-order [:a :b]) nil :unlisted)) "nil is the last one")
  (is (zero? ((sut/compare-by-order [:a :b]) nil nil)) "nil equals nil -> zero"))

(deftest consumption-by-priority-test
  (is (= [#::sim{:entity-id :entity-uuid
                 :priority :a
                 :consumption-quantity 1}
          #::sim{:entity-id :entity-uuid
                 :priority :b
                 :consumption-quantity 2}]
         (mapv second
               (-> (sut/start {}
                              #::sim{:a :b
                                     :entity-id :entity-uuid}
                              1
                              :a)
                   :resource
                   (sut/start #::sim{:c :d
                                     :entity-id :entity-uuid}
                              2
                              :b)
                   :resource
                   (sut/consumption-by-priority :entity-uuid (sut/compare-by-order [:a :b])))))
      "Returns `a` first as the order is describing")
  (is (= [#::sim{:entity-id :entity-uuid
                 :priority :b
                 :consumption-quantity 2}
          #::sim{:entity-id :entity-uuid
                 :priority :a
                 :consumption-quantity 1}]
         (mapv second
               (-> (sut/start {}
                              #::sim{:a :b
                                     :entity-id :entity-uuid}
                              1
                              :a)
                   :resource
                   (sut/start #::sim{:c :d
                                     :entity-id :entity-uuid}
                              2
                              :b)
                   :resource
                   (sut/consumption-by-priority :entity-uuid (sut/compare-by-order [:b :a])))))
      "Returns `b` first as the order is describing"))

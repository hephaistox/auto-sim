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
   (= {:consumption-uuid :uuid-stub
       :resource #::sim{:consumption {:uuid-stub #::sim{:entity-id :entity-uuid
                                                        :priority :a
                                                        :consumption-quantity 1}}}}
      (let [{:keys [consumption-uuid resource]} (sut/start {}
                                                           #::sim{:a :b
                                                                  :entity-id :entity-uuid}
                                                           1
                                                           :a)]
        {:consumption-uuid :uuid-stub
         :resource (update resource
                           ::sim/consumption
                           update-keys
                           (fn [k] (if (= k consumption-uuid) :uuid-stub k)))}))
   "The consumption stores `entity-id` and `consumption-quantity` under the generated `consumption-uuid`"))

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
  (is (zero? ((sut/compare-by-order [:a :b]) :b :b)) "b equals b -> zero"))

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
                   (sut/consumption-by-priority (sut/compare-by-order [:a :b])))))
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
                   (sut/consumption-by-priority (sut/compare-by-order [:b :a])))))
      "Returns `b` first as the order is describing"))

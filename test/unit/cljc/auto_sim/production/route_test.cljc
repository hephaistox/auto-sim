(ns auto-sim.production.route-test
  (:require
   [auto-sim                  :as-alias sim]
   [auto-sim.production.route :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def routes
  {:r1 [{:m :m1
         :pt 3}
        {:m :m2
         :pt 5}]
   :r2 [{:m :m2
         :pt 1}]})

(def event
  #::sim{:entity-id :e1
         :type :a})

(defn- event-return
  "An `event-return` whose state holds the entity `:e1` with `entity-state`."
  [entity-state]
  #::sim{:state #::sim{:entity {:e1 #::sim{:created 0
                                           :living 0
                                           :entity-state entity-state}}}})

(deftest entity-data-test
  (is (= #::sim{:route-id :r1
                :route [{:m :m1
                         :pt 3}
                        {:m :m2
                         :pt 5}]}
         (sut/entity-data routes :r1))
      "An entity created for a route gets the route id and its operations"))

(deftest next-op-test
  (is (= #::sim{:route-id :r1
                :route [{:m :m2
                         :pt 5}]
                :current-operation {:m :m1
                                    :pt 3}}
         (let [er (event-return (sut/entity-data routes :r1))]
           (-> er
               (sut/next-op event 0 (sut/get-route er event 0))
               (get-in [::sim/state ::sim/entity :e1 ::sim/entity-state]))))
      "The first remaining operation becomes the current one and leaves the remaining route"))

(deftest get-route-test
  (is (= [{:m :m2
           :pt 1}]
         (sut/get-route (event-return (sut/entity-data routes :r2)) event 0))
      "The remaining route is returned")
  (is (nil? (sut/get-route (event-return #::sim{:route-id :r2
                                                :route []})
                           event
                           0))
      "An empty remaining route answers that there is no route left"))

(deftest current-operation-test
  (is (= {:m :m1
          :pt 3}
         (sut/current-operation (event-return #::sim{:current-operation {:m :m1
                                                                         :pt 3}})
                                event
                                0))
      "The current operation of the entity of the event"))

(deftest schedule-test
  (is (= [#::sim{:type :end
                 :entity-id :e1
                 :bucket 7
                 :route-id :r1
                 :current-operation {:m :m1
                                     :pt 3}}]
         (-> (event-return #::sim{:route-id :r1
                                  :route []
                                  :current-operation {:m :m1
                                                      :pt 3}})
             (sut/schedule event 4 {::sim/type :end} 7)
             ::sim/future-events))
      "The scheduled event copies the route id and the current operation of the entity"))

(deftest machines-test
  (is (= #{:m1 :m2} (set (sut/machines {::sim/routes routes})))
      "The distinct machines cited by the routes")
  (is (= 2 (count (sut/machines {::sim/routes routes}))) "Each machine is listed once"))

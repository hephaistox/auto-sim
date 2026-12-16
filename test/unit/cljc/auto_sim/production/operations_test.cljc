(ns auto-sim.production.operations-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.production.operations :as sut]
   [auto-sim.production.route      :as sim-route]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def open-shop
  "A second implementation, of a different nature: every remaining operation is possible, in any order, but only one at
  a time: none is possible while an operation is running."
  (reify
   sut/PossibleOperations
     (possible [_ entity-state]
       (if (::sim/current-operation entity-state) [] (vec (sort-by :m (::remaining entity-state)))))
     (started [_ entity-state operation]
       (-> entity-state
           (update ::remaining disj operation)
           (assoc ::sim/current-operation operation)))
     (ended [_ entity-state _operation] (dissoc entity-state ::sim/current-operation))))

(def event #::sim{:entity-id :e1})

(defn- event-return
  [entity-state]
  #::sim{:state #::sim{:entity {:e1 #::sim{:created 0
                                           :living 0
                                           :entity-state entity-state}}}})

(defn- run-all
  "Starts, one after the other, the first possible operation, until none is left. Returns the started operations."
  [port entity-state]
  (loop [er (event-return entity-state)
         started []
         bucket 0]
    (if-let [operation (first (sut/possible-operations er event port))]
      (recur (-> er
                 (sut/start-operation event bucket port operation)
                 (sut/end-operation event (inc bucket) port operation))
             (conj started operation)
             (+ 2 bucket))
      started)))

(deftest fixed-sequence-test
  (is (= [{:m :m1}] (sut/possible sim-route/fixed-sequence #::sim{:route [{:m :m1} {:m :m2}]}))
      "Only the first remaining operation is possible")
  (is (= #::sim{:route [{:m :m2}]
                :current-operation {:m :m1}}
         (sut/started sim-route/fixed-sequence #::sim{:route [{:m :m1} {:m :m2}]} {:m :m1}))
      "The started operation becomes current and leaves the route")
  (is (empty? (sut/possible sim-route/fixed-sequence #::sim{:route []}))
      "Nothing possible at the end of the route")
  (is (= [{:m :m1} {:m :m2} {:m :m3}]
         (run-all sim-route/fixed-sequence #::sim{:route [{:m :m1} {:m :m2} {:m :m3}]}))
      "Operations run in the order of the sequence"))

(deftest open-shop-test
  (is (= [{:m :m1} {:m :m2} {:m :m3}]
         (sut/possible open-shop {::remaining #{{:m :m3} {:m :m1} {:m :m2}}}))
      "Several operations are possible at once: the contract does not suppose a sequence")
  (is (= #{{:m :m1} {:m :m3}}
         (-> (event-return {::remaining #{{:m :m3} {:m :m1} {:m :m2}}})
             (sut/start-operation event 4 open-shop {:m :m2})
             (get-in [::sim/state ::sim/entity :e1 ::sim/entity-state ::remaining])))
      "Starting one operation leaves the others possible")
  (is (= {:m :m2}
         (-> (event-return {::remaining #{{:m :m1} {:m :m2}}})
             (sut/start-operation event 4 open-shop {:m :m2})
             (get-in [::sim/state ::sim/entity :e1 ::sim/entity-state ::sim/current-operation])))
      "The started operation is the current one")
  (is (empty? (-> (event-return {::remaining #{{:m :m1} {:m :m2}}})
                  (sut/start-operation event 4 open-shop {:m :m2})
                  (sut/possible-operations event open-shop)))
      "While an operation runs, nothing else is possible")
  (is (= [{:m :m1}]
         (-> (event-return {::remaining #{{:m :m1} {:m :m2}}})
             (sut/start-operation event 4 open-shop {:m :m2})
             (sut/end-operation event 6 open-shop {:m :m2})
             (sut/possible-operations event open-shop)))
      "Its end makes the remaining operations possible again")
  (is (= 3 (count (run-all open-shop {::remaining #{{:m :m3} {:m :m1} {:m :m2}}})))
      "Every operation is started once"))

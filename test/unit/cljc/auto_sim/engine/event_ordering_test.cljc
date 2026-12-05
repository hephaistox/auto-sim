(ns auto-sim.engine.event-ordering-test
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sut]))

(deftest fields-test
  (is (= 666 (let [f (sut/fields :foo)] (is (f {} {:foo 5})))) "Undefined event is last")
  (is (pos? (let [f (sut/fields :foo)] (is (f {} {:foo 5})))) "Undefined event is last")
  (is (pos? (let [f (sut/fields :foo)] (is (f {:foo 10} {:foo 5})))) "evt2 before evt1")
  (is (neg? (let [f (sut/fields :foo)] (is (f {:foo 1} {:foo 5})))) "evt1 before evt2")
  (is (zero? (let [f (sut/fields :foo)] (is (f {:foo 6} {:foo 6})))) "Two equal events"))

(deftest types-test
  (is (let [f (sut/types [:type-1 :type-2])] (f {::sim/type :type-1} {::sim/type :type-2}))
      "Events in the order of evt-type-priorities")
  (is (let [f (sut/types [:type-2 :type-1])] (f {::sim/type :type-1} {::sim/type :type-2}))
      "Events in the order of evt-type-priorities"))

(deftest hashes-test (is (pos? (let [f (sut/hashes)] (f {:foo :bar} {:bar :foo})))))

(deftest sorter-test
  (let [f (sut/sorter (sut/fields :foo) (sut/fields :bar))]
    (is (= [{:foo 1
             :bar 2}
            {:foo 2
             :bar 3}]
           (f [{:foo 1
                :bar 2}
               {:foo 2
                :bar 3}])))
    (is (= [{:foo 2
             :bar 30}
            {:foo 3
             :bar 2}]
           (f [{:foo 3
                :bar 2}
               {:foo 2
                :bar 30}])))
    (is (= [{:foo 2
             :bar 2}
            {:foo 2
             :bar 30}]
           (f [{:foo 2
                :bar 2}
               {:foo 2
                :bar 30}])))
    (is (= [{:foo 2
             :bar 30}
            {:foo 2
             :bar 200}]
           (f [{:foo 2
                :bar 200}
               {:foo 2
                :bar 30}])))))

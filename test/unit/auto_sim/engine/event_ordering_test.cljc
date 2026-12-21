(ns auto-sim.engine.event-ordering-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(deftest fields-test
  (is (neg? ((sut/fields :foo) {:foo 1} {:foo 2})) "first is lower")
  (is (pos? ((sut/fields :foo) {:foo 1} {:foo 0})) "second is lower")
  (is (zero? ((sut/fields :foo) {:foo 2} {:foo 2})) "equality")
  (is (pos? ((sut/fields :foo) {} {:foo 2})) "first not defined is considered like infinity")
  (is (neg? ((sut/fields :foo) {:foo 1} {})) "second not defined is considered like infinity")
  (is (zero? ((sut/fields :foo) {} {})) "both not defined are equal"))

(deftest types-test
  (is (neg? ((sut/types [:a :b]) {::sim/type :a} {::sim/type :b})) "first is lower")
  (is (pos? ((sut/types [:b :c]) {::sim/type :c} {::sim/type :b})) "second is lower")
  (is (zero? ((sut/types []) {::sim/type :b} {::sim/type :b})) "equality")
  (is (pos? ((sut/types [:a :b :c]) {} {::sim/type :b}))
      "first not defined is considered like infinity")
  (is (neg? ((sut/types [:a :b :c]) {::sim/type :a} {}))
      "second not defined is considered like infinity")
  (is (zero? ((sut/types [:a]) {} {})) "both not defined are equal")
  (is (pos? ((sut/types [:a :b]) {::sim/type :unlisted} {::sim/type :b}))
      "a type absent of the priorities comes after the listed ones")
  (is (neg? ((sut/types [:a :b]) {::sim/type :unlisted} {}))
      "a type absent of the priorities comes before a missing type")
  (is (zero? ((sut/types [:a]) {::sim/type :unlisted} {::sim/type :unlisted-2}))
      "two types absent of the priorities are equal"))

(deftest sequences-test
  (is (= [#::sim{:type :a
                 :seq 1}
          #::sim{:type :a
                 :seq 2}
          #::sim{:type :a
                 :seq 3}]
         (sort (sut/sorter (sut/types [:a]))
               [#::sim{:type :a
                       :seq 3}
                #::sim{:type :a
                       :seq 1}
                #::sim{:type :a
                       :seq 2}]))
      "At equal priority, the sequence number decides: the first queued comes first (#63)")
  (is (= [#::sim{:type :a
                 :seq 3}
          #::sim{:type :b
                 :seq 1}]
         (sort (sut/sorter (sut/types [:a :b]))
               [#::sim{:type :b
                       :seq 1}
                #::sim{:type :a
                       :seq 3}]))
      "The sequence number comes after the other comparisons"))

(deftest sorter-test
  (is (= [{::sim/type :a
           :foo 1}
          {::sim/type :b
           :foo 2}]
         (sort (sut/sorter (sut/fields :foo) (sut/types [:a :b :c]))
               [{::sim/type :a
                 :foo 1}
                {::sim/type :b
                 :foo 2}])))
  (is (= [{::sim/type :a
           :foo 1}
          {::sim/type :b
           :foo 2}]
         (sort (sut/sorter (sut/fields :foo) (sut/types [:a :b :c]))
               [{::sim/type :b
                 :foo 2}
                {::sim/type :a
                 :foo 1}]))))

(deftest sorter-fields-test
  (let [f (sut/sorter (sut/fields :foo) (sut/fields :bar))]
    (is (= [{:foo 1
             :bar 2}
            {:foo 2
             :bar 3}]
           (sort f
                 [{:foo 1
                   :bar 2}
                  {:foo 2
                   :bar 3}])))
    (is (= [{:foo 2
             :bar 30}
            {:foo 3
             :bar 2}]
           (sort f
                 [{:foo 3
                   :bar 2}
                  {:foo 2
                   :bar 30}])))
    (is (= [{:foo 2
             :bar 2}
            {:foo 2
             :bar 30}]
           (sort f
                 [{:foo 2
                   :bar 2}
                  {:foo 2
                   :bar 30}])))
    (is (= [{:foo 2
             :bar 30}
            {:foo 2
             :bar 200}]
           (sort f
                 [{:foo 2
                   :bar 200}
                  {:foo 2
                   :bar 30}])))))

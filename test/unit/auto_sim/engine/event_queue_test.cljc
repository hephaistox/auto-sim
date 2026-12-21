(ns auto-sim.engine.event-queue-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sut]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

(def sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)))

(defn- event
  [id bucket]
  {:id id
   ::sim/bucket bucket})

(defn- ids [future-events] (mapv :id (sut/events future-events)))

(defn- by-id [future-events id] (some #(when (= id (:id %)) %) (sut/events future-events)))

(def events [(event :c 3) (event :a 1) (event :b 2) (event :d 3)])

(def queue (sut/queue sorter events))

(deftest queue-test
  (is (= [[:a 2] [:b 3] [:c 1] [:d 4]] (mapv (juxt :id ::sim/seq) (sut/events queue)))
      "The events are numbered in their order, and sorted")
  (is (= :a (:id (sut/next-event queue))))
  (is (= [:b :c :d] (ids (sut/without-next queue))))
  (is (= [[] nil] ((juxt sut/events sut/next-event) (sut/queue sorter nil))) "An empty queue")
  (is (= queue (sut/queue sorter queue)) "A queue with the same sorter is left as is")
  (is (= [:d :c :b :a] (ids (sut/queue (fn [e1 e2] (compare (:id e2) (:id e1))) queue)))
      "With another sorter, the events are sorted again"))

(deftest plan-test
  (is (= [:a :b :x :c :d] (ids (sut/plan queue (event :x 2))))
      "At equal date, a new event is after the ones already there")
  (is (= [:a :a :b :c :d] (ids (sut/plan queue (sut/next-event queue))))
      "The same event can be planned twice"))

(deftest cancel-test
  (is (= [:a :c :d] (ids (sut/cancel queue (by-id queue :b)))))
  (is (= [:a :b :c :d] (ids (sut/cancel queue (event :unknown 2))))
      "An unknown event changes nothing")
  (let [copied (sut/plan queue (by-id queue :b))]
    (is (= [:a :b :c :d] (ids (sut/cancel copied (by-id copied :b))))
        "Only one of two identical events is cancelled")))

(deftest postpone-test
  (is (= [:b :c :d :a] (ids (sut/postpone queue (by-id queue :a) 3)))
      "A postponed event is after the ones already at its new date"))

(deftest collection-test
  (testing "A plain collection is accepted, so that an event execution is tested with a vector"
    (is (= (conj events (event :x 2)) (sut/plan events (event :x 2)))
        "The event is added at the end")
    (is (= [(event :x 2)] (sut/plan nil (event :x 2))))
    (is (= [:a :b :d] (ids (sut/cancel events (event :c 3)))))
    (is (= [:a :b :d :c] (ids (sut/postpone events (event :c 3) 9))))
    (is (= (event :c 3) (sut/next-event events)))))

(deftest returned-test
  (let [returned (fn [future-events]
                   (::sim/future-events (sut/returned #::sim{:future-events future-events} queue)))
        changed (sut/plan queue (event :x 2))]
    (is (= changed (returned changed)) "The queue changed by the event execution")
    (is (= [[:d 5] [:c 6]]
           (mapv (juxt :id ::sim/seq) (sut/events (returned [(event :d 3) (event :c 3)]))))
        "A collection replaces the events, they get new numbers")
    (is (= [] (ids (returned nil))))
    (is (thrown? #?(:clj Exception
                    :cljs js/Error)
                 (returned (conj queue (event :x 2))))
        "An event added with `conj` would be lost")))

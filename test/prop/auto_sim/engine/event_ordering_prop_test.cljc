(ns auto-sim.engine.event-ordering-prop-test
  "Property tests of the ordering of the events (REQ-SIM-005, 023, 024, 025; #21)."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.event-ordering   :as sut]
   [auto-sim.engine.model-generators :as sim-gen]
   [auto-sim.engine.scheduler        :as sim-engine]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; *********************************************
;; Generators
;; *********************************************

(def ^:private types [:a :b :c :d :e])

(defn- gen-or-nil [g] (gen/frequency [[1 (gen/return nil)] [4 g]]))

(def ^:private gen-event
  "Few values, to get many equalities; a missing value is either `nil` or absent"
  (gen/let [event (gen/hash-map ::sim/bucket (gen-or-nil (gen/choose 0 3))
                                ::sim/type (gen-or-nil (gen/elements types))
                                :product (gen-or-nil (gen/choose 0 2)))
            absent (gen/elements [nil ::sim/bucket ::sim/type :product])]
    (dissoc event absent)))

(def ^:private gen-events
  "Events as in the queue: each one has its own sequence number, in any order"
  (gen/let [events (gen/vector gen-event 0 20)]
    (gen/shuffle (map-indexed (fn [idx event] (assoc event ::sim/seq idx)) events))))

(def ^:private gen-priorities
  "Some of the types, in any order"
  (gen/let [shuffled (gen/shuffle types) n (gen/choose 0 (count types))] (vec (take n shuffled))))

(def ^:private gen-order
  "An order function as data, so that a failure is readable"
  (gen/one-of [(gen/tuple (gen/return :field) (gen/elements [::sim/bucket :product]))
               (gen/tuple (gen/return :types) gen-priorities)]))

(defn- ->order-fn
  [[kind arg]]
  (case kind
    :field (sut/fields arg)
    :types (sut/types arg)))

;; *********************************************
;; Expected order, written independently
;; *********************************************

(defn- rank
  "Number such as comparing two events with the order is comparing their ranks"
  [[kind arg] event]
  (case kind
    :field (get event arg 1000)
    :types (let [type (::sim/type event)]
             (if (nil? type) 1000 (get (zipmap arg (range)) type 500)))))

(defn- rank-nil-safe [order event] (or (rank order event) 1000))

(defn- expected-sort
  [orders events]
  (sort-by (fn [event] (conj (mapv #(rank-nil-safe % event) orders) (::sim/seq event))) events))

(defn- sign
  [n]
  (cond
    (pos? n) 1
    (neg? n) -1
    :else 0))

;; *********************************************
;; Order functions
;; *********************************************

(defspec order-functions-are-comparators-test
         2000
         (prop/for-all [order gen-order e1 gen-event e2 gen-event e3 gen-event]
                       (let [c (->order-fn order)]
                         (and (zero? (c e1 e1))
                              (= (sign (c e1 e2)) (- (sign (c e2 e1))))
                              ;; Transitivity, equality included
                              (or (pos? (c e1 e2)) (pos? (c e2 e3)) (not (pos? (c e1 e3))))))))

(defspec order-functions-follow-the-ranks-test
         2000
         (prop/for-all [order gen-order e1 gen-event e2 gen-event]
                       (= (sign (compare (rank-nil-safe order e1) (rank-nil-safe order e2)))
                          (sign ((->order-fn order) e1 e2)))))

;; *********************************************
;; Sorter
;; *********************************************

(defspec sorter-sorts-by-each-order-then-by-sequence-test
         1000
         (prop/for-all [orders (gen/vector gen-order 0 3) events gen-events]
                       (= (expected-sort orders events)
                          (sort (apply sut/sorter (map ->order-fn orders)) events))))

(defspec sorter-returns-a-permutation-test
         500
         (prop/for-all [orders (gen/vector gen-order 0 3) events gen-events]
                       (= (frequencies events)
                          (frequencies (sort (apply sut/sorter (map ->order-fn orders)) events)))))

(defspec sorter-does-not-depend-on-the-input-order-test
         1000
         (prop/for-all
          [[events shuffled]
           (gen/let [events gen-events shuffled (gen/shuffle events)] [events shuffled])
           orders
           (gen/vector gen-order 0 3)]
          (let [sorter (apply sut/sorter (map ->order-fn orders))]
            (= (sort sorter events) (sort sorter shuffled)))))

(defspec missing-values-are-last-test
         500
         (prop/for-all
          [events gen-events priorities gen-priorities]
          (let [missing-last? (fn [field sorted]
                                (every? #(nil? (field %)) (drop-while #(some? (field %)) sorted)))]
            (and (missing-last? ::sim/bucket (sort (sut/sorter (sut/fields ::sim/bucket)) events))
                 (missing-last? ::sim/type (sort (sut/sorter (sut/types priorities)) events))))))

;; *********************************************
;; Same order on every platform
;; *********************************************

(defn- digest
  "A number changing with the order of the `events`, computed the same way on every platform"
  [events]
  (reduce (fn [acc n] (mod (+ (* 31 acc) n) 1000003))
          7
          (mapcat (juxt #(or (::sim/bucket %) 99) ::sim/seq #(or (::sim/entity-id %) 0)) events)))

(deftest same-trajectories-on-the-jvm-and-in-javascript-test
  (let [models (gen/generate (gen/vector (sim-gen/gen-model-data) 100) 30 21)]
    (is
     (= 579000
        (->> models
             (mapcat #(::sim/past-events (sim-engine/continue (sim-gen/->model %))))
             digest))
     "The expected value is the same for clj and cljs, a same seed gives the same trajectories")))

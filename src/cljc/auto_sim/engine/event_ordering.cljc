(ns auto-sim.engine.event-ordering
  "Event ordering is used to have a reliable and repeatable sorting of events in the scheduler.

  An event ordering should be:
  * a total order
  * disambiguating simultaneous events

  ## Date ordering
  Date ordering is sorting events by date
  It could be done with `compare-field` on the date field of the event (typically `::sim/date`)

  ## Simultaneous event ordering
  A simultaneous event ordering apply user defined decision on which event should be executed first
  It could leverage `compare-types` and `compare-field` or what user defined functions

  ## Simultaneous events
  Two or more events are simultaneous if they happen at the same date in the scheduler."
  (:require
   [auto-core.data.sequence :as core-sequence]
   [auto-sim                :as-alias sim]))

(defn- position
  "Position of `x` in `coll`, after the last one when absent."
  [coll x]
  (or (core-sequence/idx-of coll x) (count coll)))

(defn fields
  "Returns a function to compare `e1` and `e2` based on values of field `field`. `nil` values are considered like `infinity`, so two of them are equal."
  [field]
  (fn [e1 e2]
    (let [d1 (field e1)
          d2 (field e2)]
      (cond
        (nil? d1) (if (nil? d2) 0 666)
        (nil? d2) -666
        :else (compare d1 d2)))))

(defn types
  "Compares two events `e1` and `e2` with their types, based on their ordering in `evt-type-priorities`, list of event priorities, ordered with higher priority first in the list.
  Returns the difference of their position in the `evt-type-priorities`, which is `0` in case of equality, negative if `e1` is before `e2`.

  The types absent of `evt-type-priorities` come after the ones in it, and are equal to each other; the events without
  type come last."
  [evt-type-priorities]
  (fn [e1 e2]
    (let [te1 (::sim/type e1)
          te2 (::sim/type e2)]
      (cond
        (nil? te1) (if (nil? te2) 0 666)
        (nil? te2) -666
        (not= te1 te2) (- (position evt-type-priorities te1) (position evt-type-priorities te2))
        :else 0))))

(defn- sequences
  "Compares two events with their sequence number `::sim/seq`, given when they enter the queue (#63): at equal date
  and priority, the first one queued comes first, identically on the JVM and in JavaScript."
  []
  (fn [e1 e2] (compare (::sim/seq e1) (::sim/seq e2))))

(defn- orders
  "Orders events by date."
  [order-fns e1 e2]
  (loop [[order-fn & rorder-fns] order-fns]
    (if (nil? order-fn) 0 (let [res (order-fn e1 e2)] (if (zero? res) (recur rorder-fns) res)))))

(defn sorter
  "A `sorter` returns a function to sort events. The comparison is done in the order of elements in `order-fns`.

  The sequence number of the events (#63) is always the last comparison, so the order is total and the same on
  every platform.

  Returns a function with two events as parameters and returning the comparison of them, according to event-orderings."
  [& order-fns]
  (let [order-fns (concat order-fns [(sequences)])]
    (fn [events] (sort (fn [e1 e2] (orders order-fns e1 e2)) events))))

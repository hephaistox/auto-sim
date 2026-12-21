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
   [auto-sim                  :as-alias sim]
   [auto-sim.engine.anomalies :as sim-anomalies]))

(defn position-fn
  "Returns a function giving the position of a value in `order`, after the last one when it is absent.

  To call once, when a comparator is built: `order` is turned into a map from a value to its position. The function
  returned is the one called at each comparison, it reads the map instead of going through `order` (#8)."
  [order]
  (let [positions (zipmap (distinct order) (range))
        absent (count order)]
    (fn [x] (get positions x absent))))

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
  type come last.

  Returns `nil` and logs a warning when `evt-type-priorities` is not a list."
  [evt-type-priorities]
  (when (sim-anomalies/none? (sim-anomalies/order evt-type-priorities) `types)
    (let [position (position-fn evt-type-priorities)]
      (fn [e1 e2]
        (let [te1 (::sim/type e1)
              te2 (::sim/type e2)]
          (cond
            (nil? te1) (if (nil? te2) 0 666)
            (nil? te2) -666
            (= te1 te2) 0
            :else (- (position te1) (position te2))))))))

(defn- sequences
  "Compares two events with their sequence number `::sim/seq`, given when they enter the queue (#63): at equal date
  and priority, the first one queued comes first, identically on the JVM and in JavaScript."
  []
  (fn [e1 e2] (compare (::sim/seq e1) (::sim/seq e2))))

(defn- then
  "Comparator comparing with `order-fn1`, then with `order-fn2` in case of equality."
  [order-fn1 order-fn2]
  (fn [e1 e2] (let [res (order-fn1 e1 e2)] (if (zero? res) (order-fn2 e1 e2) res))))

(defn sorter
  "A `sorter` is the comparator of events, as `compare`, giving the order of their execution. The comparison is done in the order of elements in `order-fns`.

  The sequence number of the events (#63) is always the last comparison, so the order is total and the same on
  every platform.

  The engine keeps its queue of future events in that order (`auto-sim.engine.event-queue`, #8).

  Returns `nil` and logs a warning when one of the `order-fns` is not a function."
  [& order-fns]
  (when (sim-anomalies/none? (sim-anomalies/order-fns order-fns) `sorter)
    (reduce then (concat order-fns [(sequences)]))))

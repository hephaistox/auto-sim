(ns auto-sim.engine.event-queue
  "Queue of the future events of a simulation (REQ-SIM-026, #8): the priority map of auto-core, whose priority is the
  event itself, compared with the `::sim/sorter` of the model. The next event is read, and events are added or removed,
  without sorting the others again.

  An event execution receives the queue in `::sim/future-events` and returns it changed with [[plan]], [[cancel]] and
  [[postpone]]; it reads it with [[events]] and [[next-event]]:

  `(update event-return ::sim/future-events sim-queue/plan #::sim{:type :a :bucket 12})`

  Each event gets a number `::sim/seq` when it is planned: it is its key in the queue, and the sorter uses it to execute
  the simultaneous events in the order they were planned (#63).

  All these functions also accept a plain collection of events, so that a model can be written, and an event execution
  tested, with a vector. The engine turns it into a queue, planning its events in their order."
  (:require
   [auto-core.data.priority-map :as priority-map]
   [auto-sim                    :as-alias sim]))

(defn queue?
  "True when `future-events` is a queue, not a collection of events."
  [future-events]
  (and (map? future-events) (contains? future-events :by-seq)))

;; ********************************************************************************
;; Used by the event executions
;; ********************************************************************************

(defn plan
  "`future-events` with `event`, to be executed after the events already planned that are equal for the sorter."
  [future-events event]
  (if (queue? future-events)
    (let [{:keys [by-seq next-seq]} future-events]
      (assoc future-events
             :by-seq (priority-map/assoc by-seq next-seq (assoc event ::sim/seq next-seq))
             :next-seq (inc next-seq)))
    (conj (vec future-events) (dissoc event ::sim/seq))))

(defn cancel
  "`future-events` without `event`, one of its [[events]]."
  [future-events event]
  (if (queue? future-events)
    (update future-events :by-seq priority-map/dissoc (::sim/seq event))
    (filterv #(not= event %) future-events)))

(defn postpone
  "`future-events` with `event`, one of its [[events]], moved to the date `bucket`: there, it is executed after the
  events already planned that are equal for the sorter."
  [future-events event bucket]
  (-> future-events
      (cancel event)
      (plan (assoc event ::sim/bucket bucket))))

(defn next-event
  "The next event to execute, `nil` if there is none."
  [future-events]
  (if (queue? future-events)
    (second (priority-map/peek (:by-seq future-events)))
    (first future-events)))

(defn events
  "The vector of the events, in the order of their execution. It reads all of them, so it is slow on a big queue."
  [future-events]
  (if (queue? future-events)
    (mapv second (priority-map/seq (:by-seq future-events)))
    (vec future-events)))

;; ********************************************************************************
;; Used by the engine
;; ********************************************************************************

(defn- with-only
  "The `queue` with the `events` instead of its own."
  [{:keys [sorter]
    :as queue}
   events]
  (reduce plan (assoc queue :by-seq (priority-map/priority-map-by sorter)) events))

(defn queue
  "The queue of `future-events`, a queue or a collection of events, sorted by `sorter`."
  [sorter future-events]
  (if (and (queue? future-events) (identical? sorter (:sorter future-events)))
    future-events
    (with-only {:sorter sorter
                :next-seq (:next-seq future-events 1)}
               (events future-events))))

(defn without-next
  "The `queue` without its next event."
  [queue]
  (update queue :by-seq priority-map/pop))

(defn returned
  "The `event-return` of an event execution that has received `queue`, with a queue as `::sim/future-events`: `queue`
  changed, or a queue of the collection of events returned instead.

  Throws if events were added with `conj` or `into` instead of [[plan]]: a queue is a map, they would be lost."
  [event-return queue]
  (let [future-events (::sim/future-events event-return)]
    (cond
      (not (queue? future-events))
      (assoc event-return ::sim/future-events (with-only queue future-events))
      (= (count queue) (count future-events)) event-return
      :else (throw (ex-info
                    "Events are added to the future events with `auto-sim.engine.event-queue/plan`"
                    {:unexpected (dissoc future-events :by-seq :next-seq :sorter)})))))

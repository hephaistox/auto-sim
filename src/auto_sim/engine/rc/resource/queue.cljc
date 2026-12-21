(ns auto-sim.engine.rc.resource.queue
  "The queue of a resource is containing all events waiting for an available resource."
  (:require
   [auto-sim :as-alias sim]))

(defn queue-event
  "Adds `event` in the queue of `resource` to wait for further available resources.

  Elements in the `queue` are stored under the `:auto-sim.engine.discrete-event/queue` key and are defined with:
  * `:auto-sim.engine.discrete-event/event` the `event` waiting for an available resource.
  * `:auto-sim.engine.discrete-event/priority` priority used to define which element should be taken into account first.
  * `:auto-sim.engine.discrete-event/consumption-quantity` = `consumption-quantity` (should be a strictly positive integer, otherwise queueuing is skipped).

  Queueing is skipped if `consumption-quantity` is not a valid positive integer.

  Returns a map of
  * `:resource` updated if successful with `event` in its `queue`.
  * `:errors` a vector of error if event is empty, if `consumption-quantity` is not a positive integer."
  [resource event consumption-quantity priority]
  (cond
    (empty? event) {:resource resource
                    :errors [#::sim{:why :queuing-an-empty-event
                                    :resource resource
                                    :consumption-quantity consumption-quantity
                                    :priority priority
                                    :event event}]}
    (not (and (integer? consumption-quantity) (pos-int? consumption-quantity)))
    {:resource resource
     :errors [#::sim{:why :consumption-quantity-wrong
                     :resource resource
                     :consumption-quantity consumption-quantity
                     :priority priority
                     :event event}]}
    :else {:resource (-> (or resource {})
                         (update ::sim/queue
                                 (fnil #(conj %
                                              #::sim{:event event
                                                     :priority priority
                                                     :consumption-quantity consumption-quantity})
                                       [])))}))

(defn unqueue-event
  "Unqueue `events` from the `queue` of `resource`.

  The `events` are removed in the order defined by `unqueueing-policy-fn`, and while `available-quantity` is not fully consumed or all events unqueued.

  Returns a map of:
  * `unqueued` events,
  * and the updated `resource` without these events in the queue anymore.

  The queue stays a vector whatever the policy returns, so the next queued event is added at its end.

  The consumption of an unqueued event starts when it leaves the queue: its items are reserved before it is executed
  (REQ-RC-002)."
  [resource available-capacity unqueueing-policy-fn]
  (let [{::sim/keys [queue]} resource]
    (if (empty? queue)
      ;;NOTE No waiting event is in the queue
      {:resource (assoc resource ::sim/queue [])}
      (loop [unqueued-events []
             queue queue
             released-capacity 0]
        (let [[unqueued new-queue] (unqueueing-policy-fn queue)
              unqueued-quantity (get unqueued ::sim/consumption-quantity 1)
              new-released-quantity (+ released-capacity unqueued-quantity)]
          (cond
            (nil? unqueued)
            ;;NOTE All events have been unqueued
            {:unqueued unqueued-events
             :resource (assoc resource ::sim/queue (vec queue))}
            (> available-capacity new-released-quantity)
            ;;NOTE There are still available quantity,  loop again
            (recur (conj unqueued-events unqueued) new-queue new-released-quantity)
            (= available-capacity new-released-quantity)
            ;;NOTE There is no more available quantity
            {:unqueued (conj unqueued-events unqueued)
             :resource (assoc resource ::sim/queue (vec new-queue))}
            :else
            ;;NOTE The last unqueued element has a too big released-quantity, don't take the last unqueing into account
            {:unqueued unqueued-events
             :resource (assoc resource ::sim/queue (vec queue))}))))))

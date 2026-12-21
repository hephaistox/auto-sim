(ns auto-sim.engine.rc.resource
  "This namespace is assembling the consumption and queue logics."
  (:require
   [auto-sim                                :as-alias sim-engine]
   [auto-sim.engine.entity                  :as sim-entity]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.rc.resource.queue       :as sim-rc-queue]))

(defn defaulting-values
  "Returns a resource with default values added."
  [{::sim-engine/keys [capacity consumption queue renewable?]
    :as resource
    :or {capacity 1
         consumption {}
         queue []
         renewable? true}}]
  (assoc resource
         ::sim-engine/capacity capacity
         ::sim-engine/consumption consumption
         ::sim-engine/queue queue
         ::sim-engine/renewable? renewable?))

(defn nb-consumed-resources
  "Returns the number of consumed resources."
  [{::sim-engine/keys [consumption]
    :as _resource}]
  (if (map? consumption)
    (reduce-kv (fn [total
                    _
                    {::sim-engine/keys [consumption-quantity]
                     :or {consumption-quantity 1}}]
                 (+ total consumption-quantity))
               0
               consumption)
    0))

(defn nb-available-resources
  "Returns the number of available resources based on the defined `capacity,` and the `consumption` resources (i.e. sum of their )."
  [{::sim-engine/keys [capacity]
    :or {capacity 1}
    :as resource}]
  (max 0 (- capacity (nb-consumed-resources resource))))

(defn seize
  "If a `resource` contains enough available items, a `consumption` is created and stored in the `resource`.
  Otherwise, no `consumption` is created and the `event` is queued in the `resource`, to test the seizing later on.
  An `event` without entity is neither consuming nor queued.

  In any case, it returns a map with:
  * `consumption-uuid` or `nil` if the execution is postponed awaiting for a resource disposal
  *  updated `resource` reflecting the consumption
  * `errors`"
  [resource event consumption-quantity priority postponable-event]
  (if (or (nil? (::sim-engine/entity-id event))
          (>= (compare (nb-available-resources resource) consumption-quantity) 0))
    (sim-rc-consumption/start resource event consumption-quantity priority)
    (sim-rc-queue/queue-event resource
                              (cond->> postponable-event
                                (seq postponable-event) (sim-entity/copy-entity-id event))
                              consumption-quantity
                              priority)))

(defn- unqueue-attempts
  "Try to unqueue events regarding the newly available items.

  Each unqueued event starts its consumption now, so the items are reserved for it until its entity disposes them.

  Returns a map with:
  * `resource` updated, with a `consumption` for each unqueued event
  * `events` list of event to add in the `future-events`, their resource being seized already
  * `errors` if a consumption can't start"
  [resource unqueueing-policy-fn]
  (let [available-capacity (nb-available-resources resource)
        {:keys [resource unqueued]}
        (sim-rc-queue/unqueue-event resource available-capacity unqueueing-policy-fn)]
    (reduce
     (fn [acc {::sim-engine/keys [event priority consumption-quantity]}]
       (let [{:keys [resource errors]}
             (sim-rc-consumption/start (:resource acc) event (or consumption-quantity 1) priority)]
         (cond-> (assoc acc :resource resource)
           (seq errors) (update :errors (fnil into []) errors))))
     {:resource resource
      :events unqueued}
     unqueued)))

(defn- release
  "Ends the disposal of `quantity` items, their consumption being removed already: a renewable `resource` gives them back
  to the waiting events; a non renewable one has consumed them, its capacity decreases (REQ-RC-004)."
  [{::sim-engine/keys [renewable?]
    :as resource}
   quantity
   unqueueing-policy-fn]
  (unqueue-attempts (cond-> resource
                      (false? renewable?) (update ::sim-engine/capacity #(max 0 (- % quantity))))
                    unqueueing-policy-fn))

(defn dispose-consumption-uuid
  "Dispose a specific `consumption-uuid` in the `resource`.

  `unqueueing-policy-fn` is used to determine in which order events should be released.

  Returns a map with:
  * `events` list of events to add in the `future-events` again.
  * `resource` updated with consumption `consumption-uuid` removed.
  * `errors` if freeing has raised an error"
  [resource unqueueing-policy-fn consumption-uuid]
  (let [quantity (get-in
                  resource
                  [::sim-engine/consumption consumption-uuid ::sim-engine/consumption-quantity]
                  1)
        {:keys [resource errors]} (sim-rc-consumption/ended resource consumption-uuid)]
    (if errors
      {:resource resource
       :errors errors}
      (release resource quantity unqueueing-policy-fn))))

(defn update-capacity
  "Returns a map with
  * `events` list of the queue elements to schedule, their resource being seized already
  * `resource` updated with the resource capacity
  * `preempts` the list of event to stop execution of

  If the new capacity is lower than the number of element consumed (i.e. in `consumption`), then the `preemption-policy` choose one event to stop:
  * `::no-premption` is the only implemented, it doesn't do anything and let the currently executing event finish."
  [resource preemption-policy-fn unqueueing-policy-fn new-capacity]
  (let [{::sim-engine/keys [capacity]
         :or {capacity 1}}
        resource
        resource (assoc resource ::sim-engine/capacity new-capacity)]
    (if (< new-capacity capacity)
      ;;NOTE Capacity decrease
      (merge {:resource resource} (preemption-policy-fn resource))
      ;;NOTE Capacity increase
      (unqueue-attempts resource unqueueing-policy-fn))))

(defn dispose
  "Dispose `quantity` items of `resource`, among the consumptions of the entity `entity-id` only, in the order of
  `priority-comp`, the last one partially if necessary.

  The items of a non renewable resource are not given back, its capacity decreases.

  The capacity may be zero: the items seized before a capacity decrease are still to be disposed.

  `unqueueing-policy-fn` is used to determine in which order events should be released.

  Returns a map with:
  * `events` list of the queue elements to schedule, their resource being seized already
  * `resource` updated with consumptions removed.
  * `errors` if the resource has no capacity, if `quantity` is not a positive integer or is more than what the entity
    consumes; there is no `resource` then"
  [resource entity-id priority-comp unqueueing-policy-fn quantity]
  (let [capacity (::sim-engine/capacity resource)]
    (cond
      (not (and (integer? capacity) (>= capacity 0)))
      {:errors [#::sim-engine{:why :resource-dont-have-capacity
                              :capacity capacity}]}
      (not (and (integer? quantity) (>= quantity 0))) {:errors
                                                       [#::sim-engine{:why :disposed-quantity-wrong
                                                                      :quantity quantity}]}
      :else (let [consumptions
                  (sim-rc-consumption/consumption-by-priority resource entity-id priority-comp)]
              (loop [[[consumption-uuid consumption] & rconsumptions] consumptions
                     quantity-to-dispose quantity
                     resource resource
                     all-errors []]
                (cond
                  (= 0 quantity-to-dispose)
                  ;;NOTE The quantity to dispose is achieved
                  (cond-> (release resource quantity unqueueing-policy-fn)
                    (seq all-errors) (assoc :errors all-errors))
                  (and (or (nil? consumption-uuid) (empty? consumption)) (> quantity-to-dispose 0))
                  ;;NOTE No more consumption but the disposed quantity is not reach yet
                  {:errors [#::sim-engine{:why :cant-dispose-quantity
                                          :capacity capacity
                                          :entity-id entity-id
                                          :quantity quantity
                                          :quantity-to-dispose quantity-to-dispose}]}
                  :else (let [{::sim-engine/keys [consumption-quantity]} consumption]
                          (if-not (and (integer? consumption-quantity) (pos? consumption-quantity))
                            ;;NOTE Consumption is malformed
                            {:errors [#::sim-engine{:why :consumption-malformed
                                                    :consumption-quantity consumption-quantity}]}
                            (if (>= quantity-to-dispose consumption-quantity)
                              ;;NOTE Even after that consumption removed, there are still to dispose
                              (let [{:keys [resource errors]}
                                    (sim-rc-consumption/ended resource consumption-uuid)]
                                (recur rconsumptions
                                       (- quantity-to-dispose consumption-quantity)
                                       resource
                                       (reduce conj all-errors errors)))
                              ;;NOTE Just a part of this consumption should be removed
                              (let [resource (update-in resource
                                                        [::sim-engine/consumption consumption-uuid]
                                                        update
                                                        ::sim-engine/consumption-quantity
                                                        -
                                                        quantity-to-dispose)]
                                (cond-> (release resource quantity unqueueing-policy-fn)
                                  (seq all-errors) (assoc :errors all-errors))))))))))))

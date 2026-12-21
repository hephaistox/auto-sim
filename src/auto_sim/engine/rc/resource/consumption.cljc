(ns auto-sim.engine.rc.resource.consumption
  "A `consumption` respresents the lifecycle of an `auto-sim.engine.entity` seizing a `resource`:

  - It starts when the `resource` has enough items available for the entity with the `start` event.
  - It ends with an event called `ended` which happens when a `resource` is disposed by its entity.
  - A consumption is identified with `consumption-uuid`, taken from a counter kept in the resource
    (`::sim-engine/last-consumption-id`), so ids are the same on every execution and platform (#63).
  - All related informations are stored in the `resource` under the `::sim-engine/consumption` key."
  (:require
   [auto-sim                       :as-alias sim-engine]
   [auto-sim.engine.anomalies      :as sim-anomalies]
   [auto-sim.engine.event-ordering :as sim-ordering]))

(defn start
  "The `resource` consumes `quantity` items, store these informations in the `:auto-sim/consumption` attribute of the resource.

  Returns a map with:
     * `consumption-uuid` - the next id of the counter of the resource
     * `resource` with `consumption` updated with an entry under `consumption-uuid` entry with a map consisting in the following entries:
        * `event` the event that has triggered a seizing, it should be an entity and have an `entity-id`
        * `quantity` number consumed.
        * `errors` non `nil` when the `entity-id` is not found in the `event`"
  [resource event quantity priority]
  (let [{::sim-engine/keys [entity-id]} event]
    (cond
      (nil? entity-id) {:resource (if (empty? resource) {} resource)
                        :errors [#::sim-engine{:why :event-miss-entity-id
                                               :consumption-quantity quantity}]}
      (not (and (integer? quantity) (pos? quantity)))
      {:resource (if (empty? resource) {} resource)
       :errors [#::sim-engine{:why :consumption-quantity-wrong
                              :resource resource
                              :consumption-quantity quantity}]}
      :else (let [consumption-uuid (inc (get resource ::sim-engine/last-consumption-id 0))]
              {:consumption-uuid consumption-uuid
               :resource
               (assoc-in (assoc resource ::sim-engine/last-consumption-id consumption-uuid)
                [::sim-engine/consumption consumption-uuid]
                #::sim-engine{:entity-id entity-id
                              :priority priority
                              :consumption-quantity quantity})}))))

(defn ended
  "Remove the seizing informations matching `consumption-uuid` for that resource.

  Returns a map with
  * `resource` without that `consumption` anymore.
  * `errors` if `consumption-uuid` is missing"
  [resource consumption-uuid]
  (if (nil? (get-in resource [::sim-engine/consumption consumption-uuid]))
    {:resource resource
     :errors [#::sim-engine{:why :consumption-uuid-does-not-exist
                            :resource resource
                            :consumption-uuid consumption-uuid}]}
    {:resource (-> resource
                   (update ::sim-engine/consumption
                           (fn [consumption]
                             (if (nil? consumption) {} (dissoc consumption consumption-uuid)))))}))

(defn compare-by-order
  "Returns a comparator that implement java.util.Comparator.

  First element in the order will be sorted first in a collection sorted with this comparator, the ones absent of the
  order come after, then `nil`.

  Build it once, outside the execution of the events: the positions of `order` are computed here, for the comparisons to
  be quick.

  Returns `nil` and logs a warning when `order` is not a list."
  [order]
  (when (sim-anomalies/none? (sim-anomalies/order order) `compare-by-order)
    (let [position (sim-ordering/position-fn order)]
      (fn [a b]
        (cond
          (nil? a) (if (nil? b) 0 666)
          (nil? b) -666
          (= a b) 0
          :else (- (position a) (position b)))))))

(defn consumption-by-priority
  "Returns the `consumptions` of the entity `entity-id` in a `resource`, ordered with their priority thanks to
  `priority-comparator`; at equal priority, the first started comes first (its id is lower)."
  [resource entity-id priority-comparator]
  (->> (::sim-engine/consumption resource)
       (filter (fn [[_ consumption]] (= entity-id (::sim-engine/entity-id consumption))))
       (sort (fn [[id1 c1] [id2 c2]]
               (let [c (priority-comparator (::sim-engine/priority c1) (::sim-engine/priority c2))]
                 (if (zero? c) (compare id1 id2) c))))
       vec))

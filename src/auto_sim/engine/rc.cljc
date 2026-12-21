(ns auto-sim.engine.rc
  "Models the resource consumers interaction.

  Definitions:
  * Resource definition: A limited quantity of items that are seized and disposed by entities as they proceed through the system. A resource has a capacity that governs the total quantity of items that may be available. All the items in the resource are homogeneous, meaning that they are indistinguishable. If an entity attempts to seize a resource that does not have any units available it must wait in a queue. It is often representing real world items that availability is limited (e.g. machine, wrench).
  * Consumer definition: A consumer is responsible for seizing and disposing the resource.

  A resource defines:
  * `capacity` (default 1) total number of available resources, note that this number may evolve over time.
  * `consumption` (default []) list of events currently consumption this resource, is useful to track them and enabling preemption and failures. The postponable-event contains the information on the waiting entity.
  * `queue` (default []) list of blocked entities.
  * `renewable?` (default true) when true, disposing gives the items back; when false, they are consumed: the `capacity`
    decreases by the disposed quantity (REQ-RC-004).

  Specification: `specs/auto_sim.sysreq` (REQ-RC-*)."
  (:require
   [auto-core.log               :as core-log]
   [auto-sim                    :as-alias sim-engine]
   [auto-sim.engine.anomalies   :as sim-anomalies]
   [auto-sim.engine.entity      :as sim-entity]
   [auto-sim.engine.event-queue :as sim-queue]
   [auto-sim.engine.rc.resource :as sim-rc-resource]))

(defn nb-consumed-resources
  "Returned how much resources `resource-name` are currently consumed"
  [model _event _bucket resource-name]
  (let [resource (get-in model [::sim-engine/state ::sim-engine/resource resource-name])]
    (sim-rc-resource/nb-consumed-resources resource)))

(defn nb-available-resources
  "Returned how much resources `resource-name` are available"
  [model _event _bucket resource-name]
  (let [resource (get-in model [::sim-engine/state ::sim-engine/resource resource-name])]
    (sim-rc-resource/nb-available-resources resource)))

(defn- resource-not-found
  "Adds to `model` the error of a missing resource, with its `context`, and logs a warning: it is a configuration error
  discovered during the execution (#61)."
  [model resource-name context]
  (let [error (merge #::sim-engine{:why :resource-not-found
                                   :resource-name resource-name}
                     context)]
    (core-log/warn-data error
                        "resource not found, define it with `auto-sim.engine.rc/define-resource`")
    (update model ::sim-engine/errors (fnil conj []) error)))

(defn define-resource
  "Update `state` to define `resource-name` with `resource`.

  Note that `resource` is defaulted if necessary.

  Returns `nil` and logs a warning when `resource` is malformed, see `auto-sim.engine.anomalies/resource`."
  [model _event _bucket resource-name resource]
  (when (and (some? model)
             (sim-anomalies/none? (sim-anomalies/resource resource-name resource) `define-resource))
    (update model
            ::sim-engine/state
            assoc-in
            [::sim-engine/resource resource-name]
            (sim-rc-resource/defaulting-values resource))))

(defn seize
  "The `postponable-event` is executed when the resource called `resource-name` has `quantity` items available.

  There are two cases:
  * If resources are lacking, the consumption is postponed, and the `postponable-event` stored in the `queue` of the `resource`. It may be triggered latter on, when freeing or capacity updating.
  * If resources are sufficient, a consumption is added in the `resource`, the `postponable-event` is planned to be executed now by adding it in the `future-events`.

  The `priority` is stored with the consumption, or with the event in the queue: `dispose` gives back the consumptions
  of an entity in the order of their priorities.

  An event without entity, or a `quantity` which is not a strictly positive integer, is an error: nothing is consumed
  nor queued.

  Returns a map:
  * `state`
  * `future-events`"
  [model event bucket resource-name quantity postponable-event priority]
  (if-let [resource (get-in model [::sim-engine/state ::sim-engine/resource resource-name])]
    (let [{:keys [consumption-uuid resource errors]}
          (sim-rc-resource/seize resource event quantity priority postponable-event)]
      (cond-> (-> model
                  (assoc-in [::sim-engine/state ::sim-engine/resource resource-name] resource))
        ;;NOTE postponable-event is scheduled at current bucket
        consumption-uuid (sim-entity/schedule event bucket postponable-event bucket)
        (seq errors) (update ::sim-engine/errors #(reduce (fnil conj []) % errors))))
    ;;NOTE if resource is missing, seizing is noop
    (resource-not-found model
                        resource-name
                        #::sim-engine{:quantity quantity
                                      :possible-resources (-> model
                                                              ::sim-engine/state
                                                              ::sim-engine/resource
                                                              keys
                                                              vec)})))

(defn schedule-now
  "Schedules at `bucket` the events of the queue elements `events`, after the future events already there, each one for
  its own entity."
  [model events bucket]
  (update model
          ::sim-engine/future-events
          #(reduce (fn [future-events queued]
                     (sim-queue/plan
                      future-events
                      (assoc (::sim-engine/event queued) ::sim-engine/bucket bucket)))
                   %
                   events)))

(defn dispose
  "Dispose `quantity` items of the resource called `resource-name`, among the ones consumed by the entity of `event`; the
  consumptions of the other entities are left untouched. `priority-comp` orders the consumptions of that entity.

  The items of a renewable resource are given back, the new available ones can be used by some other entities; the ones
  of a non renewable resource are consumed (`renewable?`). `unqueueing-policy-fn` is used to select events to unqueue.

  Returns a pair:
  * `state`
  * `future-events`"
  [model event bucket resource-name quantity unqueueing-policy-fn priority-comp]
  (if-let [resource (get-in model [::sim-engine/state ::sim-engine/resource resource-name])]
    (let [{:keys [events resource errors]} (sim-rc-resource/dispose resource
                                                                    (::sim-engine/entity-id event)
                                                                    priority-comp
                                                                    unqueueing-policy-fn
                                                                    quantity)]
      (cond-> model
        resource (assoc-in [::sim-engine/state ::sim-engine/resource resource-name] resource)
        (seq events) (schedule-now events bucket)
        (seq errors) (update ::sim-engine/errors #(reduce (fnil conj []) % errors))))
    (resource-not-found model resource-name #::sim-engine{:quantity quantity})))

(defn update-capacity
  "Update the resource capacity.

  When it increases, the waiting events that fit now are scheduled at `bucket`, each one for its own entity. When it
  decreases, `preemption-policy-fn` is called; its `preempts` are not applied yet, see hephaistox/auto-sim#13."
  [model _event bucket resource-name new-capacity preemption-policy-fn unqueueing-policy-fn]
  (if-let [resource (get-in model [::sim-engine/state ::sim-engine/resource resource-name])]
    (let [{:keys [events resource errors]} (sim-rc-resource/update-capacity resource
                                                                            preemption-policy-fn
                                                                            unqueueing-policy-fn
                                                                            new-capacity)]
      (cond-> model
        resource (assoc-in [::sim-engine/state ::sim-engine/resource resource-name] resource)
        (seq events) (schedule-now events bucket)
        (seq errors) (update ::sim-engine/errors #(reduce (fnil conj []) % errors))))
    (resource-not-found model resource-name #::sim-engine{:new-capacity new-capacity})))

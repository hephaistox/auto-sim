# The entity demo

This demo uses `auto-sim.engine.scheduler`, the low level API of the engine. Every `clojure` block below is run, in this
order, by the test `auto-sim.doc-examples-test`, which compares the results written after `;; =>`. The same model, with
more cases, is in [demo_entity_test.cljc](../../test/demo/auto_sim/demo_entity_test.cljc).

# Problem presentation

A basic production system:

- The workshop consists of machines `m1`, `m2` and `m3`.
- Products are of two kinds:
  - The `blue` products go through these steps
    - `1` minute on machine `m1`
    - `3` minutes on machine `m2`
  - The `purple` products go through these steps
    - `1` minute on machine `m3`
    - `3` minutes on machine `m1`

# Implementation

```clojure
(require '[auto-sim :as-alias sim]
         '[auto-sim.alea :as sim-alea]
         '[auto-sim.engine.event-ordering :as sim-ordering]
         '[auto-sim.engine.event-queue :as sim-queue]
         '[auto-sim.engine.scheduler :as sim-engine])
```

## Data

```clojure
(def routes
  {:blue [{:m :m1 :pt 1}
          {:m :m2 :pt 3}]
   :purple [{:m :m3 :pt 1}
            {:m :m1 :pt 3}]})
```

- the key is the name of the kind of product,
- the value is the ordered list of its operations, each one with `m`, the name of the machine, and `pt`, the processing
  time of this product on this machine.

## Route of a product

The route of a new product is drawn from a categorical distribution, each route with the same probability. Its generator
is created from a seed: the same seed gives the same draws, so the simulation is repeatable, on the JVM and in JavaScript.

```clojure
(def prng (sim-alea/prng #uuid "e85427c1-ed25-4ed4-9b11-52238d26826e"))

(def route-distribution
  (sim-alea/distribution #:auto-opti{:dstb-name :categorical
                                     :category-probabilities (update-vals routes (constantly 0.5))}
                         prng))

(contains? routes (sim-alea/draw route-distribution))
;; => true
```

## Event registry

The event registry associates a function to each type of event. The function is called with an `event-return`, the event
and its date, the `bucket`, and returns the `event-return` updated:

- `::sim/future-events`: the queue of the events to execute. Add an event with `auto-sim.engine.event-queue/plan`, remove
  one with `cancel` or move it to another date with `postpone`.
- `::sim/state`: the state of the simulation, a map of yours.

- `::sim/prng`: the generator of the model. Give it to each draw: going back in the simulation then forward again draws
  the same values.

Here, a product enters every 100 minutes, four in all, then goes through its operations:

```clojure
(def event-registry
  {:init (fn [event-return _event bucket]
           (let [entered (get-in event-return [::sim/state :entered] 0)
                 route (get routes (sim-alea/draw route-distribution (::sim/prng event-return)))]
             (cond-> (-> event-return
                         (assoc-in [::sim/state :entered] (inc entered))
                         (update ::sim/future-events
                                 sim-queue/plan
                                 {::sim/type :process-operation
                                  ::sim/bucket bucket
                                  :remaining route}))
               (< entered 3) (update ::sim/future-events
                                     sim-queue/plan
                                     {::sim/type :init
                                      ::sim/bucket (+ bucket 100)}))))
   :process-operation (fn [event-return {:keys [remaining]} bucket]
                        (let [[{:keys [pt]} & others] remaining]
                          (update event-return
                                  ::sim/future-events
                                  sim-queue/plan
                                  (if pt
                                    {::sim/type :process-operation
                                     ::sim/bucket (+ bucket pt)
                                     :remaining others}
                                    {::sim/type :end
                                     ::sim/bucket bucket}))))
   :end (fn [event-return _event _bucket] (update-in event-return [::sim/state :done] (fnil inc 0)))})
```

## Sorter

`::sim/sorter` orders the future events. `sim-ordering/sorter` builds it from functions comparing two events: when one
can't order them, the next one is asked. Here, the date first, then the type:

```clojure
(def sorter
  (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)
                       (sim-ordering/types [:init :process-operation :end])))
```

## Model, and execution

The model is a map. It may hold data of yours beside what the engine reads. `initial-snapshot` gives it its first date,
its first state and its first events:

```clojure
(def model
  (sim-engine/initial-snapshot {::sim/prng prng
                                ::sim/sorter sorter
                                ::sim/event-registry event-registry}
                               0
                               {}
                               [{::sim/type :init
                                 ::sim/bucket 0}]))

(def result (sim-engine/run model))

(::sim/state result)
;; => {:entered 4 :done 4}

(::sim/bucket result)
;; => 304
```

# Stopping criteria

`::sim/stopping-criteria` is a vector of maps telling why the execution stopped, with a `::sim/id` and a `::sim/doc`. Several
criteria may be met by the same last execution: the vector holds them all. No exception reaches the caller.

```clojure
(defn causes [model] (mapv ::sim/id (::sim/stopping-criteria (sim-engine/run model))))
```

## No future events

```clojure
(causes model)
;; => [:auto-sim/no-future-events]
```

## An event raises an exception

The usual case is a computation on a `nil` number. The exception is under `::sim/exception`, the event under
`::sim/current-event`:

```clojure
(causes (assoc-in model
          [::sim/event-registry :init]
          (fn [_event-return _event _bucket] (throw (ex-info "Hey" {})))))
;; => [:auto-sim/failed-event-execution]
```

## An event tells an error

An event returning `::sim/errors` stops the execution:

```clojure
(causes (assoc-in model
          [::sim/event-registry :init]
          (fn [event-return _event _bucket] (assoc event-return ::sim/errors [{:foo :bar}]))))
;; => [:auto-sim/error-happens]
```

## Causality

An event can't plan another one in the past:

```clojure
(causes (assoc-in model
          [::sim/event-registry :init]
          (fn [event-return _event _bucket]
            (update event-return ::sim/future-events sim-queue/plan {::sim/type :init
                                                                     ::sim/bucket -1}))))
;; => [:auto-sim/causality-broken]
```

## Type of event not found

```clojure
(causes (update model ::sim/event-registry dissoc :init))
;; => [:auto-sim/execution-not-found]
```

## Sorter not defined

```clojure
(causes (dissoc model ::sim/sorter))
;; => [:auto-sim/missing-sorter]
```

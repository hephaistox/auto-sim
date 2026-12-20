# Introduction

This entity demo uses the `auto-sim.engine.discrete-event` with the low level API. 

# Problem presentation

This demo is a simulation dealing with a basic production system:
- The workshop consists of machines `m1` and `m2`.
- Products are of two kind:
  - The `blue` products are going through that steps
    - `1` minute on machine `m1`
    - `3` minutes on machine `m2`
  - The `purple`  products are going through that steps
    - `1` minute on machine `m3`
    - `3` minutes on machine `m1`

# Implementation with `opt-sim`

With `opt-sim`, one can build a simulation [model](model), build a [probability distribution](route-probability-distribution) to choose a route, create a [sorter](sorter) to organize future events and an [event registry](event-registry) to implement event types.

## Model

The `model` is a map used by the simulation engine to store useful informations like `::sim/state`, `::sim/future-events` and other informations. But it can also contain useful informations for your simulation model :

```clojure
(def model
  #::{:routes {:blue [{:m :m1 :pt 1}
                         {:m :m2 :pt 3}]
                  :purple [{:m :m3 :pt 1}
                           {:m :m1 :pt 3}]}
         :seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})
```

For this demo, the map contains :

- `seed` is the seed for the pseudo random number generator (cf. [prng](https://hephaistox.github.io/auto-opti/index.html/auto-opti.prng.html)). It is useful to always obtain the same result with the same seed, and so to master the randomness of the simulation. 
- `routes` is a map with:
   - `key` the name of the kind of product.
   - an ordered list of operations, each operation defined with:
      - `m` the machine name.
      - `pt` the processing time of this product on this machine.

## Route probability distribution

`route-prob-distribution` is a distribution law that determine the route of a new product. 

The demo uses a probability distribution with a `xoroshiro` prng, initiated with the `model`'s seed. The probability distribution law is a cateogory disribution, returning one of the route name with an equal probability.

So, this will return one of the route name:
```clojure
(require '[auto-opti.distribution :as opt-distribution])
(opt-distribution/draw route-prob-distribution)
;; => :blue
```

To create this distribution law, use the `opt-distribution/distribution` function (see [opti's documentation](https://hephaistox.github.io/auto-opti/index.html/auto-opti.distribution.html#var-distribution) for more details):
```clojure
(require '[auto-opti.prng :as opt-prng])
(opt-distribution/distribution
         {:prng (opt-prng/xoroshiro128 (::seed model))
          :dstb-name :categorical
          :params {:category-probabilities
                     (update-vals (::sim/routes model) (constantly 0.5))}})
```

## Builds the model

The discrete event engine expects the following data in the `model`, stored under keywords in `auto-sim` namespace :
```clojure
(require '[auto-sim :as-alias sim])
```

- `::sim/bucket` (defaulted to `0`) is the `bucket` time to start with.
- `::sim/state` (defaulted to `{}`) is the initial state.
- `::sim/future-events` the ordered list of events scheduled in the future and that are starting point of the simulation.
- `::sim/iteration` (defaulted to `0`) 

Note that this map is most generally richer with also :

- all data you'd like to add for your own needs,
- data necessary for other `auto-sim` features like entities, resources, machines, ...
  
## Event registry

The event registry associates an event type to an event
- Event types are most often keywords
- Event are function with the following signature

```clojure
(fn [event-return event bucket]
    ;; returns the updated event-return
)
```

When the scheduler executes an event, the function receives an `event-return` and can update it:

- `::sim/future-events`: the queue of the events to execute. The event execution can add an event with `auto-sim.engine.event-queue/plan`, so the scheduler will execute it in the future, remove one with `cancel` or move it to another date with `postpone`.
- `::sim/state`: the state of the simulation, some mutable data.

In the case of our demo, there are `3` event types:
* `init` is the event type used to start with

## Sorter

The scheduler uses the `::sim/sorter` to order the future events in the `future-events` queue: it compares two events. One way to create this function is to use `sim-ordering/sorter` helper. Each argument of the function compares two event, if a comparaison can't order two events, then the next argument is tested:

```clojure
(sim-ordering/sorter (sim-ordering/fields ::sim-engine/bucket)
                     (sim-ordering/types [:init :process-operation :end]))
```

# Stopping criteria

Stopping criterias describes how a simulation stops. The `::sim/stopping-criteria` is a vector of maps describing why a simulation execution is stopping. Most often, when a simulation meet a stopping criteria, the simulation stops immeditately but it happens that more than one criteria is met during the same last execution. The vector contains all of that errors.

## No future events
Some simulation model stops when there are no more future events to schedule, in that case a model will contain `::sim/no-future-events`:
```clojure
{::sim/id ::sim/no-future-events, ::sim/doc ["No more future events to execute"]}
```

## When simulation is raising an exception
Let's assume the event execution raises an exception:

```clojure
{:init (fn [event-return _event bucket]
           (throw (ex-info "Hey" {})))}
```

Then, this error will be reported:

```clojure
{::sim/id ::sim/failed-event-execution,
 ::sim/doc ["Internal error - failed execution of event"],
 ::sim/current-event {::sim/type :init, ::sim/bucket 0}, 
 ::sim/exception #error[clojure.lang.ExceptionInfo "Hey" "..."]}
 ```

Please note the typical situation for this is to fail in event design and try to execute Math on `nil` integers which is most often raising exception in clojure.

## Error
Another reason to stop the simulation execution is an error documented during an event execution. Let's assume your event returns a `::sim/errors`, it will stop the execution automatically:

```clojure
(-> model-data
    demo-model
    (assoc-in [::sim/event-registry :init]
        (fn [event-return _ _]
           (-> event-return
             (assoc ::sim/errors [{:foo :bar}]))))
     sim-engine/run
     )
```

## Causality
If your event is not well designed and modify `bucket` wrongly, it may happen the

```clojure
{::sim/id ::sim/causality-broken,
 ::sim/doc ["..."],
 ::sim/current-bucket 0,
 ::sim/event-bucket -1}
```

## Execution not found
When the event type scheduled is not registered, `sim-engine/run` contains this error:

```clojure
{::sim/id = ::sim/execution-not-found
 ::sim/doc = ["...."]
 ::sim/event = {::sim/type :unkown-event-type}
 ::sim/possible-types = [:init :process-operation :end]
 ::sim/not-found-type = :unkown-event-type}
```

## Sorter not defined
If model contains no `::sim-sorter`, `sim-engine/run` will return this error:

```clojure
{::sim/id ::sim/missing-sorter, ::sim/doc ["Event sorter is not defined"]}
```

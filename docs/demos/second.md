# The entity demo
    
The entity demo is the simplest demo to learn a discrete event simulation.

## Problem presentation

The simulation will deal with a basic production system:

- It consists of machines `m1` to `m4` and a transport resource.
- There are 4 entities, of two kind of products:
  - The `blue` products are going through that steps
    - `1` minute on machine `m4`
    - `3` minutes on machine `m2`
    - `2` minutes on machine `m1`
  - The `purple`  products are going through that steps
    - `1` minute on machine `m4`
    - `3` minutes on machine `m2`
    - `2` minutes on machine `m1`
- From a transportation point of view:
    - every product starts with `5` minutes of transportation
    - all products finish on machine `1`
    |    | m1 | m2 | m3 | m4 |
    |----|----|----|----|----|
    | m1 | 0  | 2  | 4  |    |
    | m2 | X  | 0  |    | 4  |
    | m3 | X  | X  | 0  | 4  |
    | m4 | X  | X  | X  | 0  |

## Data modelling
To model this, we decide to create a map, the so-called `model-data` which contains all that data, prepared for event processing:
```
(def model-data
  #::sim-engine{:first-bucket 0
                :waiting-time 100 
                :max-nb-entity 4 
                :routes {:blue [{:m :transport
                                 :pt 5}
                                {:m :m4
                                 :pt 1}
                                {:m :transport
                                 :pt 4}
                                {:m :m2
                                 :pt 3}
                                {:m :transport
                                 :pt 7}
                                {:m :m1
                                 :pt 2}]
                         :purple [{:m :transport
                                   :pt 5}
                                  {:m :m4
                                   :pt 1}
                                  {:m :transport
                                   :pt 4}
                                  {:m :m3
                                   :pt 3}
                                  {:m :transport
                                   :pt 4}
                                  {:m :m1
                                   :pt 1}]}
                ::seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})
```
- `first-bucket` starting time - in terms of bucket
- `waiting-time` models how much bucket of time the simulation pauses before inserting a new product
- `max-nb-entity` number of entity to generate in the model. Note the value is drastically small for demonstration purpose, but it is generally much bigger
- `seed` is the seed for the pseudo random number generator. It is useful for a deterministic result of this solution. Generate a different seed to obtain a different randomness generator.
- `routes` is a map with
   - `key` the name of the kind of product
   - an ordered list of operations, each operation defined with
      - `m` the machine name
      - `pt` the processing time of this product on this machine
      
## Create model
`create-model` is a function turning a [model data](#data-modelling) into a `model`, ready to simulate. Find below the main steps:

### Route probability distribution
`route-prob-distribution` is a distribution law, made to determine the route of a newly product. 

The demo use a probability distribution with a `xoroshiro` prng, initiated with the `model-data`'s seed. The probability distribution law is a cateogory disribution, with an equal probability for all routes.

So, this will return one of the route name:
```
(opt-distribution/draw route-prob-distribution)
```

### Build the model

The `model` is made of:

- all data you need
- `::sim/bucket` the current time bucket.
- `::sim/future-events` the ordered list of events to scheduled and that are starting the simulation.
- `::sim/id` an integer identifying the current snapshot
- `::sim/iteration` that should start with `1` and will be incremented after each simulation iteration.
- `::sim/state` that should be a map
- `::sim/past-events` an empty vector list

An helper called `initial-snapshot` is a one liner to update all of that attributes.

```
(->> [(create-entities-evt first-bucket max-nb-entity waiting-time :CE)]
       (sim-engine/initial-snapshot model-data first-bucket {}))
```

In the case of our demo simulation, the future event list 

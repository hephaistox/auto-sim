(ns auto-sim.production.routings
  "Describes routings and draws them with the generator of the model (decision D-39): `auto-sim.production.routings`
  describes and draws, `auto-sim.production.route` executes the drawn route.

  `routes` maps a `route-id` to a route:
  * `:probability` the weight of that route when one is drawn, `1` by default,
  * `:operations` the ordered operations, each one with:
     * `:m` the machine,
     * `:pt` the processing time: a number, or the definition of a distribution (see `auto-sim.alea/distribution`).

  Routings are generic, they are not tied to a family of problems (D-30). Every draw uses the generator given to
  `start`, so the same seed draws the same routes and the same processing times, on the JVM and in JavaScript."
  (:require
   [auto-sim                  :as-alias sim]
   [auto-sim.alea             :as sim-alea]
   [auto-sim.production.route :as sim-route]))

(defn machines
  "Sorted list of the distinct machines cited by the operations of `routes`."
  [routes]
  (->> routes
       vals
       (mapcat :operations)
       (map :m)
       distinct
       sort))

(defn- operation-distribution
  "The processing time `pt` as is when it is a number, else its distribution built with `prng`."
  [prng pt]
  (if (map? pt) (sim-alea/distribution pt prng) pt))

(defn start
  "Prepares `routes` to be drawn with the generator `prng`.

  Returns the routings: `::sim/routes`, whose processing times are numbers or distributions using `prng`, and
  `::sim/route-dstb`, the distribution of the route ids, weighted by their `:probability`, using `prng` too."
  [routes prng]
  #::sim{:route-dstb (sim-alea/distribution {:auto-opti/dstb-name :categorical
                                             :auto-opti/category-probabilities
                                             (update-vals routes #(get % :probability 1))}
                                            prng)
         :routes (update-vals routes
                              (fn [route]
                                (update route
                                        :operations
                                        (fn [operations]
                                          (mapv
                                           #(update % :pt (partial operation-distribution prng))
                                           operations)))))})

(defn pick-route-id
  "Draws a route id."
  [routings]
  (-> routings
      ::sim/route-dstb
      sim-alea/draw))

(defn draw
  "Draws a route and the processing times of its operations.

  Returns the data of an entity executing that route, see `auto-sim.production.route/entity-data`."
  [routings]
  (let [route-id (pick-route-id routings)
        operations (get-in routings [::sim/routes route-id :operations])]
    (sim-route/entity-data route-id (mapv #(update % :pt sim-alea/resolve) operations))))

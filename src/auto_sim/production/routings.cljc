(ns auto-sim.production.routings
  "Describes routings and draws them with the generator of the model (#37): `auto-sim.production.routings`
  describes and draws, `auto-sim.production.route` executes the drawn route.

  `routes` maps a `route-id` to a route:
  * `:probability` the weight of that route when one is drawn, `1` by default,
  * `:operations` the ordered operations, each one with:
     * `:m` the machine,
     * `:pt` the processing time: a number, or the definition of a distribution (see `auto-sim.alea/distribution`).

  Routings are generic, they are not tied to a family of problems (#37). The same seed draws the same routes and the same
  processing times, on the JVM and in JavaScript. An event draws with the generator of the simulation, `::sim/prng` of its
  `event-return`, so `auto-sim.engine.pilot` going back then forward again draws them again:

  ```clojure
  (let [prng (sim-alea/prng seed)
        routings (sim-routings/start routes prng)]
    {::sim/prng prng
     ::sim/event-registry {:new-product (fn [event-return event bucket]
                                          (let [product (sim-routings/draw routings (::sim/prng event-return))] …))}})
  ```"
  (:require
   [auto-sim                  :as-alias sim]
   [auto-sim.alea             :as sim-alea]
   [auto-sim.engine.anomalies :as sim-anomalies]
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

(defn- operation-anomalies
  [prng route-id {:keys [pt]}]
  (let [context {:route-id route-id}]
    (cond
      (map? pt) (when-let [problem (sim-alea/valid-distribution pt prng)]
                  [(sim-anomalies/anomaly
                    ::sim/processing-time-wrong
                    ["The distribution of a processing time of the route `%s` is not built: `%s`"
                     route-id
                     problem]
                    context)])
      (not (and (number? pt) (not (neg? pt))))
      [(sim-anomalies/anomaly
        ::sim/processing-time-wrong
        ["A processing time of the route `%s` should be a positive number or a distribution, not `%s`"
         route-id
         pt]
        context)])))

(defn anomalies
  "The anomalies of `routes`, drawn with the generator `prng`, as data; empty when there is none (see
  `auto-sim.engine.anomalies`)."
  [routes prng]
  (if-not (and (map? routes) (seq routes))
    [(sim-anomalies/anomaly ::sim/routes-wrong
                            ["The routes should be a map of at least one route, not `%s`" routes]
                            nil)]
    (vec
     (mapcat (fn [[route-id
                   {:keys [operations probability]
                    :or {probability 1}}]]
               (concat
                (when-not (and (number? probability) (not (neg? probability)))
                  [(sim-anomalies/anomaly
                    ::sim/route-probability-wrong
                    ["The probability of the route `%s` should be a positive number, not `%s`"
                     route-id
                     probability]
                    {:route-id route-id})])
                (if (sequential? operations)
                  (mapcat (partial operation-anomalies prng route-id) operations)
                  [(sim-anomalies/anomaly
                    ::sim/operations-wrong
                    ["The operations of the route `%s` should be a vector, not `%s`"
                     route-id
                     operations]
                    {:route-id route-id})])))
      routes))))

(defn- operation-distribution
  "The processing time `pt` as is when it is a number, else its distribution built with `prng`."
  [prng pt]
  (if (map? pt) (sim-alea/distribution pt prng) pt))

(defn start
  "Prepares `routes` to be drawn with the generator `prng`.

  Returns the routings: `::sim/routes`, whose processing times are numbers or distributions using `prng`, and
  `::sim/route-dstb`, the distribution of the route ids, weighted by their `:probability`, using `prng` too.

  Returns `nil` and logs a warning when they are misconfigured, see [[anomalies]]."
  [routes prng]
  (when (sim-anomalies/none? (anomalies routes prng) `start)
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
                                             operations)))))}))

(defn pick-route-id
  "Draws a route id with `prng`, else with the generator given to [[start]]."
  ([routings] (pick-route-id routings nil))
  ([routings prng]
   (-> routings
       ::sim/route-dstb
       (sim-alea/draw prng))))

(defn draw
  "Draws a route and the processing times of its operations with `prng`, else with the generator given to [[start]].

  Returns the data of an entity executing that route, see `auto-sim.production.route/entity-data`."
  ([routings] (draw routings nil))
  ([routings prng]
   (let [route-id (pick-route-id routings prng)
         operations (get-in routings [::sim/routes route-id :operations])]
     (sim-route/entity-data route-id (mapv #(update % :pt sim-alea/resolve prng) operations)))))

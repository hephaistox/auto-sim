(ns auto-sim.production.routings-test
  (:require
   [auto-opti                    :as-alias opti]
   [auto-opti.prng               :as opt-prng]
   [auto-sim                     :as-alias sim]
   [auto-sim.production.routings :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")

(defn- prng
  []
  (opt-prng/prng #::opti{:prng-name :xoroshiro128
                         :seed seed}))

(def routes
  {:blue {:probability 0.3
          :operations [{:m :m4
                        :pt #::opti{:dstb-name :uniform
                                    :a 10
                                    :b 15}}
                       {:m :m2
                        :pt 3}]}
   :purple {:probability 0.7
            :operations [{:m :m4
                          :pt 2}
                         {:m :m3
                          :pt #::opti{:dstb-name :uniform
                                      :a 1
                                      :b 2}}]}})

(deftest machines-test
  (is (= [:m2 :m3 :m4] (sut/machines routes)) "Distinct machines, sorted")
  (is (empty? (sut/machines {})) "No routes yields no machines")
  (is (= [:m1 :m2] (sut/machines {:blue {:operations [{:m :m2} {:m :m1} {:m :m2}]}}))
      "Machines are de-duplicated and sorted within a single route"))

(deftest start-test
  (let [routings (sut/start routes (prng))]
    (is (= 3 (get-in routings [::sim/routes :blue :operations 1 :pt]))
        "A numeric processing time is kept as is")
    (is (not (number? (get-in routings [::sim/routes :blue :operations 0 :pt])))
        "A distribution definition becomes a distribution")
    (is (some? (::sim/route-dstb routings)) "The route ids get a distribution")))

(deftest draw-test
  (let [draws (fn []
                (let [routings (sut/start routes (prng))]
                  (vec (repeatedly 20 #(sut/draw routings)))))
        d (draws)]
    (is
     (= d (draws))
     "The same seed draws the same routes and the same processing times (N-17: durations use the generator)")
    (is (every? #(contains? #{:blue :purple} (::sim/route-id %)) d)
        "Drawn route ids come from the routes")
    (is (every? #(every? (comp number? :pt) (::sim/route %)) d)
        "Drawn processing times are numbers")
    (is (= #{:blue :purple} (set (map ::sim/route-id d))) "Both routes are drawn over 20 draws")
    (is (every? (fn [{::sim/keys [route-id route]}]
                  (= (mapv :m route) (mapv :m (get-in routes [route-id :operations]))))
                d)
        "The drawn route keeps the machines of its operations, in order")))

(deftest draw-portable-test
  (is (= [#::sim{:route-id :purple
                 :route [{:m :m4
                          :pt 2}
                         {:m :m3
                          :pt 1.2676784416327695}]}
          #::sim{:route-id :purple
                 :route [{:m :m4
                          :pt 2}
                         {:m :m3
                          :pt 1.048496565676451}]}]
         (let [routings (sut/start routes (prng))] [(sut/draw routings) (sut/draw routings)]))
      "The same draws on the JVM and in JavaScript (this expected value runs on both)"))


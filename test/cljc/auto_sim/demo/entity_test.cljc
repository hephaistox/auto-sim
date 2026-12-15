(ns auto-sim.demo.entity-test
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti                  :as-alias opti]
   [auto-opti.prng             :as opt-prng]
   [auto-sim.demo.entity       :as sut]
   [auto-sim.simulation-engine :as sim-engine]))

(deftest validation-test
  (is (nil? (sim-engine/validate-model (sut/model))))
  (is (nil? (sim-engine/validate-registry (sut/registries (opt-prng/prng
                                                           #::opti{:prng-name :xoroshiro128
                                                                   :seed [4965052502050351187
                                                                          8171162042901641346]})))))
  (is (nil? (sim-engine/validate-middleware-data [] {})))
  (is (nil? (sim-engine/validate-stopping-criteria-data [[::sim-engine/iteration-nth
                                                          #::sim-engine{:n 30}]]
                                                        {})))
  "entity demo pass validation")

(deftest run-test
  (is (nil? (sim-engine/validate-response (sim-engine/scheduler (sut/model)))))
  (is (= 15
         (-> (sut/model)
             sim-engine/scheduler
             sim-engine/extract-snapshot
             ::sim-engine/date))))

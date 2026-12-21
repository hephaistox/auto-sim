(ns auto-sim.engine.model-generators-prop-test
  "Checks the generated models are coherent (#19), and varied enough for the property tests relying on them."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.entity           :as sim-entity]
   [auto-sim.engine.model-generators :as sut]
   [auto-sim.engine.scheduler        :as sim-engine]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defspec models-run-to-their-criterion-without-error-test
         500
         (prop/for-all [model-data (sut/gen-model-data)]
                       (let [snapshot (-> (sut/->model model-data)
                                          (sut/add-criterion model-data)
                                          sim-engine/continue)]
                         (and (contains? #{[::sim/no-future-events] [::sim/iteration-stopping]
                                           [::sim/bucket-stopping]}
                                         (sut/stopping-ids snapshot))
                              (empty? (sim-entity/errors (::sim/state snapshot)))))))

(defspec models-are-finite-test
         500
         (prop/for-all [model-data (sut/gen-model-data)]
                       (let [snapshot (sim-engine/continue (sut/->model model-data))]
                         (and (= [::sim/no-future-events] (sut/stopping-ids snapshot))
                              (empty? (sim-entity/errors (::sim/state snapshot)))))))

(defspec size-is-a-parameter-test
         50
         (prop/for-all [model-data
                        (sut/gen-model-data {:max-resources 1
                                             :max-types 1
                                             :max-events 1})]
                       (and (= 1 (count (:resources model-data)) (count (:types model-data)))
                            (>= 1 (count (:events model-data))))))

(deftest models-cover-the-edge-cases-test
  ;; A fixed seed, for the coverage not to change from one execution to the other
  (let [models (gen/generate (gen/vector (sut/gen-model-data) 300) 30 19)
        covered? (fn [pred] (boolean (some pred models)))
        final #(sim-engine/continue (sut/->model %))]
    (is (covered? #(empty? (:events %))) "No initial event")
    (is (covered? #(some (comp zero? :capacity) (vals (:resources %)))) "Zero capacity")
    (is (covered? #(not= (count (:types %)) (count (:priorities %)))) "Types without priority")
    (is (covered? (fn [model-data]
                    (->> (sut/trajectory (sut/->model model-data))
                         (some (fn [{::sim/keys [state]}]
                                 (some #(< 1 (count (::sim/queue %)))
                                       (vals (::sim/resource state))))))))
        "Several events waiting for a resource")
    (is (covered? (fn [model-data]
                    (->> (final model-data)
                         ::sim/past-events
                         (map ::sim/bucket)
                         (partition 2 1)
                         (some #(apply = %)))))
        "Simultaneous events")))

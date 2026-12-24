(ns auto-sim.engine.anomalies-test
  (:require
   [auto-sim                                :as-alias sim]
   [auto-sim.engine.anomalies               :as sut]
   [auto-sim.engine.event-ordering          :as sim-ordering]
   [auto-sim.engine.rc                      :as sim-rc]
   [auto-sim.engine.rc.resource.consumption :as sim-rc-consumption]
   [auto-sim.engine.scheduler               :as sim-engine]
   [auto-sim.engine.stopping-criteria       :as sim-sc]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def ^:private valid-model
  (-> #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)
                                          (sim-ordering/types [:a]))
             :event-registry {:a (fn [event-return _ _] event-return)}}
      (sim-engine/initial-snapshot 2
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}])
      (sim-rc/define-resource nil nil :m {::sim/capacity 0})
      (sim-sc/stop-iteration 10)))

(defn- ids [anomalies] (mapv ::sim/id anomalies))

(defn- ids-with [& assoc-in-args] (ids (sut/model (apply assoc-in valid-model assoc-in-args))))

(deftest model-test
  (is (= [] (sut/model valid-model)) "A valid model has no anomaly")
  (is (= [] (sut/model (sim-engine/continue valid-model)))
      "Neither has a snapshot of its execution")
  (is (= [::sim/model-wrong] (ids (sut/model nil))))
  (is (= [::sim/event-registry-wrong ::sim/missing-sorter] (ids (sut/model {})))
      "Every anomaly is given")
  (is (= [::sim/missing-sorter] (ids-with [::sim/sorter] nil)))
  (is (= [::sim/execution-wrong] (ids-with [::sim/event-registry :b] nil)))
  (is (= [::sim/bucket-wrong] (ids-with [::sim/bucket] 1.5)))
  (is (= [::sim/stopping-definition-wrong] (ids-with [::sim/stopping-definition] [:stop])))
  (is (= [::sim/stopping-definition-wrong] (ids-with [::sim/stopping-definition] :stop)))
  (is (= [::sim/model-wrong] (mapv ::sim/id (sut/model '(0 0 0)))))
  (is (= [::sim/state-wrong] (ids-with [::sim/state] 12)))
  (is (= [::sim/resource-wrong] (ids-with [::sim/state ::sim/resource] 12)))
  (is (= [::sim/future-events-wrong] (ids-with [::sim/future-events] {:a 1})))
  (is (= [::sim/event-wrong] (ids-with [::sim/future-events 0] :a)))
  (is (= [::sim/execution-not-found] (ids-with [::sim/future-events 0 ::sim/type] :unknown)))
  (is (= [::sim/bucket-wrong] (ids-with [::sim/future-events 0 ::sim/bucket] nil)))
  (is (= [::sim/causality-broken] (ids-with [::sim/future-events 0 ::sim/bucket] 1)))
  (is (= [::sim/entity-not-found] (ids-with [::sim/future-events 0 ::sim/entity-id] 1)))
  (is (= []
         (ids (sut/model (-> valid-model
                             (assoc-in [::sim/state ::sim/entity 1 ::sim/created] 0)
                             (assoc-in [::sim/future-events 0 ::sim/entity-id] 1))))))
  (is (= [::sim/resource-wrong] (ids-with [::sim/state ::sim/resource :m ::sim/capacity] -1)))
  (is (= {::sim/id ::sim/resource-wrong
          ::sim/doc ["The `%s` of the resource `%s` should be %s, not `%s`"
                     ::sim/capacity
                     :m
                     "a natural integer"
                     1.5]
          ::sim/resource-name :m
          ::sim/field ::sim/capacity}
         (first (sut/model
                 (assoc-in valid-model [::sim/state ::sim/resource :m ::sim/capacity] 1.5))))
      "An anomaly tells what is wrong and what is expected"))

(deftest constructors-test
  (is (nil? (sim-ordering/sorter (sim-ordering/fields ::sim/bucket) nil)))
  (is (nil? (sim-ordering/types :a)))
  (is (nil? (sim-ordering/sorter (sim-ordering/types nil)))
      "What is built with something not built is not built")
  (is (nil? (sim-rc-consumption/compare-by-order nil)))
  (is (nil? (sim-engine/initial-snapshot {} nil {} [])))
  (is (nil? (sim-engine/initial-snapshot {} 0 [:not-a-map] [])))
  (is (nil? (sim-engine/initial-snapshot {} 0 {} [:not-an-event])))
  (is (nil? (sim-engine/initial-snapshot {} 0 {} :not-a-vector)))
  (is (= [::sim/bucket-wrong ::sim/state-wrong ::sim/future-events-wrong]
         (mapv ::sim/id (sut/snapshot nil 12 :none)))
      "Each wrong parameter is named")
  (is (nil? (sim-rc/define-resource valid-model nil nil :r {::sim/capacity -1})))
  (is (nil? (sim-rc/define-resource valid-model nil nil :r {::sim/renewable? nil})))
  (is (nil? (sim-sc/stop-bucket valid-model nil)))
  (is (nil? (sim-sc/stop-iteration valid-model :a)))
  (is (nil? (sim-sc/stop-state-contains valid-model :a)))
  (is (nil? (-> valid-model
                (sim-rc/define-resource nil nil :r {::sim/queue :a})
                (sim-rc/define-resource nil nil :r2 {})
                sim-sc/stop-now
                sim-engine/continue))
      "A model not built goes through the next steps")
  (is (nil? (sim-engine/run-to valid-model nil)))
  (is (nil? (sim-engine/run nil))))

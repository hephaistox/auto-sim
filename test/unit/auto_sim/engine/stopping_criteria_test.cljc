(ns auto-sim.engine.stopping-criteria-test
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.entity            :as sim-entity]
   [auto-sim.engine.stopping-criteria :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; *********************************************
;; Private API
;; *********************************************

(deftest stop-bucket-sd-test
  (is (nil? ((sut/stop-bucket-sd 2)
             #::sim{:bucket 1
                    :future-events [#::sim{:bucket 2}]}))
      "The next event is dated at the required bucket: it is executed, no stop")
  (is (nil? ((sut/stop-bucket-sd 2)
             #::sim{:bucket 1
                    :future-events []}))
      "Without next event, the bucket criterion does not stop (no-future-events does)")
  (is (= #::sim{:doc ["Stops before bucket %d, as bucket %d is required" 3 2]
                :id ::sim/bucket-stopping
                :context {:stopping-bucket 2
                          :snapshot-bucket 2
                          :next-bucket 3}}
         ((sut/stop-bucket-sd 2)
          #::sim{:bucket 2
                 :future-events [#::sim{:bucket 3}]}))
      "The next event is dated after the required bucket: stops before it (#63)")
  (is (some? ((sut/stop-bucket-sd nil) #::sim{:bucket 2})) "A `nil` bucket stops immediately"))

(deftest stop-iteration-sd
  (is (nil? ((sut/stop-iteration-sd 12) #::sim{::sim/iteration 10}))
      "Iteration in the future doesn't trigger the stopping criteria")
  (is (= #::sim{:doc ["Stops at iteration %d as required" 12]
                :id ::sim/iteration-stopping
                :context {:stopping-iteration 12
                          :snapshot-iteration 12}}
         ((sut/stop-iteration-sd 12) #::sim{::sim/iteration 12}))
      "When the iteration is reached, the stopping criteria is triggered")
  (is (= #::sim{:doc ["Stops at iteration %d (requiring %d)" 100 12]
                :id ::sim/iteration-stopping
                :context {:stopping-iteration 12
                          :snapshot-iteration 100}}
         ((sut/stop-iteration-sd 12) #::sim{::sim/iteration 100}))
      "When the iteration is reached, the stopping criteria is triggered"))

(deftest stop-now-sd-test
  (is (= #::sim{:doc ["Stop now."]
                :id ::sim/stop-now
                :context nil}
         ((sut/stop-now-sd) {}))))

(deftest stop-state-contains-sd-test
  (is (nil? ((sut/stop-state-contains-sd #::sim{:state-path [:foo :bar]}) {:foo {}}))
      "If the path is not present, returns no error.")
  (is (= #::sim{:doc ["Stops as state contains `%s` in `%s`" true [:foo :bar]]
                :id ::sut/state-contains
                :context #::sim{:snapshot-state {:foo {:bar true}}
                                :state-entry true}}
         ((sut/stop-state-contains-sd [:foo :bar]) #::sim{:state {:foo {:bar true}}})))
  (is (nil? ((sut/stop-state-contains-sd [:foo :bar]) #::sim{:state {:foo {:bar false}}}))
      "`false` does not stop")
  (is (nil? ((sut/stop-state-contains-sd [:foo :bar]) #::sim{:state {:foo {:bar nil}}}))
      "`nil` does not stop"))

;; *********************************************
;; Public API
;; *********************************************

(deftest eval-test
  (is (= [#::sim{:doc ["Stop now."]
                 :id ::sim/stop-now
                 :context nil}]
         (sut/eval [(sut/stop-now-sd)] {}))
      "The stopping criteria `stop-now` stops the whole evaluation")
  (is (= [] (sut/eval [(sut/stop-state-contains-sd #::sim{:state-path [:foo]})] {}))
      "A criteria which is not matched")
  (is (= [#::sim{:doc ["Stop now."]
                 :id ::sim/stop-now
                 :context nil}]
         (sut/eval [(sut/stop-state-contains-sd #::sim{:state-path [:foo]}) (sut/stop-now-sd)] {}))
      "The second criteria does match"))

(deftest stop-entity-error-sd-test
  (let [stop (sut/stop-entity-error-sd)
        state (-> {}
                  (sim-entity/create 1 :product :foo {})
                  (sim-entity/create 1 :product :bar {}))]
    (is (nil? (stop {::sim/state state})) "Without error, no stop")
    (is (nil? (stop {})))
    (is (= [::sim/entity-error {:foo [::sim/already-created]}]
           (-> (stop {::sim/state (sim-entity/create state 2 :product :foo {})})
               (update ::sim/errors update-vals (partial mapv ::sim/why))
               ((juxt ::sim/id ::sim/errors))))
        "The faulty entity and its errors are given")))

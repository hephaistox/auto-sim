(ns auto-sim.engine.stopping-criteria-test
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.stopping-criteria :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; *********************************************
;; Private API
;; *********************************************

(deftest stop-bucket-sd-test
  (is (nil? ((sut/stop-bucket-sd 2) #::sim{:bucket 1}))
      "A bucket in the future doesn't trigger the stopping criteria")
  (is (= #::sim{:doc ["Stops at bucket %d as required" 2]
                :id ::sim/bucket-stopping
                :context {:stopping-bucket 2
                          :snapshot-bucket 2}}
         ((sut/stop-bucket-sd 2) #::sim{:bucket 2}))
      "When the bucket is reached, the stopping criteria is triggered")
  (is (= #::sim{:doc ["Stops at bucket %d (requiring %d)" 3 2]
                :id ::sim/bucket-stopping
                :context {:stopping-bucket 2
                          :snapshot-bucket 3}}
         ((sut/stop-bucket-sd 2) #::sim{:bucket 3}))
      "When a bucket is exceeded, the stopping criteria is triggered"))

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
         ((sut/stop-state-contains-sd [:foo :bar]) #::sim{:state {:foo {:bar true}}}))))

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


(ns auto-sim.engine.middleware-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.middleware     :as sut]
   [auto-sim.engine.scheduler      :as sim-engine]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- handler
  [event-return event bucket]
  (update event-return ::sim/state assoc (::sim/type event) bucket))

(def ^:private event-return
  #::sim{:state {:foo :bar}
         :future-events [{:foo :bar}]})

(def ^:private response
  #::sim{:state {:foo :bar
                 :a 3}
         :future-events [{:foo :bar}]})

(deftest wrap-tap-request-test
  (is (= response ((sut/wrap-tap-request handler) event-return {::sim/type :a} 3))
      "The handler is executed and its returned value is returned"))

(deftest wrap-tap-response-test
  (is (= response ((sut/wrap-tap-response handler) event-return {::sim/type :a} 3))
      "The handler is executed and its returned value is returned"))

(deftest wrap-rendering-test
  (let [rendered (atom [])]
    (is (= response
           ((sut/wrap-rendering #(swap! rendered conj %) handler) event-return {::sim/type :a} 3)))
    (is (= [{:foo :bar
             :a 3}]
           @rendered)
        "The state returned by the handler is rendered")))

(deftest wrap-test
  (let [calls (atom [])
        log (fn [id]
              (fn [handler]
                (fn [event-return event bucket]
                  (swap! calls conj id)
                  (handler event-return event bucket))))]
    (is (= response
           ((sut/wrap [(log :inner) (log :outer)] handler) event-return {::sim/type :a} 3)))
    (is (= [:outer :inner] @calls) "The last middleware is the outermost")
    (is (= response ((sut/wrap [] handler) event-return {::sim/type :a} 3)) "No middleware")))

(deftest wrap-event-registry-test
  (let [rendered (atom [])]
    (-> #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
               :event-registry {:a handler
                                :b handler}}
        (sut/wrap-event-registry [(partial sut/wrap-rendering #(swap! rendered conj %))])
        (sim-engine/initial-snapshot 0
                                     {}
                                     [#::sim{:type :b
                                             :bucket 2}
                                      #::sim{:type :a
                                             :bucket 1}])
        sim-engine/continue)
    (is (= [{:a 1}
            {:a 1
             :b 2}]
           @rendered)
        "The engine executes the middlewares around each event")))

(ns auto-sim.demo-entity-test
  (:require
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-opti.distribution         :as opt-distribution]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]))

(def model-data
  #::{:routes {:blue [{:m :m1
                       :pt 1}
                      {:m :m2
                       :pt 3}]
               :purple [{:m :m3
                         :pt 1}
                        {:m :m1
                         :pt 3}]}
      :seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"})

(def seed #uuid "e85427c1-ed25-4ed4-9b11-52238d26826e")
(def routes
  {:blue [{:m :m1
           :pt 1}
          {:m :m2
           :pt 3}]
   :purple [{:m :m3
             :pt 1}
            {:m :m1
             :pt 3}]})

(-> {:seed seed
     :params {:category-probabilities (keys routes)}
     :dstb-name :categorical-equiproba}
    opt-distribution/distribution
    opt-distribution/draw)

(defn demo-model
  [{::keys [routes seed]}]
  (let [route-proba (->> routes
                         keys
                         count
                         (/ 1.))
        route-prob-distribution (opt-distribution/distribution
                                 {:seed seed
                                  :params {:category-probabilities (-> routes
                                                                       (update-vals (constantly
                                                                                     route-proba)))}
                                  :dstb-name :categorical})]
    (->
      model-data
      (assoc ::sim/future-events [#::sim{:type :init
                                         :bucket 0}]
             ;;TODO Move sorter to have bucket first
             ::sim/sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket)
                                               (sim-ordering/types [:init :process-operation :end]))
             ::sim/event-registry
             {:init (fn [event-return _event bucket]
                      (let [{::keys [nb]
                             :or {nb 0}}
                            (::sim/state event-return)]
                        (cond-> event-return
                          :else (update-in [::sim/state ::nb] (fnil inc 0))
                          :else (update ::sim/future-events
                                        (fnil conj [])
                                        (let [route-kw (opt-distribution/draw
                                                        route-prob-distribution)
                                              route (get routes route-kw)]
                                          {::sim/bucket bucket
                                           ::route-kw route-kw
                                           ::remain-route route
                                           ::sim/type :process-operation}))
                          (< nb 4) (update ::sim/future-events
                                           (fnil conj [])
                                           {::sim/bucket (+ 100 bucket)
                                            ::sim/type :init}))))
              :process-operation (fn [event-return event bucket]
                                   (let [{::keys [remain-route route-kw]} event
                                         [{:keys [pt m]} & rremain-route] remain-route]
                                     (if (empty? remain-route)
                                       (update event-return
                                               ::sim/future-events
                                               (fnil conj [])
                                               {::sim/bucket bucket
                                                ::route-kw route-kw
                                                ::sim/type :end})
                                       (update event-return
                                               ::sim/future-events
                                               (fnil conj [])
                                               {::sim/bucket (+ bucket pt)
                                                ::route-kw route-kw
                                                ::remain-route rremain-route
                                                ::machine m
                                                ::sim/type :process-operation}))))
              :end (fn [event-return _event _bucket] event-return)}))))

(deftest assembly-test
  (is (= [25 404 [::sim/no-future-events]]
         ((juxt (comp count ::sim/past-events)
                ::sim/bucket
                (comp (partial map ::sim/id) ::sim/stopping-criteria))
          (-> model-data
              demo-model
              sim-engine/run)))
      "A simple run in normal conditions")
  (is (= [::sim/failed-event-execution]
         (->> (-> model-data
                  demo-model
                  (assoc-in [::sim/event-registry :init] (fn [_ _ _] (throw (ex-info "Hey" {}))))
                  sim-engine/run)
              ::sim/stopping-criteria
              (map ::sim/id)))
      "When an exception happens during execution")
  (is (= [::sim/error-happens]
         (->> (-> model-data
                  demo-model
                  (assoc-in [::sim/event-registry :init]
                            (fn [event-return _ _]
                              (-> event-return
                                  (assoc ::sim/errors [{:foo :bar}]))))
                  sim-engine/run)
              ::sim/stopping-criteria
              (map ::sim/id)))
      "When an error happens during execution")
  (is (= [:auto-sim/causality-broken]
         (->> (-> model-data
                  demo-model
                  (assoc-in [::sim/event-registry :init]
                            (fn [event-return _ _]
                              (-> event-return
                                  (update ::sim/future-events
                                          conj
                                          #::sim{:bucket -1
                                                 :type :init}))))
                  sim-engine/run)
              ::sim/stopping-criteria
              (map ::sim/id)))
      "When an event \"try\" breaks causality, i.e. try to execute an event in the past.")
  (is (= [:auto-sim/execution-not-found]
         (->> (-> model-data
                  demo-model
                  (assoc ::sim/future-events [{::sim/type :unkown-event-type}])
                  sim-engine/run)
              ::sim/stopping-criteria
              (map ::sim/id)))
      "When an event type is not defined in the registry")
  (is (= [::sim/missing-sorter]
         (->> (-> model-data
                  demo-model
                  (dissoc ::sim/sorter)
                  sim-engine/run)
              ::sim/stopping-criteria
              (map ::sim/id)))
      "When sorter is missing during execution"))

(comment
  (-> model-data
      demo-model
      sim-engine/run)
  ;;
)

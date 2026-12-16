(ns auto-sim.engine.discrete-event-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.discrete-event :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim.engine.event-ordering :as sim-ordering]))

;; ********************************************************************************
;;  Helpers
;; ********************************************************************************

(def order-stub (sim-ordering/sorter (sim-ordering/fields :foo) (sim-ordering/types [:a :b :c])))

(deftest initial-snapshot-test
  (is (= #::sim{:iteration 1
                :bucket 10
                :state {}
                :past-events []
                :future-events []}
         (sut/initial-snapshot {} 10 nil nil))
      "Empty state and future-events")
  (is (= #::sim{:iteration 1
                :bucket 0
                :state {:foo :bar}
                :past-events []
                :future-events [{:a :b}]}
         (sut/initial-snapshot {} 0 {:foo :bar} [{:a :b}]))
      "State and future events are copied"))

(deftest continue-test
  (is (= #::sim{:stopping-criteria [#::sim{:id ::sim/missing-sorter
                                           :doc ["Event sorter is not defined"]}]
                :iteration 1
                :bucket 0
                :state {}
                :past-events []
                :future-events []}
         (-> {}
             (sut/initial-snapshot 0 {} nil)
             sut/continue))
      "A missing sorter is a stopping criteria")
  (is
   (= #::sim{:stopping-criteria [#::sim{:id ::sim/no-future-events
                                        :doc ["No more future events to execute"]}]
             :iteration 1
             :bucket 0
             :state {}
             :past-events []
             :sorter order-stub
             :future-events []}
      (-> #::sim{:sorter order-stub}
          (sut/initial-snapshot 0 {} nil)
          sut/continue))
   "When there are no future events, the stopping criteria is raised, no modification is made on the snapshot")
  (is
   (=
    #::sim{:stopping-criteria
           [#::sim{:id ::sim/execution-not-found
                   :doc
                   ["Event has an unknown event type `%s` (event is `%s`, possible values are `%s`)"
                    :a
                    #::sim{:type :a}
                    []]
                   :event #::sim{:type :a}
                   :not-found-type :a
                   :possible-types []}]
           :iteration 1
           :bucket 0
           :state {}
           :sorter order-stub
           :past-events [#::sim{:type :a}]
           :future-events []}
    (-> #::sim{:sorter order-stub}
        (sut/initial-snapshot 0 {} [#::sim{:type :a}])
        sut/continue))
   "When no event execution is found, the stopping criteria is raised, no modification is made on the snapshot")
  (is
   (= #::sim{:iteration 2
             :bucket 2
             :state {:foo 1}
             :past-events [#::sim{:type :a
                                  :bucket 2}]
             :future-events []
             :stopping-criteria [#::sim{:id ::sim/no-future-events
                                        :doc ["No more future events to execute"]}]}
      (-> #::sim{:sorter order-stub
                 :event-registry {:a (fn [event-return _ _]
                                       (-> event-return
                                           (update-in [::sim/state :foo] (fnil inc 0))))}}
          (sut/initial-snapshot 0
                                {}
                                [#::sim{:type :a
                                        :bucket 2}])
          sut/continue
          (dissoc ::sim/sorter ::sim/event-registry)))
   "A simple event execution advances id and iteration, bucket is advanced to the event bucket, state is modified. Execution stops with no future events as no more event are existing.")
  (is
   (= #::sim{:iteration 3
             :bucket 5
             :state {:foo 2}
             :past-events [#::sim{:type :a
                                  :bucket 2}
                           #::sim{:type :a
                                  :bucket 5}]
             :future-events []
             :stopping-criteria [#::sim{:id ::sim/no-future-events
                                        :doc ["No more future events to execute"]}]}
      (-> (-> #::sim{:sorter order-stub
                     :event-registry {:a (fn [event-return _ _]
                                           (-> event-return
                                               (update-in [::sim/state :foo] (fnil inc 0))))}}
              (sut/initial-snapshot 0
                                    {}
                                    [#::sim{:type :a
                                            :bucket 2}
                                     #::sim{:type :a
                                            :bucket 5}])
              sut/continue)
          (dissoc ::sim/sorter ::sim/event-registry)))
   "A doubled execution of the same event advances twice id and iteration. State is modified twice also. Past events are stored in the execution order.")
  (is (= #::sim{:bucket 0
                :future-events [#::sim{:type :a
                                       :bucket 5}]
                :iteration 2
                :state {}
                :past-events [#::sim{:type :a
                                     :bucket 2}]
                :stopping-criteria [#::sim{:id ::sim/error-happens
                                           :doc
                                           ["Errors has been documented during event execution: %s"
                                            [{::sim/why :test}]]
                                           :current-event #::sim{:type :a
                                                                 :bucket 2}
                                           :errors [{::sim/why :test}]}]}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (assoc ::sim/errors [#::sim{:why :test}])))}}
             (sut/initial-snapshot 0
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}
                                    #::sim{:type :a
                                           :bucket 5}])
             sut/continue
             (dissoc ::sim/sorter ::sim/event-registry)))
      "When an event returns an `error`, a stopping criteria is added, the event execution stops")
  (is
   (= #::sim{:iteration 3
             :bucket 10
             :state {:foo 2
                     :bar 1}
             :past-events [#::sim{:type :b
                                  :bucket 2}
                           #::sim{:type :a
                                  :bucket 10}]
             :future-events []
             :stopping-criteria [#::sim{:id ::sim/no-future-events
                                        :doc ["No more future events to execute"]}]}
      (-> #::sim{:sorter order-stub
                 :event-registry {:a (fn [event-return _ _]
                                       (-> event-return
                                           (update-in [::sim/state :foo] (comp inc (fnil inc 0)))))
                                  :b (fn [{::sim/keys [state future-events]} _ _]
                                       #::sim{:future-events (conj future-events
                                                                   #::sim{:type :a
                                                                          :bucket 10})
                                              :state (update state :bar (fnil inc 0))})}}
          (sut/initial-snapshot 0
                                {}
                                [#::sim{:type :b
                                        :bucket 2}])
          sut/continue
          (dissoc ::sim/sorter ::sim/event-registry)))
   "An event creating an event is working. Each state update is executed. Past-events are stored in the execution order.")
  (is
   (=
    #::sim{:iteration 1
           :bucket 10
           :state {}
           :past-events [#::sim{:type :a
                                :bucket 2}]
           :future-events []
           :stopping-criteria
           [#::sim{:id ::sim/causality-broken
                   :doc
                   ["Internal error - causality-broken: bucket is %d, next-event bucket is %d (event is `%s`)"
                    10
                    2
                    #::sim{:type :a
                           :bucket 2}]
                   :current-bucket 10
                   :event-bucket 2}]}
    (-> #::sim{:sorter order-stub
               :event-registry {:a (fn [event-return _ _]
                                     (-> event-return
                                         (update-in [::sim/state :foo] (fnil inc 0))))}}
        (sut/initial-snapshot 10
                              {}
                              [#::sim{:type :a
                                      :bucket 2}])
        sut/continue
        (dissoc ::sim/sorter ::sim/event-registry)))
   "When causality is broken, there is no advancement on `id` and `iteration`. The faulty event is moved to `past-events`")
  (is (= #::sim{:bucket 1
                :future-events []
                :iteration 2
                :state {}
                :past-events [#::sim{:type :a
                                     :bucket 2}]
                :stopping-criteria [#::sim{:id ::sim/failed-event-execution
                                           :doc ["Internal error - failed execution of event"]
                                           :current-event #::sim{:type :a
                                                                 :bucket 2}
                                           :exception true}]}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [_ _ _] (throw (ex-info "test" {})))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}])
             sut/continue
             (select-keys [::sim/id
                           ::sim/iteration
                           ::sim/bucket
                           ::sim/state
                           ::sim/past-events
                           ::sim/stopping-criteria
                           ::sim/future-events])
             (update-in [::sim/stopping-criteria 0 ::sim/exception] some?)))
      "When execution is failing, returns a failed-event-execution"))

(deftest run-to-test
  (is (= #::sim{:iteration 1
                :bucket 1}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 20}
                                    #::sim{:type :a
                                           :bucket 30}
                                    #::sim{:type :a
                                           :bucket 40}])
             (sut/run-to 0)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket before the current one, no event is executed")
  (is (= #::sim{:iteration 2
                :bucket 20}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 20}
                                    #::sim{:type :a
                                           :bucket 30}
                                    #::sim{:type :a
                                           :bucket 40}])
             (sut/run-to 5)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket when no event occur, stops at the first event after")
  (is (= #::sim{:iteration 3
                :bucket 30}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 20}
                                    #::sim{:type :a
                                           :bucket 30}
                                    #::sim{:type :a
                                           :bucket 40}])
             (sut/run-to 30)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket when an event occur")
  (is (= #::sim{:iteration 3
                :bucket 30}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 20}
                                    #::sim{:type :a
                                           :bucket 30}
                                    #::sim{:type :a
                                           :bucket 40}])
             (sut/run-to 25)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket when no event occur, stops at the first event after"))

(deftest run-iteration-test
  (is (= 2
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}
                                    #::sim{:type :a
                                           :bucket 2}
                                    #::sim{:type :a
                                           :bucket 2}])
             (sut/run-iteration 2)
             ::sim/iteration))
      "The run-iteration stops at the iteration asked")
  (is (= #::sim{:iteration 2
                :bucket 2}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (-> event-return
                                              (update-in [::sim/state :foo] (fnil inc 0))))}}
             (sut/initial-snapshot 1
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}
                                    #::sim{:type :a
                                           :bucket 2}
                                    #::sim{:type :a
                                           :bucket 2}])
             (sut/run-iteration 2)
             (select-keys [::sim/iteration ::sim/bucket])))
      "The run-iteration stops at the iteration asked"))


;;TODO Add a test, stopping, then continue again;

(deftest event-stopping-criteria-test
  (is
   (= #::sim{:iteration 2
             :bucket 0
             :state {:foo 1}
             :past-events [#::sim{:type :a
                                  :bucket 2}]
             :future-events [#::sim{:type :a
                                    :bucket 9}]
             :stopping-criteria [#::sim{:id ::stop-asked}]}
      (-> #::sim{:sorter order-stub
                 :event-registry {:a (fn [event-return _ _]
                                       (-> event-return
                                           (update-in [::sim/state :foo] (fnil inc 0))
                                           (update ::sim/future-events
                                                   conj
                                                   #::sim{:type :a
                                                          :bucket 9})
                                           (assoc ::sim/stopping-criteria
                                                  [#::sim{:id ::stop-asked}])))}}
          (sut/initial-snapshot 0
                                {}
                                [#::sim{:type :a
                                        :bucket 2}])
          sut/continue
          (dissoc ::sim/sorter ::sim/event-registry)))
   "An event returning a stopping criteria: its state and future events are applied, it is counted as executed without advancing the current bucket (as for errors), the run stops with that criteria"))

(deftest resume-test
  (let [model (-> #::sim{:sorter order-stub
                         :event-registry
                         {:a (fn [event-return _ _]
                               (update-in event-return [::sim/state :foo] (fnil inc 0)))}}
                  (sut/initial-snapshot 0
                                        {}
                                        [#::sim{:type :a
                                                :bucket 2}
                                         #::sim{:type :a
                                                :bucket 5}])
                  (sut/run-iteration 2))]
    (is (= [2 {:foo 1}] [(::sim/iteration model) (::sim/state model)])
        "The first run stops at iteration 2")
    (is
     (= #::sim{:iteration 3
               :bucket 5
               :state {:foo 2}
               :stopping-criteria [#::sim{:id ::sim/no-future-events
                                          :doc ["No more future events to execute"]}]}
        (-> model
            sut/clear-stopping-definition
            sut/clear-stopping-criteria
            sut/continue
            (select-keys [::sim/iteration ::sim/bucket ::sim/state ::sim/stopping-criteria])))
     "Once the stopping definition and criteria are cleared, the execution continues from that snapshot")))


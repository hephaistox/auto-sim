(ns auto-sim.engine.scheduler-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.event-ordering :as sim-ordering]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.scheduler      :as sut]))

;; ********************************************************************************
;;  Helpers
;; ********************************************************************************

(def order-stub (sim-ordering/sorter (sim-ordering/fields :foo) (sim-ordering/types [:a :b :c])))

(defn- strip-seq
  "The future events as a vector, without the sequence numbers (#63), tested on their own in `sequence-test`."
  [snapshot]
  (let [strip (fn [events] (mapv #(dissoc % ::sim/seq) events))
        strip-doc (fn [doc]
                    (cond-> doc
                      (::sim/event doc) (update ::sim/event dissoc ::sim/seq)
                      (::sim/current-event doc) (update ::sim/current-event dissoc ::sim/seq)
                      (::sim/doc doc)
                      (update ::sim/doc (fn [d] (mapv #(if (map? %) (dissoc % ::sim/seq) %) d)))))]
    (cond-> snapshot
      (contains? snapshot ::sim/past-events) (update ::sim/past-events strip)
      (contains? snapshot ::sim/future-events) (update ::sim/future-events
                                                       (comp strip sim-queue/events))
      (contains? snapshot ::sim/stopping-criteria) (update ::sim/stopping-criteria
                                                           #(mapv strip-doc %)))))

(defn- continue [model] (strip-seq (sut/continue model)))

(defn- run-to [model bucket] (strip-seq (sut/run-to model bucket)))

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
      "State and future events are copied")
  (let [prng (sim-alea/prng #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")]
    (is (identical? prng (::sim/prng (sut/initial-snapshot #::sim{:prng prng} 0 {} nil)))
        "The generator of the model is kept as it is")
    (is (not (contains? (sut/initial-snapshot {} 0 {} nil) ::sim/prng)) "Without generator, none")))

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
             continue))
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
          continue))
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
        continue))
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
          continue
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
              continue)
          (dissoc ::sim/sorter ::sim/event-registry)))
   "A doubled execution of the same event advances twice id and iteration. State is modified twice also. Past events are stored in the execution order.")
  (is
   (= #::sim{:bucket 2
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
          continue
          (dissoc ::sim/sorter ::sim/event-registry)))
   "When an event returns an `error`, a stopping criteria is added, the event execution stops; the event is executed, so the current bucket advances to its own (#63)")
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
                                       #::sim{:future-events (sim-queue/plan future-events
                                                                             #::sim{:type :a
                                                                                    :bucket 10})
                                              :state (update state :bar (fnil inc 0))})}}
          (sut/initial-snapshot 0
                                {}
                                [#::sim{:type :b
                                        :bucket 2}])
          continue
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
        continue
        (dissoc ::sim/sorter ::sim/event-registry)))
   "When causality is broken, there is no advancement on `id` and `iteration`. The faulty event is moved to `past-events`")
  (is (= #::sim{:bucket 2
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
             continue
             (select-keys [::sim/id
                           ::sim/iteration
                           ::sim/bucket
                           ::sim/state
                           ::sim/past-events
                           ::sim/stopping-criteria
                           ::sim/future-events])
             (update-in [::sim/stopping-criteria 0 ::sim/exception] some?)))
      "When execution is failing, returns a failed-event-execution")
  (is (= #::sim{:bucket 1
                :future-events []
                :iteration 2
                :state {:foo :bar}
                :past-events [#::sim{:type :a}]
                :stopping-criteria [#::sim{:id ::sim/failed-event-execution
                                           :doc ["Event has no date (event is `%s`)"
                                                 #::sim{:type :a}]
                                           :current-event #::sim{:type :a}}]}
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (assoc event-return ::sim/state :executed))}}
             (sut/initial-snapshot 1 {:foo :bar} [#::sim{:type :a}])
             continue
             (select-keys [::sim/iteration
                           ::sim/bucket
                           ::sim/state
                           ::sim/past-events
                           ::sim/stopping-criteria
                           ::sim/future-events])))
      "An event without date is not executed, it returns a failed-event-execution"))

(deftest prng-test
  (let [seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"
        expected (let [p (sim-alea/prng seed)] (vec (repeatedly 6 #(sim-alea/as-double p 0 1))))
        ;; returns a new map, without the generator
        draw-evt (fn [{::sim/keys [prng state future-events]} event bucket]
                   #::sim{:state (update state :draws conj (sim-alea/as-double prng 0 1))
                          :future-events (sim-queue/plan future-events
                                                         (assoc event ::sim/bucket (inc bucket)))})
        model #(sut/initial-snapshot #::sim{:prng (sim-alea/prng seed)
                                            :sorter (sim-ordering/sorter (sim-ordering/fields
                                                                          ::sim/bucket))
                                            :event-registry {:draw draw-evt}}
                                     0
                                     {:draws []}
                                     [#::sim{:type :draw
                                             :bucket 0}])
        draws #(get-in % [::sim/state :draws])
        m (model)]
    (is (= (take 3 expected) (draws (sut/run-to m 2)))
        "Each event draws with the generator of the model, whatever the map it returns")
    (is (= (drop 3 expected) (draws (sut/run-to m 2)))
        "It has advanced: running the same snapshot again draws the next values")
    (is (= (take 3 expected) (draws (sut/run-to (model) 2)))
        "Built again from its seed, the model draws the same values")
    (is (= expected
           (-> (model)
               (sut/run-to 2)
               (sut/run-to 5)
               draws))
        "The returned snapshot keeps the generator, to go on")))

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
             (run-to 0)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket before the current one, no event is executed")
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
             (run-to 5)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket when no event occur, stops before the first event after (#63)")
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
             (run-to 30)
             (select-keys [::sim/iteration ::sim/bucket])))
      "Run to a bucket when an event occur")
  (is
   (= #::sim{:iteration 2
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
          (run-to 25)
          (select-keys [::sim/iteration ::sim/bucket])))
   "Run to a bucket between two events: the first is executed, the run stops before the second (#63)"))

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
             :bucket 2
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
                                                   sim-queue/plan
                                                   #::sim{:type :a
                                                          :bucket 9})
                                           (assoc ::sim/stopping-criteria
                                                  [#::sim{:id ::stop-asked}])))}}
          (sut/initial-snapshot 0
                                {}
                                [#::sim{:type :a
                                        :bucket 2}])
          continue
          (dissoc ::sim/sorter ::sim/event-registry)))
   "An event returning a stopping criteria: its state and future events are applied, it is counted as executed and the current bucket advances to its own (#63), the run stops with that criteria"))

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

(deftest sequence-test
  (let [model (-> #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                         :event-registry {:a (fn [event-return _ _] event-return)
                                          :spawn (fn [event-return _ bucket]
                                                   (update event-return
                                                           ::sim/future-events
                                                           sim-queue/plan
                                                           #::sim{:type :a
                                                                  :bucket bucket
                                                                  :name :spawned}))
                                          :reschedule (fn [event-return _ _]
                                                        (update
                                                         event-return
                                                         ::sim/future-events
                                                         (fn [future-events]
                                                           (sim-queue/postpone
                                                            future-events
                                                            (some #(when (= :late (::sim/name %)) %)
                                                                  (sim-queue/events future-events))
                                                            5))))}}
                  (sut/initial-snapshot 0
                                        {}
                                        [#::sim{:type :a
                                                :bucket 3
                                                :name :late}
                                         #::sim{:type :spawn
                                                :bucket 1
                                                :name :spawn}
                                         #::sim{:type :a
                                                :bucket 5
                                                :name :first-at-5}
                                         #::sim{:type :reschedule
                                                :bucket 2
                                                :name :reschedule}
                                         #::sim{:type :a
                                                :bucket 1
                                                :name :also-at-1}])
                  sut/continue)]
    (is
     (=
      [[:spawn 1 2] [:also-at-1 1 5] [:spawned 1 6] [:reschedule 2 4] [:first-at-5 5 3] [:late 5 7]]
      (mapv (juxt ::sim/name ::sim/bucket ::sim/seq) (::sim/past-events model)))
     "Initial events are numbered in their order; at equal date, the first queued runs first; a new event gets the next number; a rescheduled event gets a new number, so it runs after the events already queued at its new date (#63)")))

(deftest returned-future-events-test
  (let [run (fn [change]
              (-> #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                         :event-registry {:change
                                          (fn [event-return _ _]
                                            (update event-return ::sim/future-events change))
                                          :a (fn [event-return _ _] event-return)}}
                  (sut/initial-snapshot 0
                                        {}
                                        [#::sim{:type :change
                                                :bucket 1}
                                         #::sim{:type :a
                                                :bucket 2}
                                         #::sim{:type :a
                                                :bucket 3}])
                  sut/continue))
        summary (juxt #(mapv ::sim/bucket (::sim/past-events %))
                      #(mapv ::sim/id (::sim/stopping-criteria %)))]
    (is (= [[1 3] [::sim/no-future-events]]
           (summary (run #(sim-queue/cancel % (sim-queue/next-event %)))))
        "A cancelled event is not executed")
    (is (= [[1 3] [::sim/no-future-events]]
           (summary (run #(filter (comp odd? ::sim/bucket) (sim-queue/events %)))))
        "A collection of events replaces the future events")
    (is (= [[1] [::sim/no-future-events]] (summary (run (constantly nil))))
        "Without future events, the run ends")
    (is (= [[1] [::sim/failed-event-execution]]
           (summary (run #(conj %
                                #::sim{:type :a
                                       :bucket 4}))))
        "An event added with `conj` would be lost: the event execution fails")))

(deftest errors-with-stopping-criteria-test
  (is (= [::stop-asked ::sim/error-happens]
         (-> #::sim{:sorter order-stub
                    :event-registry {:a (fn [event-return _ _]
                                          (assoc event-return
                                                 ::sim/stopping-criteria [#::sim{:id ::stop-asked}]
                                                 ::sim/errors [#::sim{:why :test}]))}}
             (sut/initial-snapshot 0
                                   {}
                                   [#::sim{:type :a
                                           :bucket 2}])
             sut/continue
             ::sim/stopping-criteria
             (->> (mapv ::sim/id))))
      "An event returning both a stopping criteria and errors keeps its errors (#63)"))

(deftest temporary-stop-test
  (let [model (-> #::sim{:sorter order-stub
                         :event-registry {:a (fn [event-return _ _] event-return)}}
                  (sut/initial-snapshot 0
                                        {}
                                        [#::sim{:type :a
                                                :bucket 2}
                                         #::sim{:type :a
                                                :bucket 5}]))]
    (is (not (contains? (sut/run-to model 3) ::sim/stopping-definition))
        "`run-to` leaves no stopping criterion in the returned snapshot (#63)")
    (is (not (contains? (sut/run-iteration model 2) ::sim/stopping-definition))
        "`run-iteration` leaves no stopping criterion in the returned snapshot (#63)")
    (is (= [::sim/no-future-events]
           (->> (-> model
                    (sut/run-to 3)
                    sut/continue
                    ::sim/stopping-criteria)
                (mapv ::sim/id)))
        "Continuing after `run-to` runs to the end, the causes of the previous stop are not kept")
    (is (= 1
           (-> model
               (assoc ::sim/stopping-definition [(fn [_] nil)])
               (sut/run-to 3)
               ::sim/stopping-definition
               count))
        "The stopping definition of the model is given back")))


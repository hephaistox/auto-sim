(ns auto-sim.engine.discrete-event-prop-test
  "Property tests of the engine (REQ-SIM-003, 004, 006, 011 to 017, 022, 025; #20).

  Stopping criteria are tested in `auto-sim.engine.stopping-criteria-prop-test`."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.discrete-event   :as sut]
   [auto-sim.engine.event-queue      :as sim-queue]
   [auto-sim.engine.model-generators :as sim-gen]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]))

;; *********************************************
;; Helpers
;; *********************************************

(defn- progress
  "What two equivalent runs share"
  [snapshot]
  (-> snapshot
      (select-keys [::sim/bucket ::sim/iteration ::sim/state ::sim/past-events ::sim/future-events])
      (update ::sim/future-events sim-queue/events)))

(defn- wrap-executions
  "Replaces each event execution `f` of the `model` with `(wrapper f)`"
  [model wrapper]
  (update model ::sim/event-registry update-vals wrapper))

(def ^:private gen-nth-event
  "The sequence number of an event, which may not exist"
  (gen/choose 1 15))

(defn- wrap-nth-event
  "Changes the event return of the event whose sequence number is `n`"
  [model n change]
  (wrap-executions model
                   (fn [f]
                     (fn [event-return event bucket]
                       (cond-> (f event-return event bucket)
                         (= n (::sim/seq event)) change)))))

(defn- executed? [snapshot n] (boolean (some #(= n (::sim/seq %)) (::sim/past-events snapshot))))

;; *********************************************
;; Reference engine
;; *********************************************

(defn- reference-run
  "Reference engine, to check any change of the future events queue (#8): as simple as possible, it looks for the next
  event among all of them. It stops on an error, as the engine. It is written without the sorter nor the engine, for models of the generators only."
  [model {:keys [priorities]}]
  (let [type-rank (zipmap priorities (range))
        order (juxt ::sim/bucket #(get type-rank (::sim/type %) 1000) ::sim/seq)
        number (fn [events next-seq]
                 (reduce (fn [[acc next-seq] event]
                           (if (::sim/seq event)
                             [(conj acc event) next-seq]
                             [(conj acc (assoc event ::sim/seq next-seq)) (inc next-seq)]))
                         [[] next-seq]
                         events))]
    (loop [[future-events next-seq] (number (::sim/future-events model) 1)
           state (::sim/state model)
           bucket (::sim/bucket model)
           past-events []
           errors nil]
      (if (or (empty? future-events) errors)
        #::sim{:bucket bucket
               :iteration (inc (count past-events))
               :state state
               :past-events past-events
               :future-events (vec (sort-by order future-events))}
        (let [event (reduce (fn [e1 e2] (if (pos? (compare (order e1) (order e2))) e2 e1))
                            future-events)
              execution (get-in model [::sim/event-registry (::sim/type event)])
              event-return (execution #::sim{:state state
                                             :future-events (filterv #(not= event %) future-events)}
                                      event
                                      (::sim/bucket event))]
          (recur (number (::sim/future-events event-return) next-seq)
                 (::sim/state event-return)
                 (::sim/bucket event)
                 (conj past-events event)
                 (::sim/errors event-return)))))))

(defspec engine-follows-the-reference-engine-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [model (sim-gen/->model model-data)]
                         (= (reference-run model model-data) (progress (sut/continue model))))))

(defn- by-seq
  "The events of `future-events` in the order they were planned: the reference engine does not sort them"
  [future-events]
  (sort-by ::sim/seq (sim-queue/events future-events)))

(def ^:private gen-queue-change
  "A change of the events already planned by an event execution"
  (gen/elements
   [;; Cancels one event out of two
    (fn [future-events] (reduce sim-queue/cancel future-events (take-nth 2 (by-seq future-events))))
    ;; Postpones all the events
    (fn [future-events]
      (reduce #(sim-queue/postpone %1 %2 (inc (::sim/bucket %2)))
              future-events
              (by-seq future-events)))
    ;; Plans again, at the same date, the event planned first: it is now after the simultaneous ones
    (fn [future-events]
      (if-let [event (first (by-seq future-events))]
        (sim-queue/postpone future-events event (::sim/bucket event))
        future-events))
    ;; Plans a copy of each event
    (fn [future-events] (reduce sim-queue/plan future-events (by-seq future-events)))]))

(defspec changed-queue-follows-the-reference-engine-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data) n gen-nth-event change gen-queue-change]
                       (let [model (wrap-executions (sim-gen/->model model-data)
                                                    (fn [f]
                                                      (fn [event-return event bucket]
                                                        (f (cond-> event-return
                                                             (= n (::sim/seq event))
                                                             (update ::sim/future-events change))
                                                           event
                                                           bucket))))
                             ;; An event cancelled or copied breaks the life of its entity: the exceptions kept in
                             ;; the state differ from one run to the other
                             without-state #(dissoc % ::sim/state)]
                         (= (without-state (reference-run model model-data))
                            (without-state (progress (sut/continue model)))))))

;; *********************************************
;; Trajectory
;; *********************************************

(defspec time-never-goes-back-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [snapshot (sut/continue (sim-gen/->model model-data))
                             buckets (map ::sim/bucket (::sim/past-events snapshot))]
                         (and (= buckets (sort buckets))
                              (= (or (last buckets) 0) (::sim/bucket snapshot))))))

(defspec
 no-event-is-lost-nor-duplicated-test
 300
 (prop/for-all
  [model-data (sim-gen/gen-model-data)]
  (let [count-planned (fn [f]
                        (fn [event-return event bucket]
                          (let [res (f event-return event bucket)]
                            (update-in res
                                       [::sim/state ::nb-planned]
                                       (fnil + 0)
                                       (- (count (sim-queue/events (::sim/future-events res)))
                                          (count (sim-queue/events (::sim/future-events
                                                                    event-return))))))))
        model (wrap-executions (sim-gen/->model model-data) count-planned)]
    (every? (fn [{::sim/keys [past-events future-events state]}]
              (let [seqs (map ::sim/seq (concat past-events (sim-queue/events future-events)))]
                (and (= (+ (count (:events model-data)) (::nb-planned state 0)) (count seqs))
                     (= (range 1 (inc (count seqs))) (sort seqs)))))
            (sim-gen/trajectory model)))))

(defspec an-iteration-executes-one-event-test
         300
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (->> (sim-gen/trajectory (sim-gen/->model model-data))
                            (map-indexed vector)
                            (every? (fn [[idx {::sim/keys [iteration past-events]}]]
                                      (and (= (inc idx) iteration) (= idx (count past-events))))))))

(defspec execution-is-deterministic-test
         300
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [run #(-> (sim-gen/->model model-data)
                                      (sim-gen/add-criterion model-data)
                                      sut/continue)
                             [run1 run2] [(run) (run)]]
                         (and (= (progress run1) (progress run2))
                              (= (::sim/stopping-criteria run1) (::sim/stopping-criteria run2))))))

(defspec resuming-gives-the-same-trajectory-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data) k (gen/choose 0 40)]
                       (let [model (sim-gen/->model model-data)]
                         (= (progress (sut/continue model))
                            (progress (sut/continue (sut/run-iteration model k)))))))

;; *********************************************
;; Stops
;; *********************************************

(defspec unknown-type-stops-the-execution-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data) type-idx gen/nat]
                       (let [{:keys [types]} model-data
                             unknown (nth types (mod type-idx (count types)))
                             model (sim-gen/->model model-data)
                             [before from] (split-with #(not= unknown (::sim/type %))
                                                       (::sim/past-events (sut/continue model)))
                             stopped (sut/continue
                                      (update model ::sim/event-registry dissoc unknown))]
                         (and (= (into (vec before) (take 1) from) (::sim/past-events stopped))
                              (= [(if (seq from) ::sim/execution-not-found ::sim/no-future-events)]
                                 (sim-gen/stopping-ids stopped))
                              ;; The faulty event is not executed, so it is no iteration
                              (= (inc (count before)) (::sim/iteration stopped))))))

(defspec event-before-the-current-date-breaks-causality-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data) bucket (gen/choose 0 6)]
                       (let [model (assoc (sim-gen/->model model-data) ::sim/bucket bucket)
                             late? (some #(< (::sim/bucket %) bucket) (::sim/future-events model))
                             stopped (sut/continue model)]
                         (if late?
                           (and (= [::sim/causality-broken] (sim-gen/stopping-ids stopped))
                                (= (::sim/state model) (::sim/state stopped))
                                (= 1 (count (::sim/past-events stopped))))
                           (= [::sim/no-future-events] (sim-gen/stopping-ids stopped))))))

(defspec event-without-date-fails-after-all-the-others-test
         500
         (prop/for-all [model-data (sim-gen/gen-model-data) explicit-nil? gen/boolean]
                       (let [model (sim-gen/->model model-data)
                             complete (sut/continue model)
                             undated (cond-> {::sim/type (first (:types model-data))}
                                       explicit-nil? (assoc ::sim/bucket nil))
                             ;; Queued last, so the sequence numbers of the initial events are the same
                             stopped (sut/continue (update model ::sim/future-events conj undated))
                             without-seq (fn [snapshot]
                                           (mapv #(dissoc % ::sim/seq)
                                                 (::sim/past-events snapshot)))]
                         (and (= [::sim/failed-event-execution] (sim-gen/stopping-ids stopped))
                              (= (conj (without-seq complete) undated) (without-seq stopped))
                              (nil? (sim-queue/next-event (::sim/future-events stopped)))
                              (= (inc (::sim/iteration complete)) (::sim/iteration stopped))
                              (= (select-keys complete [::sim/bucket ::sim/state])
                                 (select-keys stopped [::sim/bucket ::sim/state]))))))

(defspec
 errors-are-kept-with-the-stopping-criteria-test
 500
 (prop/for-all
  [model-data (sim-gen/gen-model-data) n gen-nth-event errors? gen/boolean stop? gen/boolean]
  (let [model (sim-gen/->model model-data)
        complete (sut/continue model)
        stopped (sut/continue (wrap-nth-event model
                                              n
                                              #(cond-> %
                                                 errors? (assoc ::sim/errors [:an-error])
                                                 stop? (assoc ::sim/stopping-criteria
                                                              [{::sim/id ::a-stop}]))))]
    (if (and (executed? complete n) (or errors? stop?))
      (and (= (cond-> []
                stop? (conj ::a-stop)
                errors? (conj ::sim/error-happens))
              (sim-gen/stopping-ids stopped))
           (= (when errors? [:an-error]) (some ::sim/errors (::sim/stopping-criteria stopped)))
           (= n (::sim/seq (peek (::sim/past-events stopped))))
           ;; The event is executed, the trajectory goes on as if it has not stopped
           (= (progress complete)
              (progress (sut/continue
                         (assoc stopped ::sim/event-registry (::sim/event-registry model))))))
      (= (progress complete) (progress stopped))))))

(defspec failing-execution-keeps-the-state-before-it-test
         500
         (prop/for-all
          [model-data (sim-gen/gen-model-data) n gen-nth-event]
          (let [model (sim-gen/->model model-data)
                complete (sut/continue model)
                stopped (sut/continue
                         (wrap-nth-event model n (fn [_] (throw (ex-info "Failing event" {})))))]
            (if (executed? complete n)
              (let [before (->> (sim-gen/trajectory model)
                                (take-while #(not (executed? % n)))
                                last)]
                (and (= [::sim/failed-event-execution] (sim-gen/stopping-ids stopped))
                     (= (::sim/state before) (::sim/state stopped))
                     (= (rest (sim-queue/events (::sim/future-events before)))
                        (sim-queue/events (::sim/future-events stopped)))
                     (= n (::sim/seq (peek (::sim/past-events stopped))))))
              (= (progress complete) (progress stopped))))))

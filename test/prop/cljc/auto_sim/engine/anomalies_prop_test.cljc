(ns auto-sim.engine.anomalies-prop-test
  "The check of a model (#59) against the generated ones (#19): no false alarm on a valid model, the anomaly of what is
  broken in it, and no exception whatever it holds."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.anomalies        :as sut]
   [auto-sim.engine.model-generators :as sim-gen]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]))

;; *********************************************
;; Generators
;; *********************************************

(def ^:private gen-not-function
  "Neither a function nor a collection"
  (gen/elements [nil 12 "a" 1.5]))

(def ^:private gen-not-integer (gen/elements [nil 1.5 "1" :a]))

(defn- gen-broken-event
  "An event with one thing wrong, and the kind of its anomaly"
  [types]
  (gen/let [event (gen/hash-map ::sim/type (gen/elements types) ::sim/bucket (gen/choose 0 10))
            not-integer gen-not-integer
            early (gen/choose -10 -1)
            not-event gen-not-function
            [id event] (gen/elements [[::sim/event-wrong not-event]
                                      [::sim/execution-not-found (assoc event ::sim/type :unknown)]
                                      [::sim/bucket-wrong (assoc event ::sim/bucket not-integer)]
                                      [::sim/causality-broken (assoc event ::sim/bucket early)]
                                      [::sim/entity-not-found
                                       (assoc event ::sim/entity-id :unknown)]])]
    {:id id
     :break #(update % ::sim/future-events (fn [events] (conj (vec events) event)))}))

(defn- gen-broken-resource
  "A resource of the model with one field wrong"
  [resource-names]
  (gen/let [resource-name (gen/elements resource-names)
            [field value] (gen/elements [[::sim/capacity -1]
                                         [::sim/capacity 1.5]
                                         [::sim/capacity nil]
                                         [::sim/consumption []]
                                         [::sim/queue {}]
                                         [::sim/renewable? "yes"]])]
    {:id ::sim/resource-wrong
     :break #(assoc-in % [::sim/state ::sim/resource resource-name field] value)}))

(defn- gen-broken-field
  "A field of the model itself with a wrong value"
  [types]
  (gen/let [event-type (gen/elements types)
            not-function gen-not-function
            [id path value]
            (gen/elements
             [[::sim/event-registry-wrong [::sim/event-registry] not-function]
              [::sim/execution-wrong [::sim/event-registry event-type] not-function]
              [::sim/missing-sorter [::sim/sorter] not-function]
              [::sim/bucket-wrong [::sim/bucket] 1.5]
              [::sim/stopping-definition-wrong [::sim/stopping-definition] [not-function]]
              [::sim/future-events-wrong [::sim/future-events] 12]])]
    {:id id
     :break #(assoc-in % path value)}))

(def ^:private gen-broken-model
  "The data of a valid model, and one way to break it"
  (gen/let [{:keys [types resources]
             :as model-data}
            (sim-gen/gen-model-data)
            breakage (gen/one-of [(gen-broken-event types)
                                  (gen-broken-resource (vec (keys resources)))
                                  (gen-broken-field types)])]
    (assoc breakage :model-data model-data)))

(def ^:private checked-paths
  "What `sut/model` reads in a model"
  [[]
   [::sim/event-registry]
   [::sim/sorter]
   [::sim/bucket]
   [::sim/stopping-definition]
   [::sim/future-events]
   [::sim/state]
   [::sim/state ::sim/entity]
   [::sim/state ::sim/resource]
   [::sim/state ::sim/resource :r0]])

;; *********************************************
;; Properties
;; *********************************************

(defspec valid-models-have-no-anomaly-test
         300
         ;; At each step of the execution: the next snapshots hold entities, consumptions and queues
         (prop/for-all [model-data (sim-gen/gen-model-data)]
                       (let [model (sim-gen/->model model-data)]
                         (every? (comp empty? sut/model) (cons model (sim-gen/trajectory model))))))

(defspec broken-models-have-the-anomaly-of-their-breakage-test
         500
         (prop/for-all [{:keys [model-data id break]} gen-broken-model]
                       (= [id]
                          (->> (break (sim-gen/->model model-data))
                               sut/model
                               (mapv ::sim/id)))))

(defspec checking-never-throws-test
         500
         (prop/for-all [model-data
                        (sim-gen/gen-model-data)
                        path
                        (gen/elements checked-paths)
                        value
                        gen/any-printable-equatable]
                       (let [model (sim-gen/->model model-data)]
                         (vector? (sut/model (if (= [] path) value (assoc-in model path value)))))))

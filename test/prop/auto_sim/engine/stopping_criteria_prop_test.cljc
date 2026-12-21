(ns auto-sim.engine.stopping-criteria-prop-test
  "Property tests of the stopping criteria (REQ-SIM-007, 018, 019, 020, 021, 022), alone then driving the engine.

  `test/prop` is in no alias nor shadow-cljs build: run it with `bb prop-test`, as the CI does in its own job."
  (:require
   [auto-sim                          :as-alias sim]
   [auto-sim.engine.discrete-event    :as sim-engine]
   [auto-sim.engine.event-ordering    :as sim-ordering]
   [auto-sim.engine.event-queue       :as sim-queue]
   [auto-sim.engine.stopping-criteria :as sut]
   [clojure.test.check.clojure-test   :refer [defspec]]
   [clojure.test.check.generators     :as gen]
   [clojure.test.check.properties     :as prop]))

;; *********************************************
;; Generators
;; *********************************************

(def ^:private flags [:a :b :c])

(def ^:private gen-bucket "Around the dates of the events, outside included" (gen/choose -2 40))

(def ^:private gen-iteration (gen/choose -2 40))

(defn- gen-event-of
  [gen-children]
  (gen/let [delay (gen/choose 0 8)
            flag (gen/frequency [[3 (gen/return nil)] [1 (gen/elements flags)]])
            children gen-children]
    {:delay delay
     :flag flag
     :children children}))

(def ^:private gen-event
  "An event raises `:flag` in the state if any, and plans its `:children`, `:delay` after it: 0 gives simultaneous
  events. The tree is finite, so is the simulation."
  (gen/recursive-gen (fn [inner] (gen-event-of (gen/vector inner 0 3)))
                     (gen-event-of (gen/return []))))

(defn- plan
  [bucket
   {:keys [delay]
    :as event}]
  (assoc event ::sim/type :event ::sim/bucket (+ bucket delay)))

(defn- execute
  [{::sim/keys [state future-events]} {:keys [flag children]} bucket]
  #::sim{:state (cond-> (update state :executed (fnil inc 0))
                  flag (assoc-in [:flags flag] bucket))
         :future-events (reduce sim-queue/plan future-events (map #(plan bucket %) children))})

(def ^:private gen-model
  (gen/fmap (fn [events]
              (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields
                                                                                ::sim/bucket))
                                                  :event-registry {:event execute}}
                                           0
                                           {}
                                           (map #(plan 0 %) events)))
            (gen/vector gen-event 0 6)))

(def ^:private gen-criterion
  "A criterion as data, so that a failure is readable"
  (gen/one-of [(gen/tuple (gen/return :bucket) gen-bucket)
               (gen/tuple (gen/return :iteration) gen-iteration)
               (gen/tuple (gen/return :state-contains) (gen/elements flags))
               (gen/return [:now])]))

(defn- add-criterion
  [model [kind arg]]
  (case kind
    :bucket (sut/stop-bucket model arg)
    :iteration (sut/stop-iteration model arg)
    :state-contains (sut/stop-state-contains model [:flags arg])
    :now (sut/stop-now model)))

;; *********************************************
;; Helpers
;; *********************************************

(defn- ids [snapshot] (mapv ::sim/id (::sim/stopping-criteria snapshot)))

(defn- progress
  "What two equivalent runs share: everything but the stopping causes and definition"
  [snapshot]
  (select-keys snapshot
               [::sim/bucket ::sim/iteration ::sim/state ::sim/past-events ::sim/future-events]))

(defn- n-executed [snapshot] (count (::sim/past-events snapshot)))

;; *********************************************
;; Criteria alone
;; *********************************************

(defspec bucket-stops-iff-next-event-is-after-test
         1000
         (prop/for-all
          [stopping-bucket gen-bucket next-buckets (gen/fmap sort (gen/vector gen-bucket 0 4))]
          (= (boolean (some-> (first next-buckets)
                              (> stopping-bucket)))
             (some? ((sut/stop-bucket-sd stopping-bucket)
                     #::sim{:bucket 0
                            :future-events (mapv #(hash-map ::sim/bucket %) next-buckets)})))))

(defspec iteration-stops-iff-reached-test
         1000
         (prop/for-all [iteration gen-iteration snapshot-iteration gen-iteration]
                       (= (>= snapshot-iteration iteration)
                          (some? ((sut/stop-iteration-sd iteration)
                                  #::sim{:iteration snapshot-iteration})))))

(defspec state-contains-stops-iff-a-value-is-there-test
         1000
         (prop/for-all [path
                        (gen/vector (gen/elements flags) 1 4)
                        other-path
                        (gen/vector (gen/elements flags) 1 4)
                        v
                        (gen/one-of
                         [(gen/return nil) gen/boolean gen/small-integer gen/string-ascii])]
                       (let [state (assoc-in {} other-path v)
                             expected (get-in state path)
                             cause ((sut/stop-state-contains-sd path) #::sim{:state state})]
                         (if expected
                           (= #::sim{:snapshot-state state
                                     :state-entry expected}
                              (::sim/context cause))
                           (nil? cause)))))

(defspec eval-returns-every-cause-in-order-test
         1000
         (prop/for-all [causes (gen/vector (gen/one-of [(gen/return nil) gen/small-integer]) 0 10)]
                       (= (filterv some? causes)
                          (sut/eval (mapv (fn [cause] (constantly cause)) causes) {}))))

;; *********************************************
;; Criteria driving the engine
;; *********************************************

(defspec run-to-executes-exactly-the-events-up-to-the-bucket-test
         1000
         (prop/for-all
          [model gen-model bucket gen-bucket]
          (let [complete (sim-engine/continue model)
                stopped (sim-engine/run-to model bucket)]
            (and (= (filterv #(<= (::sim/bucket %) bucket) (::sim/past-events complete))
                    (::sim/past-events stopped))
                 (every? #(> (::sim/bucket %) bucket)
                         (sim-queue/events (::sim/future-events stopped)))
                 ;; The current bucket is the one of the last executed event
                 (= (::sim/bucket (peek (::sim/past-events stopped)) 0) (::sim/bucket stopped))
                 (= (if (nil? (sim-queue/next-event (::sim/future-events stopped)))
                      [::sim/no-future-events]
                      [::sim/bucket-stopping])
                    (ids stopped))))))

(defspec run-iteration-stops-at-the-iteration-test
         1000
         (prop/for-all [model gen-model iteration gen-iteration]
                       (let [complete (sim-engine/continue model)
                             stopped (sim-engine/run-iteration model iteration)
                             ;; Iterations start at 1, the one of the last snapshot is the end of the simulation
                             expected (-> iteration
                                          (max 1)
                                          (min (::sim/iteration complete)))]
                         (and (= expected (::sim/iteration stopped))
                              (= (subvec (::sim/past-events complete) 0 (dec expected))
                                 (::sim/past-events stopped))
                              (= (if (nil? (sim-queue/next-event (::sim/future-events stopped)))
                                   [::sim/no-future-events]
                                   [::sim/iteration-stopping])
                                 (ids stopped))))))

(defspec stop-now-executes-nothing-test
         500
         (prop/for-all [model gen-model]
                       (let [stopped (sim-engine/continue (sut/stop-now model))]
                         (and (zero? (n-executed stopped))
                              (= (::sim/state model) (::sim/state stopped))
                              (= (if (nil? (sim-queue/next-event (::sim/future-events model)))
                                   [::sim/no-future-events]
                                   [::sim/stop-now])
                                 (ids stopped))))))

(defspec state-contains-stops-right-after-the-first-event-raising-it-test
         1000
         (prop/for-all [model gen-model flag (gen/elements flags)]
                       (let [past-events (::sim/past-events (sim-engine/continue model))
                             [before from] (split-with #(not= flag (:flag %)) past-events)]
                         (= (into (vec before) (take 1) from)
                            (::sim/past-events (sim-engine/continue
                                                (sut/stop-state-contains model [:flags flag])))))))

(defspec several-criteria-stop-at-the-first-met-test
         1000
         (prop/for-all
          [model gen-model criteria (gen/vector gen-criterion 1 4)]
          (let [alone (mapv #(sim-engine/continue (add-criterion model %)) criteria)
                together (sim-engine/continue (reduce add-criterion model criteria))
                n-first (apply min (map n-executed alone))]
            (and (= n-first (n-executed together))
                 (= (if (nil? (sim-queue/next-event (::sim/future-events together)))
                      [::sim/no-future-events]
                      ;; Every criterion met there gives its cause, in the order of the definitions
                      (into [] (comp (filter #(= n-first (n-executed %))) (mapcat ids)) alone))
                    (ids together))))))

(defspec stopping-then-resuming-changes-nothing-test
         1000
         (prop/for-all [model gen-model criteria (gen/vector gen-criterion 1 4)]
                       (= (progress (sim-engine/continue model))
                          (-> (reduce add-criterion model criteria)
                              sim-engine/continue
                              sim-engine/clear-stopping-definition
                              sim-engine/continue
                              progress))))

(defspec intermediate-stops-change-nothing-test
         1000
         (prop/for-all [model
                        gen-model
                        buckets
                        (gen/fmap sort (gen/vector gen-bucket 1 4))
                        iterations
                        (gen/fmap sort (gen/vector gen-iteration 1 4))]
                       (and (= (progress (sim-engine/run-to model (last buckets)))
                               (progress (reduce sim-engine/run-to model buckets)))
                            (= (progress (sim-engine/run-iteration model (last iterations)))
                               (progress (reduce sim-engine/run-iteration model iterations))))))

(defspec temporary-stops-leave-the-definition-untouched-test
         500
         (prop/for-all [model
                        gen-model
                        criteria
                        (gen/vector gen-criterion 0 3)
                        bucket
                        gen-bucket
                        iteration
                        gen-iteration]
                       (let [model (reduce add-criterion model criteria)
                             definition #(find % ::sim/stopping-definition)]
                         (= (definition model)
                            (definition (sim-engine/run-to model bucket))
                            (definition (sim-engine/run-iteration model iteration))))))

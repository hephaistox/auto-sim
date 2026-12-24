(ns auto-sim.engine.pilot-prop-test
  "Property tests of the pilot (REQ-CTL-006): wherever the moves lead, the snapshot shown is the one of the simulation."
  (:require
   [auto-sim                         :as-alias sim]
   [auto-sim.engine.event-queue      :as sim-queue]
   [auto-sim.engine.model-generators :as sim-gen]
   [auto-sim.engine.pilot            :as sut]
   [auto-sim.engine.scheduler        :as sim-engine]
   [clojure.test.check.clojure-test  :refer [defspec]]
   [clojure.test.check.generators    :as gen]
   [clojure.test.check.properties    :as prop]))

(def ^:private gen-moves
  (gen/vector (gen/one-of [(gen/elements [[:step] [:back] [:rewind] [:fast-forward]])
                           (gen/tuple (gen/return :iteration) (gen/choose 1 30))
                           (gen/tuple (gen/return :bucket) (gen/choose 0 30))])
              0
              12))

(defn- move
  [pilot [kind arg]]
  (case kind
    :step (sut/step pilot)
    :back (sut/back pilot)
    :rewind (sut/rewind pilot)
    :fast-forward (sut/fast-forward pilot)
    :iteration (sut/advance-to-iteration pilot arg)
    :bucket (sut/advance-to-bucket pilot arg)))

(defn- shown
  [snapshot]
  (-> snapshot
      (select-keys [::sim/iteration ::sim/state ::sim/past-events ::sim/future-events])
      (update ::sim/future-events sim-queue/events)))

(defspec the-snapshot-shown-is-the-one-of-its-iteration-test
         100
         (prop/for-all [model-data (sim-gen/gen-model-data) moves gen-moves]
                       (let [model (sim-gen/->model model-data)
                             snapshot (sut/current (reduce move (sut/start model) moves))
                             iteration (::sim/iteration snapshot)]
                         (or (= iteration (::sim/iteration model))
                             (= (shown snapshot)
                                (shown (sim-engine/run-iteration model iteration)))))))

(defspec the-history-stays-ordered-and-bounded-test
         100
         (prop/for-all
          [model-data (sim-gen/gen-model-data) moves gen-moves max-history (gen/choose 1 6)]
          (let [pilots (reductions move (sut/start (sim-gen/->model model-data) max-history) moves)]
            (every? (fn [{::sim/keys [history position]}]
                      (and (<= 1 (count history) max-history)
                           (< -1 position (count history))
                           (apply < (map ::sim/iteration history))))
                    pilots))))

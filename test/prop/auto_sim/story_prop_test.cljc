(ns auto-sim.story-prop-test
  "Property tests of the stories (REQ-UI-016): any valid story has no anomaly, and is read from its first to its last scene."
  (:require
   [auto-sim.story                  :as sut]
   [clojure.string                  :as str]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(def ^:private gen-text
  (gen/fmap #(str "a" (str/join " " %)) (gen/vector gen/string-alphanumeric 0 6)))

(def ^:private gen-story
  "A valid story: each scene starts where the previous one ends."
  (gen/let [scenes (gen/vector (gen/hash-map :title (gen/hash-map :fr gen-text :en gen-text)
                                             :text (gen/hash-map :fr gen-text :en gen-text)
                                             :reveal (gen/vector (gen/elements [:a :b :c]) 0 2)
                                             :nb (gen/choose 0 50))
                               1
                               8)]
    (let [ends (reductions + 0 (map :nb scenes))]
      {:langs [:fr :en]
       :levels [:school :expert]
       :default-level :school
       :scenes (mapv (fn [i scene from to]
                       (-> scene
                           (dissoc :nb)
                           (assoc :id (keyword (str "scene-" i)) :draws [from to])))
                     (range)
                     scenes
                     ends
                     (rest ends))})))

(defspec a-valid-story-has-no-anomaly-test
         (prop/for-all [story gen-story] (= [] (sut/anomalies story))))

(defspec a-broken-link-is-told-test
         (prop/for-all [story gen-story]
                       (or (= 1 (sut/scene-count story))
                           (= [:draws-gap]
                              (map :anomaly
                                   (sut/anomalies (update-in story
                                                             [:scenes 0 :draws]
                                                             (fn [[from to]] [from (inc to)]))))))))

(defspec the-scene-of-a-draw-contains-it-test
         (prop/for-all [story gen-story]
                       (let [n-max (second (:draws (peek (:scenes story))))]
                         (every? (fn [n]
                                   (let [[from to] (:draws (sut/scene story
                                                                      (sut/scene-of story n)))]
                                     (<= from n to)))
                                 (range (inc n-max))))))

(defspec what-is-revealed-stays-test
         (prop/for-all
          [story gen-story]
          (every? (fn [[before after]] (every? after before))
                  (partition 2 1 (map #(sut/revealed story %) (range (sut/scene-count story)))))))

(defspec each-voice-file-reads-one-text-test
         (prop/for-all [story gen-story]
                       (= (* 2 2 (sut/scene-count story)) (count (sut/voice-texts story)))))

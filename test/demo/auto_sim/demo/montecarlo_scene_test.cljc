(ns auto-sim.demo.montecarlo-scene-test
  (:require
   [auto-sim.demo.montecarlo       :as mc]
   [auto-sim.demo.montecarlo-scene :as sut]
   [auto-sim.story                 :as sim-story]
   [clojure.string                 :as str]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def ^:private scenes (:scenes sut/story))

(deftest story-test
  (is (= [] (sim-story/anomalies sut/story)) "A story without anomaly")
  (is (= [0 mc/n-max] [(first (:draws (first scenes))) (second (:draws (peek scenes)))])
      "The scenes go from no draw to all of them")
  (is (= #{} (sim-story/revealed sut/story 0)) "At the start, the text alone")
  (is (= #{:square :circle :points :table :counter :chart :band}
         (sim-story/revealed sut/story (dec (count scenes)))))
  (is (= 0 (sim-story/scene-of sut/story 0)))
  (is (= 4 (sim-story/scene-of sut/story 1)))
  (is (= 6 (sim-story/scene-of sut/story 2)))
  (is (= 9 (sim-story/scene-of sut/story 11)))
  (is (= :decimals (:id (scenes (sim-story/scene-of sut/story mc/n-max))))))

(deftest voice-test
  (is (str/starts-with? (sim-story/spoken sut/story 0 :school :fr)
                        "Pi vaut trois virgule un, quatre"))
  (is (str/starts-with? (sim-story/spoken sut/story 3 :school :en)
                        "Let us throw points at random in the square")
      "A scene may say its text another way")
  (is (= "en/expert/square.mp3" (sim-story/voice-file sut/story :expert :en 1)))
  (is (= (* 3 3 (count scenes)) (count (sim-story/voice-texts sut/story)))
      "One file per scene, level and language")
  (is (not-any? #(str/includes? % "**") (vals (sim-story/voice-texts sut/story))))
  (is (not-any? #(str/includes? % "π") (vals (sim-story/voice-texts sut/story))) "π is read pi"))

(deftest levels-test
  (is (= (get-in scenes [0 :text :fr]) (sim-story/text sut/story 0 :school :fr))
      "The middle level reads the scene's own text")
  (is (every? (fn [i]
                (every? (fn [level]
                          (every? #(sim-story/text sut/story i level %) (:langs sut/story)))
                        (:levels sut/story)))
              (range (count scenes)))
      "Every scene has a text at each level, in every language")
  (is (str/starts-with? (sim-story/spoken sut/story 0 :discovery :fr) "Connais-tu pi ?"))
  (is (str/starts-with? (sim-story/spoken sut/story 0 :discovery :pl) "Czy znasz liczbę pi?")))

(deftest tutorial-test
  (is (not (:tutorial? (first scenes))) "The story does not start with a tutorial scene"))

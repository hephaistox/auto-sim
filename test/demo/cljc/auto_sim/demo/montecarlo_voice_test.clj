(ns auto-sim.demo.montecarlo-voice-test
  "The voice recorded by `bb voice` matches the story: a changed text must be recorded again. Reads files: JVM only."
  (:require
   [auto-sim.demo.montecarlo :as sut]
   [clojure.edn              :as edn]
   [clojure.java.io          :as io]
   [clojure.test             :refer [deftest is]]))

(def dir "env/montecarlo/resources/demos/montecarlo/voice")

(deftest voice-test
  (let [manifest (edn/read-string (slurp (str dir "/manifest.edn")))]
    (is (= (sut/voice-texts) manifest) "Run `bb voice` after changing the story")
    (is (every? #(.exists (io/file dir %)) (keys manifest)) "Every paragraph has its file")))

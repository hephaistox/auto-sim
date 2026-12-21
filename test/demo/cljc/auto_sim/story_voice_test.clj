(ns auto-sim.story-voice-test
  "The voice recorded by `bb voice` matches its story, for every demonstrator of `env/voice/stories.edn` (#76): a changed
  text must be recorded again. Reads files: JVM only."
  (:require
   [auto-sim.story  :as sut]
   [clojure.edn     :as edn]
   [clojure.java.io :as io]
   [clojure.test    :refer [deftest is testing]]))

(deftest voice-test
  (doseq [[demo {:keys [story dir]}] (edn/read-string (slurp "env/voice/stories.edn"))]
    (testing demo
      (let [manifest (edn/read-string (slurp (str dir "/manifest.edn")))]
        (is (= (sut/voice-texts @(requiring-resolve story)) manifest)
            "Run `bb voice` after changing the story")
        (is (every? #(.exists (io/file dir %)) (keys manifest)) "Every paragraph has its file")))))

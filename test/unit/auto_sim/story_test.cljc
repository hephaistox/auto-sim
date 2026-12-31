(ns auto-sim.story-test
  (:require
   [auto-sim.story :as sut]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

(def story
  "A small made-up story: no scene of a demonstrator."
  {:scenes [{:id :start
             :title {:en "Start"
                     :fr "Début"}
             :text {:en "A **box**."
                    :fr "Une **boîte**."}
             :reveal #{:box}
             :draws [0 0]}
            {:id :help
             :tutorial? true
             :title {:en "Help"
                     :fr "Aide"}
             :text {:en "Click."
                    :fr "Cliquez."}
             :draws [0 0]}
            {:id :fill
             :title {:en "Fill"
                     :fr "Remplir"}
             :text {:en "Fill it with α."
                    :fr "On la remplit d'α."}
             :say {:fr "On la remplit."}
             :levels {:expert {:text {:en "Fill it, fast."
                                      :fr "Vite."}}}
             :reveal #{:balls}
             :draws [0 10]}]
   :langs [:en :fr]
   :levels [:easy :expert]
   :default-level :easy
   :say-as {"α" "alpha"}})

(deftest read-test
  (is (= 3 (sut/scene-count story)))
  (is (= :fill (:id (sut/scene story 2))))
  (is (= #{:box} (sut/revealed story 1)) "The parts revealed so far")
  (is (= #{:box :balls} (sut/revealed story 2)))
  (is (= 0 (sut/scene-of story 0)) "The first scene ending at or after the draws")
  (is (= 2 (sut/scene-of story 5)))
  (is (= 2 (sut/scene-of story 99)) "Else the last one"))

(deftest text-test
  (is (= "Fill it with α." (sut/text story 2 :easy :en)) "The scene's own text")
  (is (= "Fill it, fast." (sut/text story 2 :expert :en)) "The text written for the level")
  (testing "Read aloud"
    (is (= "A box." (sut/spoken story 0 :easy :en)) "Without the marks of emphasis")
    (is (= "Fill it with alpha." (sut/spoken story 2 :easy :en)) "The words of :say-as replaced")
    (is (= "On la remplit." (sut/spoken story 2 :easy :fr)) "Its :say when it has one")
    (is (= "Vite." (sut/spoken story 2 :expert :fr))
        "A level written without :say is read from its own text, not the scene's :say")))

(deftest duration-test
  (let [seconds #(sut/duration % :easy :en)
        with-scene (fn [k v] (assoc-in story [:scenes 2 k] v))]
    ;; 7 words read in 0.35 s each, and 3 silences of 1.2 s
    (is (< 6.04 (seconds story) 6.06))
    (is (< 16.04 (seconds (with-scene :draws-after 10)) 16.06) "The draws after the reading count")
    (is (< 7.04 (seconds (with-scene :look 1)) 7.06) "So does the time to look at a scene")))

(deftest voice-test
  (is (= "fr/expert/fill.mp3" (sut/voice-file story :expert :fr 2)) "Named after the scene")
  (is (= 12 (count (sut/voice-texts story))) "One file per language, level and scene")
  (is (= "A box." (get (sut/voice-texts story) "en/easy/start.mp3"))))

(deftest anomalies-test
  (is (= [] (sut/anomalies story)))
  (is (= [{:anomaly :no-scene}] (sut/anomalies (assoc story :scenes []))))
  (is (= [{:anomaly :no-intro
           :missing :text
           :lang :fr}]
         (sut/anomalies (assoc story
                               :intro
                               {:title {:en "Boxes"
                                        :fr "Des boîtes"}
                                :text {:en "What is a box?"}}))))
  (is (= [{:anomaly :default-level-unknown
           :level :hard}]
         (sut/anomalies (assoc story :default-level :hard))))
  (is (= [{:anomaly :duplicate-id
           :scene :start}]
         (sut/anomalies (assoc-in story [:scenes 1 :id] :start))))
  (is (= [{:anomaly :no-text
           :lang :fr
           :scene :start}]
         (sut/anomalies (update-in story [:scenes 0 :text] dissoc :fr))))
  (is (= [{:anomaly :tutorial-draws
           :draws [0 3]
           :scene :help}
          {:anomaly :draws-gap
           :scene :fill
           :after :help}]
         (sut/anomalies (assoc-in story [:scenes 1 :draws] [0 3]))))
  (is (= [{:anomaly :bad-draws
           :draws [5 2]
           :scene :fill}
          {:anomaly :draws-gap
           :scene :fill
           :after :help}]
         (sut/anomalies (assoc-in story [:scenes 2 :draws] [5 2])))))

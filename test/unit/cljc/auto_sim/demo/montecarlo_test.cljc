(ns auto-sim.demo.montecarlo-test
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.demo.montecarlo       :as sut]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.pilot          :as sim-pilot]
   [clojure.string                 :as str]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(deftest draw-point-test
  (let [{::sut/keys [x y distance in?]} (sut/draw-point #uuid
                                                         "e85427c1-ed25-4ed4-9b11-52238d268265")]
    (is (and (<= -1 x 1) (<= -1 y 1)) "The point is in the square")
    (is (= in? (< distance 1)) "Green when in the circle"))
  (is (= (sut/draw-point #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")
         (sut/draw-point #uuid "e85427c1-ed25-4ed4-9b11-52238d268265"))
      "Same seed, same point"))

(deftest estimation-test
  (let [snapshot (sim-engine/continue (sut/model sut/master-seed 1000))
        {:keys [green red]} (sut/indicator snapshot)
        {:keys [mean ci]} (sut/estimate green (+ green red))]
    (is (= 1000 (count (sut/points snapshot))) "One dart per date")
    (is (= (* 4.0 (/ green 1000)) mean) "The estimation is 4 × green / darts")
    (is (< 2.9 mean 3.4) "The estimation is close to π")
    (is (<= (first ci) opt-maths/PI (second ci)) "π is in the confidence interval")))

(deftest pilot-test
  (let [p (-> (sim-pilot/start (sut/model sut/master-seed 20))
              (sim-pilot/advance-to-iteration 11))]
    (is (= 10 (count (sut/points (sim-pilot/current p))))
        "The iteration k+1 shows k replications")))

(deftest simulation-test
  (let [snapshot (sim-engine/continue (sut/model sut/master-seed 50))
        points (sut/points snapshot)]
    (is (= 49 (::sim/bucket snapshot)) "One dart per date, from 0")
    (is (= {:green (count (filter ::sut/in? points))
            :red (count (remove ::sut/in? points))}
           (sut/indicator snapshot))
        "The indicator counts the green and red darts")
    (is
     (= 8 (sut/green-at snapshot 9))
     "8 green darts out of the 10 first ones, as the story tells, read from the indicator at date 9")
    (is (= (map #(count (filter ::sut/in? (take (inc %) points))) (range 50))
           (map #(sut/green-at snapshot %) (range 50)))
        "The indicator gives the green darts up to each date")
    (is (= (sut/draw-point (sim-alea/child-seed sut/master-seed 7)) (points 7))
        "The dart of a date is drawn with the child of the master seed numbered by the date")))

(deftest scenes-test
  (is (every? (fn [{:keys [title text]}] (every? #(and (% title) (% text)) [:fr :en])) sut/scenes)
      "Every scene has its title and text in French and English")
  (is (= [0 sut/n-max] [(first (:draws (first sut/scenes))) (second (:draws (peek sut/scenes)))])
      "The scenes go from no draw to all of them")
  (is (every? (fn [[a b]] (= (second (:draws a)) (first (:draws b)))) (partition 2 1 sut/scenes))
      "Each scene starts where the previous one ends")
  (is (= #{} (sut/revealed 0)) "At the start, the text alone")
  (is (= #{:square :circle :points :table :counter :chart :band}
         (sut/revealed (dec (count sut/scenes)))))
  (is (= 0 (sut/scene-of 0)))
  (is (= 4 (sut/scene-of 1)))
  (is (= 6 (sut/scene-of 2)))
  (is (= 9 (sut/scene-of 11)))
  (is (= :decimals (:id (sut/scenes (sut/scene-of sut/n-max))))))

(deftest voice-test
  (is (str/starts-with? (sut/spoken 0 :school :fr) "Pi vaut trois virgule un, quatre"))
  (is (str/starts-with? (sut/spoken 3 :school :en) "Let us throw points at random in the square")
      "A scene may say its text another way")
  (is (= "en/expert/square.mp3" (sut/voice-file :expert :en 1)))
  (is (= (* 2 3 (count sut/scenes)) (count (sut/voice-texts)))
      "One file per scene, level and language")
  (is (not-any? #(str/includes? % "**") (vals (sut/voice-texts)))))

(deftest master-seed-test
  (let [[first-point second-point] (sut/points (sim-engine/continue (sut/model sut/master-seed 2)))]
    (is (::sut/in? first-point) "The story shows a green point first")
    (is (not (::sut/in? second-point)) "then a red one")))

(deftest levels-test
  (is (some #{sut/default-level} sut/levels))
  (is (= (get-in sut/scenes [0 :text :fr]) (sut/text 0 :school :fr))
      "The middle level reads the scene's own text")
  (is (every? (fn [i] (every? #(and (sut/text i % :fr) (sut/text i % :en)) sut/levels))
              (range (count sut/scenes)))
      "Every scene has a text at each level, in French and English")
  (is (str/starts-with? (sut/spoken 0 :discovery :fr) "Connais-tu pi ?")))

(deftest tutorial-test
  (is (every? (fn [{[from to] :draws}] (= from to)) (filter :tutorial? sut/scenes))
      "A tutorial scene draws nothing: leaving it out keeps the draws of the story")
  (is (not (:tutorial? (first sut/scenes)))))

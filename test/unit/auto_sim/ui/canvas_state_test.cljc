(ns auto-sim.ui.canvas-state-test
  (:require
   [auto-sim.ui.canvas-state :as sut]
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])))

(defn- item
  [x y width height]
  {:render-items-basis {:x x
                        :y y
                        :width width
                        :height height}})

(def ^:private render-items
  {:a (item 0 0 4 4)
   :b (item 6 8 4 2)})

(def ^:private canvas
  "Ten units each way, in 100 pixels across and 200 down."
  (-> (sut/canvas render-items)
      (sut/resize 100 200)))

(defn- xy [canvas id] ((juxt :x :y) (sut/place canvas id)))

(deftest bounds-test
  (is (nil? (sut/bounds {})))
  (is (= {:x 0
          :y 0
          :width 10
          :height 10}
         (sut/bounds render-items)))
  (is (= {:x -2
          :y 3
          :width 1
          :height 1}
         (sut/bounds {:a (item -2 3 1 1)}))))

(deftest place-test
  (is (= {:x 60
          :y 160
          :width 40
          :height 40}
         (sut/place canvas :b)))
  (is (nil? (sut/place (sut/canvas render-items) :b)) "The size of the canvas is not known yet")
  (is (nil? (sut/place (sut/resize (sut/canvas {}) 100 100) :b)) "Nothing to show")
  (is (nil? (sut/place (sut/resize canvas 0 200) :b)) "A canvas which is not displayed"))

(deftest resize-test
  (is (= [120 80] (xy (sut/resize canvas 200 100) :b)) "The elements follow the frame"))

(deftest move-test
  (let [moved (sut/move canvas [:a] 15 -20)]
    (is (= [[15 -20] [60 160]] (map #(xy moved %) [:a :b]))
        "By the pixels asked, the other one stays")
    (is (= [0 0] (xy (sut/auto-fit moved) :a)) "Fitted again, it is in the canvas"))
  (is (= [[5 5] [65 165]] (map #(xy (sut/move-all canvas 5 5) %) [:a :b])))
  (is (= (sut/canvas render-items) (sut/move (sut/canvas render-items) [:a] 5 5))
      "Nothing moves in a canvas of unknown size"))

(deftest step-test
  (testing "Every element when none is selected"
    (is (= [[10 0] [70 160]] (map #(xy (sut/step canvas :right) %) [:a :b]))))
  (testing "Else the ones selected"
    (let [canvas (sut/select canvas :b false)]
      (is (= [[0 0] [60 150]] (map #(xy (sut/step canvas :up) %) [:a :b])))
      (is (= [60 160]
             (xy (-> canvas
                     (sut/step :left)
                     (sut/step :down)
                     (sut/step :right)
                     (sut/step :up))
                 :b))))))

(deftest select-test
  (let [selected (fn [multi-select? & ids]
                   (set (sut/selected (reduce #(sut/select %1 %2 multi-select?) canvas ids))))]
    (is (= #{:b} (selected false :a :b)) "One at a time")
    (is (= #{} (selected false :a :a)) "Clicked again, no more")
    (is (= #{:a :b} (selected true :a :b)))
    (is (= #{:b} (selected true :a :b :a)))
    (is (= []
           (-> canvas
               (sut/select :a true)
               sut/clear-selection
               sut/selected)))))

(deftest toggle-moving-test
  (is (= [true false]
         (->> canvas
              (iterate sut/toggle-moving)
              rest
              (take 2)
              (map :moving?)))))

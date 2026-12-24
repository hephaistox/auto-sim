(ns auto-sim.ui.canvas-state-prop-test
  "Property tests of the canvas (REQ-UI-007)."
  (:require
   [auto-sim.ui.canvas-state        :as sut]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(def ^:private gen-items
  (gen/map gen/keyword
           (gen/fmap (fn [box] {:render-items-basis box})
                     (gen/hash-map :x (gen/choose -100 100)
                                   :y (gen/choose -100 100)
                                   :width (gen/choose 1 50)
                                   :height (gen/choose 1 50)))
           {:min-elements 1
            :max-elements 8}))

(def ^:private gen-size (gen/tuple (gen/choose 10 2000) (gen/choose 10 2000)))

(defspec every-element-is-in-the-canvas-it-fills-test
         (prop/for-all
          [items gen-items [width height] gen-size]
          (let [canvas (sut/resize (sut/canvas items) width height)]
            (every? (fn [id]
                      (let [{:keys [x y]
                             w :width
                             h :height}
                            (sut/place canvas id)]
                        ;; Each one is rounded to the pixel
                        (and (<= 0 x) (<= 0 y) (<= (+ x w) (inc width)) (<= (+ y h) (inc height)))))
                    (keys items)))))

(defspec
 a-move-and-its-opposite-change-nothing-test
 (prop/for-all
  [items gen-items [width height] gen-size dx (gen/choose -300 300) dy (gen/choose -300 300)]
  (let [canvas (sut/resize (sut/canvas items) width height)
        moved (-> canvas
                  (sut/move-all dx dy)
                  (sut/move-all (- dx) (- dy)))]
    (every? (fn [id]
              (let [a (sut/place canvas id)
                    b (sut/place moved id)]
                (every? #(<= -1 (- (a %) (b %)) 1) [:x :y :width :height])))
            (keys items)))))

(defspec selecting-twice-selects-no-more-test
         (prop/for-all [items gen-items multi? gen/boolean]
                       (let [id (first (keys items))
                             once (sut/select (sut/canvas items) id multi?)]
                         (and (= [id] (sut/selected once))
                              (empty? (sut/selected (sut/select once id multi?)))))))

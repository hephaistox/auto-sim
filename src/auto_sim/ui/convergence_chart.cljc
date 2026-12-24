(ns auto-sim.ui.convergence-chart
  "The convergence of an estimator (#77): its mean after each value, its confidence interval and, when it is known, the
  value it looks for. Hiccup of SVG, styles inline (CSP compatible), nothing of the browser.

  The estimator is a function from the index `i` to the estimation after the `i`+1 first values, a map of its `:mean`
  and its confidence interval `:ci`, `nil` when there is none yet: a vector of them is one, so is a function computing
  each one on demand, as only some of them are drawn."
  (:require
   [auto-sim.ui.palette :refer [color]]
   [clojure.string      :as str]))

(def max-sampled "The estimations drawn at most, whatever their number." 600)

(defn sampled
  "The indexes drawn among `n` estimations, evenly spread, the first and the last ones included."
  [n]
  (if (<= n max-sampled)
    (range n)
    (map #(quot (* % (dec n)) (dec max-sampled)) (range max-sampled))))

(defn- round-steps
  "The round numbers: 1, 2, 5, 10, 20, 50…"
  []
  (mapcat #(vector % (* 2 %) (* 5 %)) (iterate #(* 10 %) 1)))

(defn ticks
  "Round numbers from 0 to `n`, `nb` intervals at most."
  [n nb]
  (let [step (first (drop-while #(< (* nb %) n) (round-steps)))] (range 0 (inc n) step)))

(defn- bounds
  "The lowest and highest values of the `estimations` and of the `target`, with a margin."
  [estimations target]
  (let [values (cond-> (mapcat (fn [{:keys [mean ci]}] (or ci [mean])) estimations)
                 target (conj target))
        low (if (seq values) (reduce min values) 0)
        high (if (seq values) (reduce max values) 1)
        margin (if (= low high) 1 (* 0.05 (- high low)))]
    [(- low margin) (+ high margin)]))

(def ^:private width 520)
(def ^:private height 300)
(def ^:private left 60)
(def ^:private bottom 36)
(def ^:private top 10)
(def ^:private right 12)

(defn- points [coords] (str/join " " (map (fn [[x y]] (str (double x) "," (double y))) coords)))

(defn- note
  [{:keys [x y anchor]} text]
  [:text {:x x
          :y y
          :text-anchor anchor
          :font-size 16
          :fill (color :muted)}
   text])

(defn- line
  [x1 y1 x2 y2 attrs]
  [:line
   (merge {:x1 x1
           :y1 y1
           :x2 x2
           :y2 y2}
          attrs)])

(defn convergence-chart
  "The chart of the `n` first estimations of the `estimator`:

  * `:target`, optional, the value looked for, in dashes;
  * `:band?`, whether the confidence interval is drawn;
  * `:y-range` and `:y-ticks`, optional, the values shown; by default, all of the ones drawn;
  * `:fmt`, `(fmt x digits)`, writes a number, `:digits` after the decimal point for the estimations, 1 by default;
  * `:labels`, the texts: `:chart`, told by a screen reader, `:n`, `:estimate`, `:target` and `:ci`."
  [{:keys [n estimator target band? y-range y-ticks fmt digits labels]
    :or {fmt (fn [x _] (str x))
         digits 1}}]
  (let [x-max (max 10 n)
        drawn (map (fn [i] [(inc i) (estimator i)]) (sampled n))
        [y-min y-max] (or y-range (bounds (map second drawn) target))
        y-ticks (or y-ticks (map #(+ y-min (* (- y-max y-min) (/ % 4))) (range 5)))
        x-end (- width right)
        y-end (- height bottom)
        sx #(double (+ left (* (- x-end left) (/ % x-max))))
        sy #(let [v (max y-min (min y-max %))]
              (double (- y-end (* (- y-end top) (/ (- v y-min) (- y-max y-min))))))
        band (filter (comp :ci second) drawn)]
    [:div
     [:svg {:view-box (str "0 0 " width " " height)
            :role "img"
            :aria-label (:chart labels)
            :style {:width "100%"
                    :display "block"}}
      (when (and band? (seq band))
        [:polygon {:points (points (concat (map (fn [[i {[_ high] :ci}]] [(sx i) (sy high)])
                                                band)
                                           (reverse (map (fn [[i {[low _] :ci}]] [(sx i) (sy low)])
                                                         band))))
                   :fill (color :band)
                   :stroke (color :band-line)
                   :stroke-width 1}])
      (into [:g]
            (mapcat (fn [v] [(line left (sy v) x-end (sy v) {:stroke (color :line)})
                             (note {:x (- left 6)
                                    :y (+ 4 (sy v))
                                    :anchor "end"}
                                   (fmt v digits))])
             y-ticks))
      (into [:g]
            (map (fn [t]
                   (note {:x (sx t)
                          :y (+ y-end 16)
                          :anchor (if (> (sx t) (- x-end 40)) "end" "middle")}
                         (fmt t 0)))
                 (ticks x-max (if (>= x-max 100000) 3 5))))
      (when target
        (line left
              (sy target)
              x-end
              (sy target)
              {:stroke (color :accent)
               :stroke-width 1.5
               :stroke-dasharray "6 4"}))
      [:polyline {:points (points (map (fn [[i {:keys [mean]}]] [(sx i) (sy mean)]) drawn))
                  :fill "none"
                  :stroke (color :curve)
                  :stroke-width 2}]
      (line left top left y-end {:stroke (color :text)})
      (line left y-end x-end y-end {:stroke (color :text)})
      (note {:x x-end
             :y (- height 2)
             :anchor "end"}
            (:n labels))
      [:text {:x 14
              :y (/ y-end 2)
              :text-anchor "middle"
              :font-size 16
              :fill (color :muted)
              :transform (str "rotate(-90 14 " (quot y-end 2) ")")}
       (:estimate labels)]]
     (let [legend (fn [mark text] [:span {:style {:display "inline-flex"
                                                  :align-items "center"
                                                  :gap "0.35rem"}}
                                   (into [:svg {:view-box "0 0 32 12"
                                                :width 32
                                                :height 12
                                                :aria-hidden true
                                                :style {:flex "0 0 auto"}}]
                                         [mark])
                                   text])]
       [:div {:style {:display "flex"
                      :gap "1.2rem"
                      :flex-wrap "wrap"
                      :font-size "0.9rem"
                      :color (color :muted)
                      :margin-top "0.3rem"}}
        (legend (line 0
                      6 32
                      6 {:stroke (color :curve)
                         :stroke-width 2})
                (:estimate labels))
        (when target
          (legend (line 0
                        6 32
                        6 {:stroke (color :accent)
                           :stroke-width 1.5
                           :stroke-dasharray "6 4"})
                  (:target labels)))
        (when band?
          (legend [:rect {:x 1
                          :y 1
                          :width 30
                          :height 10
                          :fill (color :band)
                          :stroke (color :band-line)}]
                  (:ci labels)))])]))

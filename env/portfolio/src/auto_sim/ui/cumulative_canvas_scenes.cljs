(ns auto-sim.ui.cumulative-canvas-scenes
  (:require
   [auto-sim.ui.cumulative-canvas :refer [cumulative-canvas]]
   [auto-sim.ui.palette           :refer [color]]
   [portfolio.reagent-18          :refer-macros [configure-scenes defscene]]
   [reagent.core                  :as r]))

(configure-scenes {:title "Cumulative canvas"
                   :collection :drawing})

(def ^:private points
  "5 000 points of a spiral, the same each time: the iteration `i` is at `(points i)`, in `[-1;1]²`."
  (mapv (fn [i]
          (let [a (* i 0.0137)
                d (/ (mod (* i 7919) 1000) 1000)]
            [(* d (js/Math.cos a)) (* d (js/Math.sin a))]))
        (range 5000)))

(def ^:private view-box [-1.1 -1.1 2.2 2.2])

(defn- draw-old
  [ctx px py i _colors]
  (let [[x y] (points i)]
    (set! (.-fillStyle ctx) "#90caf9")
    (.fillRect ctx (- (px x) 2) (- (py y) 2) 4 4)))

(defn- growing
  "The recent points bigger as they are recent, the hovered one ringed."
  [{:keys [i age hovered?]}]
  (let [[x y] (points i)]
    [:circle {:cx x
              :cy y
              :r (- 0.07 (* 0.005 age))
              :fill (color :accent)
              :fill-opacity (- 1 (* 0.07 age))
              :stroke (when hovered? (color :text))
              :stroke-width 0.02}]))

(defn- background
  [ctx px py _colors]
  (set! (.-fillStyle ctx) "#f7f8fa")
  (.fillRect ctx (px -1) (py -1) (- (px 1) (px -1)) (- (py 1) (py -1))))

(defn- canvas
  [n & {:as more}]
  [cumulative-canvas
   (merge {:n n
           :view-box view-box
           :draw-old draw-old
           :draw-background background
           :draw-recent growing
           :svg-attrs {:aria-label "Points of a spiral"}}
          more)])

(defscene
 old-and-recent
 "### Old and recent elements
4 000 iterations: the old ones painted once in the canvas, the 10 last ones in SVG, bigger and more vivid as they are
recent."
 [:div {:style {:max-width "400px"}}
  (canvas 4000)])

(defscene few
          "### Fewer iterations than recent ones
All are recent, none is painted in the canvas."
          [:div {:style {:max-width "400px"}}
           (canvas 4)])

(defscene
 playing-hover-and-back
 "### Playing, hovering, going back
Each new iteration only adds itself to the canvas; going back paints everything again. Hover a recent point, or any
point while there are few: the caller keeps the iteration hovered."
 [(fn []
    (let [state (r/atom {:n 0
                         :hovered nil})
          timer (atom nil)]
      (fn []
        (let [{:keys [n hovered]} @state]
          [:div {:style {:max-width "400px"}}
           [:div {:style {:display "flex"
                          :gap "0.5rem"
                          :margin-bottom "0.5rem"}}
            [:button {:on-click
                      #(if @timer
                         (do (js/clearInterval @timer) (reset! timer nil))
                         (reset! timer (js/setInterval
                                        (fn [] (swap! state update :n (fn [k] (min 5000 (+ k 25)))))
                                        50)))}
             "play / pause"]
            [:button {:on-click #(swap! state update :n (fn [k] (max 0 (- k 500))))}
             "back 500"]
            [:span (str n " iterations, hovered: " hovered)]]
           (canvas n
                   :locate points
                   :hovered hovered
                   :on-hover #(swap! state assoc :hovered %))]))))])

(defscene
 background-changing
 "### A background changing
Changing `:background-key` paints the background and all the old elements again."
 [(fn []
    (let [dark? (r/atom false)]
      (fn [] [:div {:style {:max-width "400px"}}
              [:button {:on-click #(swap! dark? not)}
               "background"]
              (canvas
               3000
               :background-key @dark?
               :draw-background
               (fn [ctx px py _colors]
                 (set! (.-fillStyle ctx) (if @dark? "#263238" "#f7f8fa"))
                 (.fillRect ctx (px -1) (py -1) (- (px 1) (px -1)) (- (py 1) (py -1)))))])))])

(defscene under-and-over
          "### SVG under and above the elements
A circle under them, a label above."
          [:div {:style {:max-width "400px"}}
           (canvas 2000
                   :under [:circle {:cx 0
                                    :cy 0
                                    :r 1
                                    :fill "none"
                                    :stroke (color :text)
                                    :stroke-width 0.01}]
                   :over [:text {:x 0
                                 :y 0
                                 :text-anchor "middle"
                                 :font-size 0.2
                                 :font-weight 700
                                 :fill (color :accent)}
                          "label"])])

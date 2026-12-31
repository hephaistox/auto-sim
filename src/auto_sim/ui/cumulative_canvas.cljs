(ns auto-sim.ui.cumulative-canvas
  "A drawing that accumulates elements, one per iteration, e.g. the points drawn by a simulation, smooth up to half a
  million of them: the old elements are painted once in a canvas, only the new ones at each rendering; the recent ones
  are drawn in SVG above it, at each rendering, so that they can change with their age or when hovered.

  It knows nothing of what it draws: the caller tells how to paint an old element, how to draw a recent one, with all it
  needs (its age, whether it is hovered), what is under them and where an element is, to find the nearest one to the
  pointer. Everything is in the coordinates of the `:view-box` of the SVG; the canvas, under it, covers the same box.

  Styles are inline (CSP compatible)."
  (:require
   [reagent.core :as r]))

(defn- to-px
  "The function turning an abscissa, or an ordinate, of a view box from `start` over `length`, into the pixels of a canvas
  of `resolution` pixels a side. One number at a time: it is called for each element, and builds nothing."
  [start length resolution]
  (let [scale (/ resolution length)] (fn [v] (* scale (- v start)))))

(defn- nearest
  "The iteration nearest to `[px py]` within `radius`, among the `n` first ones, all of them up to `max-searched`, the
  `recent` last ones beyond; `nil` when none."
  [locate n recent max-searched [px py] radius]
  (loop [i (if (<= n max-searched) 0 (max 0 (- n recent)))
         best nil
         best-d (* radius radius)]
    (if (< i n)
      (let [[x y] (locate i)
            d (+ (* (- x px) (- x px)) (* (- y py) (- y py)))]
        (if (<= d best-d) (recur (inc i) i d) (recur (inc i) best best-d)))
      best)))

(defn- old-layer
  "The canvas of the elements older than the `recent` last ones, painted incrementally: only the elements new since the
  last painting, everything again when the iteration goes back, `background-key` or the colors change."
  [_options]
  (let [canvas (atom nil)
        painted (atom nil)
        paint!
        (fn [{:keys [n recent view-box resolution background-key colors-of draw-background draw-old]
              :or {resolution 1000}}]
          (when-let [c @canvas]
            (let [ctx (.getContext c "2d")
                  n-old (max 0 (- n recent))
                  {:keys [k bg]} @painted
                  ;; Read once per painting: reading a color of the page is slow
                  colors (when colors-of (colors-of c))
                  bg-now [background-key colors]
                  from (if (and (= bg bg-now) k (<= k n-old)) k 0)
                  [x0 y0 w h] view-box
                  px (to-px x0 w resolution)
                  py (to-px y0 h resolution)]
              (when (zero? from)
                (.clearRect ctx 0 0 resolution resolution)
                (when draw-background (draw-background ctx px py colors)))
              (loop [i from] (when (< i n-old) (draw-old ctx px py i colors) (recur (inc i))))
              (reset! painted {:k n-old
                               :bg bg-now}))))
        paint-args! (fn [this] (paint! (second (r/argv this))))]
    (r/create-class {:display-name "cumulative-canvas-old-layer"
                     :component-did-mount paint-args!
                     :component-did-update paint-args!
                     :reagent-render (fn [{:keys [resolution]
                                           :or {resolution 1000}}]
                                       [:canvas {:ref #(reset! canvas %)
                                                 :width resolution
                                                 :height resolution
                                                 :style {:position "absolute"
                                                         :inset 0
                                                         :width "100%"
                                                         :height "100%"
                                                         :pointer-events "none"}}])})))

(defn cumulative-canvas
  "The drawing of the `n` first iterations, from the map `options`:

  * `:n`, the number of iterations drawn; `:recent`, the number of the last ones drawn in SVG, 10 by default;
  * `:view-box`, `[x0 y0 width height]`, the coordinates of everything, a square; `:resolution`, the pixels of a side
    of the canvas, 1000 by default;
  * `:colors-of`, `(colors-of canvas)`, optional: the colors of the page to paint with, read from the element `canvas`
    once per painting; everything is painted again when they change, e.g. from light to dark;
  * `:draw-old`, `(draw-old ctx px py i colors)`, paints the old iteration `i` in the 2D context `ctx` of the canvas, `px`
    and `py` turning an abscissa and an ordinate of the view box into pixels; called once per iteration, for the new
    ones only;
  * `:draw-background`, `(draw-background ctx px py colors)`, paints what is under the old elements, painted again with all of
    them when `:background-key` changes, or when `n` goes back;
  * `:draw-recent`, `(draw-recent {:i :age :hovered? :n})`, the SVG of the iteration `i`, `age` iterations ago (`0` for
    the last one), hovered or not: one of the `recent` last ones, or the hovered one, however old;
  * `:under` and `:over`, SVG under and above the recent elements, e.g. shapes and labels;
  * `:locate`, `(locate i)`, the point `[x y]` of the iteration `i`, to find the one nearest to the pointer, within
    `:hover-radius`, among all of them up to `:max-searched` iterations (20 000 by default), among the recent ones
    beyond;
  * `:hovered`, the iteration hovered, `nil` for none, kept by the caller; `:on-hover`, called with the iteration
    nearest to the pointer, `nil` when there is none or the pointer leaves;
  * `:svg-attrs`, attributes of the SVG, its `:aria-label` at least, what a screen reader tells of the drawing."
  [{:keys [n
           recent
           view-box
           draw-recent
           under
           over
           locate
           hover-radius
           max-searched
           hovered
           on-hover
           svg-attrs]
    :or {recent 10
         max-searched 20000}
    :as options}]
  (let [recent (min recent n)
        [x0 y0 w h] view-box
        drawn (fn [i]
                (draw-recent {:i i
                              :age (- n 1 i)
                              :hovered? (= i hovered)
                              :n n}))]
    [:div {:style {:position "relative"}}
     [old-layer (assoc options :recent recent)]
     [:svg
      (merge {:view-box (str x0 " " y0 " " w " " h)
              :role "img"
              :style {:width "100%"
                      :display "block"
                      :position "relative"}
              :on-mouse-move
              (fn [e]
                (when (and locate on-hover)
                  (let [box (.getBoundingClientRect (.-currentTarget e))
                        x (+ x0 (* w (/ (- (.-clientX e) (.-left box)) (.-width box))))
                        y (+ y0 (* h (/ (- (.-clientY e) (.-top box)) (.-height box))))
                        i (nearest locate n recent max-searched [x y] (or hover-radius (* 0.02 w)))]
                    (when (not= i hovered) (on-hover i)))))
              :on-mouse-leave #(when (and on-hover hovered) (on-hover nil))}
             svg-attrs)
      under
      (for [i (range (- n recent) n)] (with-meta (drawn i) {:key i}))
      (when (and hovered (< hovered (- n recent))) (drawn hovered))
      over]]))

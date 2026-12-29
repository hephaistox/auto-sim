(ns auto-sim.ui.canvas-state
  "What a canvas shows, and what the user does of it: pure functions on a map, no atom, nothing of the browser. The
  component drawing it is `auto-sim.ui.canvas`.

  A canvas is a map of:

  * `:render-items`, the elements by id, each one a map of its `:img`, the address of its image, its `:label`, how a
    screen reader names it (its id by default), its `:item-selected?`, and its `:render-items-basis`: its `:x`, `:y`,
    `:width` and `:height`, in the unit of the client;
  * `:render-items-basis`, the box of the elements when they were given or fitted: it fills the canvas;
  * `:size`, the `:width` and `:height` of the canvas on the screen, in pixels, once it is known;
  * `:moving?`, whether the elements may be moved."
  (:require
   [auto-opti.maths :as opt-maths]))

(def step-px "How far a key or a button moves an element, in pixels." 10)

(def directions
  "The moves by a key or a button, in steps."
  {:left [-1 0]
   :right [1 0]
   :up [0 -1]
   :down [0 1]})

(defn bounds
  "The box around `render-items`, `nil` when there is none."
  [render-items]
  (when (seq render-items)
    (let [boxes (map :render-items-basis (vals render-items))
          low (fn [k] (reduce min (map #(get % k 0) boxes)))
          high (fn [k size] (reduce max (map #(+ (get % k 0) (get % size)) boxes)))
          x (low :x)
          y (low :y)]
      {:x x
       :y y
       :width (- (high :x :width) x)
       :height (- (high :y :height) y)})))

(defn set-render-items
  "The canvas showing `render-items`, which fill it."
  [canvas render-items]
  (assoc canvas :render-items render-items :render-items-basis (bounds render-items)))

(defn canvas "A canvas showing `render-items`." [render-items] (set-render-items {} render-items))

(defn resize
  "The canvas is now `width` pixels wide and `height` high."
  [canvas width height]
  (assoc canvas
         :size
         {:width width
          :height height}))

(defn auto-fit
  "The elements fill the canvas again, wherever they were moved."
  [canvas]
  (set-render-items canvas (:render-items canvas)))

(defn scale
  "The pixels of a unit of the client, across and down; `nil` while the size of the canvas or its elements are not known."
  [{:keys [size render-items-basis]}]
  (let [ratio #(let [pixels (get size %)
                     units (get render-items-basis %)]
                 (when (and pixels units (pos? pixels) (pos? units)) (/ pixels units)))
        across (ratio :width)
        down (ratio :height)]
    (when (and across down) [across down])))

(defn place
  "Where the element `id` is in the canvas, in pixels: its `:x`, `:y`, `:width` and `:height`; `nil` while it is not
  known."
  [{:keys [render-items render-items-basis]
    :as canvas}
   id]
  (when-let [[across down] (scale canvas)]
    (let [{:keys [x y width height]
           :or {x 0
                y 0}}
          (get-in render-items [id :render-items-basis])
          px #(int (opt-maths/floor (+ 0.5 %)))]
      {:x (px (* across (- x (:x render-items-basis))))
       :y (px (* down (- y (:y render-items-basis))))
       :width (px (* across width))
       :height (px (* down height))})))

(defn move
  "The elements `ids` moved by `dx` and `dy` pixels."
  [canvas ids dx dy]
  (if-let [[across down] (scale canvas)]
    (reduce (fn [canvas id]
              (update-in canvas
                         [:render-items id :render-items-basis]
                         (fn [box]
                           (-> box
                               (update :x (fnil + 0) (/ dx across))
                               (update :y (fnil + 0) (/ dy down))))))
            canvas
            ids)
    canvas))

(defn move-all
  "Every element moved by `dx` and `dy` pixels."
  [canvas dx dy]
  (move canvas (keys (:render-items canvas)) dx dy))

(defn selected
  "The ids of the elements selected."
  [canvas]
  (keep (fn [[id {:keys [item-selected?]}]] (when item-selected? id)) (:render-items canvas)))

(defn step
  "One step in the `direction`, a key of [[directions]], of the elements selected, of all of them when none is."
  [canvas direction]
  (let [[dx dy] (get directions direction)]
    (move canvas
          (or (seq (selected canvas)) (keys (:render-items canvas)))
          (* step-px dx)
          (* step-px dy))))

(defn clear-selection
  "No element selected."
  [canvas]
  (update canvas :render-items update-vals #(dissoc % :item-selected?)))

(defn select
  "The element `id` selected, or no more if it was; the other ones are no more selected, unless `multi-select?`."
  [canvas id multi-select?]
  (let [selected? (get-in canvas [:render-items id :item-selected?])]
    (cond-> (if multi-select? canvas (clear-selection canvas))
      (not selected?) (assoc-in [:render-items id :item-selected?] true)
      (and selected? multi-select?) (update-in [:render-items id] dissoc :item-selected?))))

(defn toggle-moving "The elements may be moved, or no more." [canvas] (update canvas :moving? not))

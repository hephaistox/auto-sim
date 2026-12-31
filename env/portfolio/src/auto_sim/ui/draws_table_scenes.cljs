(ns auto-sim.ui.draws-table-scenes
  (:require
   [auto-sim.ui.cumulative-canvas :refer [cumulative-canvas]]
   [auto-sim.ui.draws-table       :refer [draws-table]]
   [auto-sim.ui.palette           :refer [color]]
   [portfolio.reagent-18          :refer-macros [configure-scenes defscene]]
   [reagent.core                  :as r]))

(configure-scenes {:title "Draws table"
                   :collection :drawing})

(def ^:private waits
  "Waits of customers, the same each time: the iteration `i` waited `(waits i)` minutes."
  (mapv #(mod (* % 37) 23) (range 1000)))

(defn- long? [i] (> (waits i) 15))

(defn- columns
  [n]
  [{:title "#"
    :value inc
    :total n}
   {:title "wait"
    :value #(str (waits %) " min")
    :color #(color (if (long? %) :red :green))
    :total "total"
    :label? true}
   {:title "long"
    :title-color (color :red)
    :value #(count (filter long? (range (inc %))))
    :color (constantly (color :red))
    :total (count (filter long? (range n)))
    :total-color (color :red)}])

(defscene many
          "### Many iterations
The 10 last ones, the newest first and highlighted, with the totals."
          [:div {:style {:max-width "420px"}}
           [draws-table {:n 1000
                         :rows 10
                         :columns (columns 1000)}]])

(defscene few
          "### Fewer iterations than rows
Empty rows keep the height of the table."
          [:div {:style {:max-width "420px"}}
           [draws-table {:n 3
                         :rows 10
                         :columns (columns 3)}]])

(defscene without-totals
          "### Without totals
No column has a `:total`."
          [:div {:style {:max-width "420px"}}
           [draws-table {:n 1000
                         :rows 5
                         :columns (mapv #(dissoc % :total) (columns 1000))}]])

(defscene
 hover-tells
 "### A row hovered tells its iteration
The caller keeps the iteration hovered and gives what is told under its row."
 [(fn []
    (let [state (r/atom {})]
      (fn []
        (let [{:keys [hovered top]} @state]
          [:div {:style {:max-width "420px"}}
           [draws-table
            {:n 1000
             :rows 10
             :columns (columns 1000)
             :hovered hovered
             :hovered-top top
             :on-hover #(reset! state {:hovered %1
                                       :top %2})
             :detail (fn [i] [:div {:style {:background (color :card)
                                            :border (str "1px solid " (color :line))
                                            :border-radius "8px"
                                            :padding "0.5rem 0.75rem"}}
                              (str "Customer " (inc i) " waited " (waits i) " minutes.")])}]]))))])

(defscene narrow
          "### On a 320 px phone
The gaps and the totals shrink."
          [:div {:style {:width "290px"}}
           [draws-table {:n 123456
                         :rows 5
                         :columns [{:title "#"
                                    :value inc
                                    :total 123456}
                                   {:title "value"
                                    :value #(str (* 0.001 (mod (* % 7919) 1000)))
                                    :total "total"
                                    :label? true}
                                   {:title "sum"
                                    :value #(* 3 %)
                                    :total 370368}]}]])

(def ^:private points
  "2 000 points of the square `[-1;1]²`, the same each time."
  (mapv (fn [i] [(dec (* 2 (/ (mod (* i 7919) 1000) 1000)))
                 (dec (* 2 (/ (mod (* i 104729) 997) 997)))])
        (range 2000)))

(defn- inside? [i] (let [[x y] (points i)] (< (+ (* x x) (* y y)) 1)))

(defscene
 linked-with-drawing
 "### Linked with a cumulative canvas
The caller keeps one iteration hovered for both: hovering a row rings its point, hovering a recent point highlights
its row. Play to add points: the widths of the columns and of the views are given, so nothing moves."
 [(fn []
    (let [state (r/atom {:n 40})
          timer (atom nil)]
      (fn []
        (let [{:keys [n hovered top]} @state
              hover! #(swap! state assoc :hovered %1 :top %2)]
          [:div {:style {:display "flex"
                         :gap "1rem"
                         :flex-wrap "wrap"
                         :align-items "flex-start"}}
           [:div {:style {:width "100%"}}
            [:button {:on-click
                      #(if @timer
                         (do (js/clearInterval @timer) (reset! timer nil))
                         (reset! timer (js/setInterval
                                        (fn [] (swap! state update :n (fn [k] (min 2000 (inc k)))))
                                        300)))}
             "play / pause"]]
           [:div {:style {:flex "0 0 320px"}}
            [cumulative-canvas
             {:n n
              :view-box [-1.1 -1.1 2.2 2.2]
              :draw-old (fn [ctx px py i _colors]
                          (let [[x y] (points i)]
                            (set! (.-fillStyle ctx) (if (inside? i) "#a5d6a7" "#ef9a9a"))
                            (.fillRect ctx (- (px x) 3) (- (py y) 3) 6 6)))
              :draw-recent (fn [{:keys [i age hovered?]}]
                             (let [[x y] (points i)]
                               [:circle {:cx x
                                         :cy y
                                         :r (if hovered? 0.07 (- 0.05 (* 0.002 age)))
                                         :fill (color (if (inside? i) :green :red))
                                         :stroke (when hovered? (color :accent))
                                         :stroke-width 0.02}]))
              :under [:circle {:cx 0
                               :cy 0
                               :r 1
                               :fill "none"
                               :stroke (color :text)
                               :stroke-width 0.01}]
              :locate points
              :svg-attrs {:aria-label "Points in the circle, green, and out of it, red"}
              :hovered hovered
              :on-hover #(hover! % nil)}]]
           [:div {:style {:flex "0 0 380px"}}
            [draws-table
             {:n n
              :rows 10
              :columns [{:title "#"
                         :value inc
                         :width "20%"}
                        {:title "x"
                         :value #(.toFixed (first (points %)) 3)
                         :width "28%"}
                        {:title "y"
                         :value #(.toFixed (second (points %)) 3)
                         :width "28%"}
                        {:title "in"
                         :value #(if (inside? %) "yes" "no")
                         :color #(color (if (inside? %) :green :red))
                         :width "24%"}]
              :hovered hovered
              :hovered-top top
              :on-hover hover!
              :detail (fn [i] [:div {:style {:background (color :card)
                                             :border (str "1px solid " (color :line))
                                             :border-radius "8px"
                                             :padding "0.5rem 0.75rem"}}
                               (str "Point "
                                    (inc i)
                                    (if (inside? i)
                                      " is in the circle."
                                      " is out of the circle."))])}]]]))))])

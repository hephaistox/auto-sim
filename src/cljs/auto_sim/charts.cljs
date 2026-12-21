(ns auto-sim.charts
  "Chart.js charts (the global `js/Chart`), each drawn in its own `canvas` element.

  The element is reached by a React ref, not by its id in `js/document`: the chart is drawn wherever its component is
  mounted, a page of the application or the frame of a portfolio scene (#18).")

(defn- chart
  [label data]
  (let [drawn (atom nil)]
    (fn [_] [:canvas {:class "w3-border w3-row"
                      :role "img"
                      :aria-label label
                      :ref (fn [el]
                             (if el
                               (when-not @drawn (reset! drawn (js/Chart. el (clj->js data))))
                               (do (some-> @drawn
                                           .destroy)
                                   (reset! drawn nil))))}])))

(defn bar-chart [data] (chart "Bar chart" data))

(defn bubble-chart [data] (chart "Bubble chart" data))

(defn doughnut-chart [data] (chart "Doughnut chart" data))

(defn line-chart [data] (chart "Line chart" data))

(defn polar-chart [data] (chart "Polar chart" data))

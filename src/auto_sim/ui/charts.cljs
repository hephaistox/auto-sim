(ns auto-sim.ui.charts
  "Chart.js charts (the global `js/Chart`), each drawn in its own `canvas` element.

  The element is reached by a React ref, not by its id in `js/document`: the chart is drawn wherever its component is
  mounted, a page of the application or the frame of a portfolio scene (#18).

  Each chart takes its `data`, in the format of Chart.js, and `opts`, optional: `:label`, what a screen reader tells of
  the chart, to be given by the client, who knows what it shows, and `:lang`, the language of the label, `:en` by
  default. Without a label, the kind of the chart is told in this language."
  (:require
   [auto-sim.ui.story-screen.browser :as sim-browser]))

(def dic
  "The kinds of chart, in French, English and Polish."
  {:bar {:fr "Graphique en barres"
         :en "Bar chart"
         :pl "Wykres słupkowy"}
   :bubble {:fr "Graphique à bulles"
            :en "Bubble chart"
            :pl "Wykres bąbelkowy"}
   :doughnut {:fr "Graphique en anneau"
              :en "Doughnut chart"
              :pl "Wykres pierścieniowy"}
   :line {:fr "Courbe"
          :en "Line chart"
          :pl "Wykres liniowy"}
   :polar {:fr "Graphique polaire"
           :en "Polar chart"
           :pl "Wykres biegunowy"}})

(defn- chart
  [kind
   data
   {:keys [label lang]
    :or {lang :en}}]
  (let [drawn (atom nil)
        ;; Drawn at once when the user asked for less motion
        data (cond-> data
               (sim-browser/reduced-motion?) (assoc-in [:options :animation] false))
        ;; The same function at each rendering, which would draw the chart again otherwise
        draw! (fn [el]
                (some-> @drawn
                        .destroy)
                (reset! drawn (when el (js/Chart. el (clj->js data)))))]
    (fn [& _] [:canvas {:role "img"
                        :aria-label (or label (get-in dic [kind lang]))
                        :lang (name lang)
                        :ref draw!}])))

(defn bar-chart ([data] (bar-chart data {})) ([data opts] (chart :bar data opts)))

(defn bubble-chart ([data] (bubble-chart data {})) ([data opts] (chart :bubble data opts)))

(defn doughnut-chart ([data] (doughnut-chart data {})) ([data opts] (chart :doughnut data opts)))

(defn line-chart ([data] (line-chart data {})) ([data opts] (chart :line data opts)))

(defn polar-chart ([data] (polar-chart data {})) ([data opts] (chart :polar data opts)))

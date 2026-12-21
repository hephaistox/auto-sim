(ns auto-sim.portfolio
  "Entry point of the portfolio of the user interface components (#18), `bb portfolio`: a visual check, out of the tests.

  Each `*-scenes` namespace required here shows one component in its cases."
  (:require
   [auto-sim.animation-scenes]
   [auto-sim.canvas-scenes]
   [auto-sim.chart-scenes]
   [auto-sim.control-bar-scenes]
   [auto-sim.modal-scenes]
   [auto-sim.ui.speed-scenes]
   [auto-sim.ui.time-picker-scenes]
   [portfolio.ui :as ui]))

(defn init
  []
  (ui/start! {:config
              {:canvas-path "/canvas.html"
               :css-paths
               ["https://www.w3schools.com/w3css/4/w3.css"
                "https://cdnjs.cloudflare.com/ajax/libs/font-awesome/6.5.1/css/all.min.css"]}}))

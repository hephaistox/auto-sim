(ns auto-sim.scene-utils "What the scenes of the portfolio share.")

(defn show-edn
  "Shows `data` as edn, to see the state a scene changes."
  [data]
  [:pre {:style {:font-size "0.8em"
                 :white-space "pre-wrap"
                 :overflow-wrap "anywhere"}}
   (pr-str data)])

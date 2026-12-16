(ns auto-sim.ui.opts
  "Options of a hiccup element."
  (:require
   [clojure.string :as str]))

(defn merge-opts
  "Merges the options `map2` into `map1`: classes are joined and styles merged, other keys of `map2` win."
  [map1 map2]
  (-> (merge map1 map2)
      (assoc :class (str/trim (str (:class map1) " " (:class map2))))
      (assoc :style (merge (:style map1) (:style map2)))))

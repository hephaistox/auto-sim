(ns auto-sim.ui.speed
  "Speed controls the animation time"
  (:require
   [auto-sim.ui.event   :refer [int-value]]
   [auto-sim.ui.opts    :refer [merge-opts]]
   [auto-sim.ui.palette :refer [color]]))

(def dic
  "The name of the cursor, in French, English and Polish."
  {:speed {:fr "Vitesse"
           :en "Speed"
           :pl "Prędkość"}})

(defn- index-of
  [v target*]
  (some (fn [[idx val]] (when (= val target*) idx)) (map-indexed vector v)))

(defn- clamp-idx
  [idx n]
  (some-> idx
          (min (dec n))
          (max 0)))

(defn time-speed
  "A cursor choosing a value among the vector `vals`, e.g. the speeds of an animation.

  It shows `val`, else `default-value`, else the first one. `on-change-fn` is called with the value chosen. `opts`, the
  options of the hiccup element, may be omitted. Its `:lang`, `:en` by default, is the one of the name a screen reader
  tells; its `:label` replaces it."
  ([vals val on-change-fn] (time-speed {} vals val on-change-fn nil))
  ([a b c d] (if (map? a) (time-speed a b c d nil) (time-speed {} a b c d)))
  ([{:keys [lang label]
     :or {lang :en}
     :as opts}
    vals
    val
    on-change-fn
    default-value]
   (let [idx (or (index-of vals val) (index-of vals default-value) 0)]
     [:input
      (merge-opts {:style {:height "2em"
                           :min-height "24px"
                           :accent-color (color :accent)
                           :cursor "grab"}
                   :lang (name lang)
                   :aria-label (or label (get-in dic [:speed (keyword lang)]))
                   :aria-valuetext (str (get vals idx))
                   :min 0
                   :max (dec (count vals))
                   :value idx
                   :type "range"
                   :on-change (fn [e]
                                (when (fn? on-change-fn)
                                  (some->> (clamp-idx (int-value e) (count vals))
                                           (get vals)
                                           on-change-fn)))}
                  (dissoc opts :lang :label))])))

(ns auto-sim.ui.speed
  "Speed controls the animation time"
  (:require
   [auto-sim.ui.event :refer [int-value]]
   [auto-sim.ui.opts  :refer [merge-opts]]))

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
  options of the hiccup element, may be omitted."
  ([vals val on-change-fn] (time-speed {} vals val on-change-fn nil))
  ([a b c d] (if (map? a) (time-speed a b c d nil) (time-speed {} a b c d)))
  ([opts vals val on-change-fn default-value]
   [:input
    (merge-opts {:style {:height "2em"
                         :cursor "grab"}
                 :min 0
                 :max (dec (count vals))
                 :value (or (index-of vals val) (index-of vals default-value) 0)
                 :class "w3-light-grey w3-round-xlarge"
                 :type "range"
                 :on-change (fn [e]
                              (when (fn? on-change-fn)
                                (some->> (clamp-idx (int-value e) (count vals))
                                         (get vals)
                                         on-change-fn)))}
                opts)]))

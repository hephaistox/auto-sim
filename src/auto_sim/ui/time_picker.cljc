(ns auto-sim.ui.time-picker
  "A time picker allows the user to manually select the time in a predefined range.

  `tp-data` describes the range, it does not change: `:min` (default 0), `:max`, `:time` the time shown at first,
  `:step` (default 1) and `:fast-step` (default 10) of the buttons. `tp-vals` is what the user chose: its `:time`.

  The range could be:
  - completly predefined with `min` and `max`;
  - with a `max` to be discovered when you advance in time: a function of `tp-vals` returns it once it is known, `nil`
    before. Until then, the range is extended with [[after-last]]."
  (:require
   [auto-opti.maths         :as opt-maths]
   [auto-sim.ui.control-bar :as sim-bar]
   [auto-sim.ui.event       :refer [int-value]]
   [auto-sim.ui.opts        :refer [merge-opts]]
   [auto-sim.ui.palette     :refer [color]]))

(def dic
  "The texts of the picker, in French, English and Polish: those of its buttons are the ones of the control bar."
  (merge sim-bar/dic
         {:time {:fr "Date"
                 :en "Time"
                 :pl "Data"}}))

(def after-last "When the last element is not reached, this extends the range" 1.2)

(defn- clamp-time
  "Time picker is defaulted to minimum, clamped between min and max."
  [t min max]
  (cond-> (or t min)
    max (clojure.core/min max)
    min (clojure.core/max min)))

(defn get-time
  "Returns `t` time which is defaulted and clamped."
  [{:keys [min max]
    :as tp-data}
   tp-vals]
  (-> (or (:time tp-vals) (:time tp-data) min 0)
      (clamp-time min max)))

(defn update-time
  "Update `tp-vals` so time is set to `new-time`, as is: [[time-picker]] only gives times in its range, and [[get-time]]
  clamps the one it reads."
  [tp-vals new-time]
  (assoc tp-vals :time new-time))

(defn time-picker
  "A time picker is selecting one of date in a process between `min` and `max`, see the namespace for `tp-data` and
  `tp-vals`.

  `change-value-fn` is called with the time chosen by the user, always in the range, and never by the rendering.
  `dynamic-max-fn`, optional, discovers `max` when `tp-data` has none. Without any of them, it is disabled.

  `opts`, the options of the hiccup element, may be omitted. Its `:lang`, `:en` by default, is the one of the texts;
  its `:label` replaces the one of the cursor."
  ([tp-data tp-vals change-value-fn] (time-picker {} tp-data tp-vals change-value-fn nil))
  ([a b c d] (if (fn? c) (time-picker {} a b c d) (time-picker a b c d nil)))
  ([{:keys [lang label]
     :or {lang :en}
     :as opts}
    tp-data
    tp-vals
    change-value-fn
    dynamic-max-fn]
   (let [{:keys [fast-step step min]
          :or {fast-step 10
               step 1
               min 0}}
         tp-data
         lang (keyword lang)
         tr #(get-in dic [% lang])
         dynamic? (fn? dynamic-max-fn)
         disabled? (and (nil? (:max tp-data)) (not dynamic?))
         max-at (fn [tp-vals] (or (:max tp-data) (when dynamic? (dynamic-max-fn tp-vals))))
         max (max-at tp-vals)
         time (clamp-time (or (:time tp-vals) (:time tp-data)) min max)
         change! (fn [new-time]
                   (when (and new-time (not disabled?) (fn? change-value-fn))
                     ;; The maximum may be discovered at the time asked
                     (change-value-fn
                      (clamp-time new-time min (or max (max-at (update-time tp-vals new-time)))))))
         button (fn [k delta] (sim-bar/button k tr disabled? (fn [_] (change! (+ time delta)))))]
     [:div
      (merge-opts {:lang (name lang)
                   :style {:display "flex"
                           :flex-wrap "wrap"
                           :align-items "center"
                           :gap "0.3rem"
                           :color (color :text)}}
                  (dissoc opts :lang :label))
      (button :fast-back (- fast-step))
      (button :back (- step))
      [:label {:style {:display "flex"
                       :align-items "center"
                       :gap "0.4rem"}}
       (or label (tr :time))
       [:input {:type "range"
                :min min
                :disabled disabled?
                :value time
                :max (or max (opt-maths/ceil (* after-last time)))
                :style {:min-height "24px"
                        :accent-color (color :accent)
                        :cursor (if disabled? "default" "grab")}
                :on-change (fn [e] (change! (int-value e)))}]]
      (button :step step)
      (button :fast-step fast-step)])))

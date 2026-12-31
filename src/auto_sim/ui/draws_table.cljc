(ns auto-sim.ui.draws-table
  "The table of the last iterations, e.g. the draws of a simulation, the newest first and highlighted, its height kept by
  empty rows, with a row of totals. Each column is a function of the iteration; the iteration hovered is kept by the
  caller, so that another view, e.g. a drawing, can show the same one; hovered, or reached by the keyboard, a row tells
  its iteration under it, with hiccup given by the caller.

  The table follows the width of its container: on a 320 px phone, the gaps between columns and the totals shrink, so
  that numbers of 6 digits stay in the frame. Hiccup, styles inline (CSP compatible)."
  (:require
   [auto-sim.ui.palette :refer [color]]))

(def ^:private padding "0.4em clamp(1px, calc(2cqi - 4px), 0.3em)")

(def ^:private tall-padding "0.65em clamp(1px, calc(2cqi - 4px), 0.3em)")

(def ^:private th
  {:text-align "right"
   :padding padding
   :white-space "nowrap"
   :font-weight 600
   :font-size "0.85em"
   :color (color :muted)
   :border-bottom (str "2px solid " (color :line))})

(def ^:private td
  {:text-align "right"
   :padding padding
   :white-space "nowrap"
   :font-variant-numeric "tabular-nums"})

(def ^:private total-td
  (assoc td
         :font-weight 800
         :font-size "clamp(1em, 3.6cqi, 1.15em)"
         :border-top (str "2px solid " (color :text))))

(defn- row-bottom
  "The distance from the top of the table to the bottom of the row the event `e` happened on, or in."
  [e]
  #?(:cljs (let [row (.closest (.-currentTarget e) "tr")]
             (+ (.-offsetTop row) (.-offsetHeight row)))
     :clj (when e nil)))

(defn- keyboard-click?
  "Whether the click `e` comes from the keyboard: a mouse or a finger counts its clicks in `detail`."
  [e]
  #?(:cljs (zero? (.-detail e))
     :clj (nil? e)))

(defn- in-sight!
  "Scrolls to the element of the event `e`: the browser leaves it where it is when something sticky hides it."
  [e]
  #?(:cljs (.scrollIntoView (.-currentTarget e) #js {:block "nearest"})
     :clj (when e nil)))

(defn- detail-button
  "What the first column shows, `shown`, as a button telling the iteration `i`, reached by the keyboard too."
  [shown i {:keys [detail-label scroll-margin]} told? hover!]
  [:button {:type "button"
            :aria-expanded told?
            :title detail-label
            :on-focus (fn [e] (in-sight! e) (hover! i e))
            :on-blur (fn [e] (hover! nil e))
            :on-click (fn [e] (hover! (when-not (and told? (keyboard-click? e)) i) e))
            :style (cond-> {:min-width "24px"
                            :min-height "24px"
                            :padding 0
                            :border "none"
                            :background "none"
                            :color "inherit"
                            :font "inherit"
                            :text-align "right"
                            :cursor "pointer"}
                     scroll-margin (assoc :scroll-margin scroll-margin))}
   shown])

(defn draws-table
  "The table of the `:rows` last of the `:n` first iterations, from the map `options`:

  * `:columns`, a vector of columns, each a map of:
    * `:title`, written in the head, in the CSS color `:title-color` if given;
    * `:width`, its CSS width, optional: given to every column, e.g. in percents, the widths no longer follow what the
      rows show, so that the columns do not move as the iterations go by; a column still widens when what it shows
      would not fit, e.g. on a phone, and the others share what is left;
    * `:value`, `(value i)`, what is written for the iteration `i`, the first being `0`, in the CSS color `(color i)`
      when `:color` is given;
    * `:total`, written in the row of totals, in the CSS color `:total-color`; `:label?` writes it smaller and muted,
      as a word and not a number;
  * the row of totals is shown when a column has a `:total`;
  * `:hovered`, the iteration hovered, `nil` for none, and `:hovered-top`, the bottom of its row in pixels, both kept by
    the caller; `:on-hover`, `(on-hover i top)`, called when a row is entered, `(on-hover nil nil)` when it is left;
  * `:detail`, `(detail i)`, hiccup telling the iteration hovered, shown under its row, above the next ones; the first
    column is then a button showing it, for the keyboard, named by `:detail-label`; closing it with Escape is left to
    the caller;
  * `:scroll-margin`, in CSS, the room kept around that button when it is reached, for what is sticky on the page;
  * `:tall?`, higher rows, easier to touch, e.g. on a phone."
  [{:keys [n rows columns hovered hovered-top on-hover detail tall?]
    :as options}]
  (let [hover! (fn [i e] (when on-hover (on-hover i (when i (row-bottom e)))))
        padded #(cond-> %
                  tall? (assoc :padding tall-padding))
        th (padded th)
        td (padded td)
        total-td (padded total-td)]
    [:div {:style {:position "relative"
                   :container-type "inline-size"}}
     [:table {:style {:border-collapse "collapse"
                      :table-layout "auto"
                      :width "100%"
                      :white-space "nowrap"
                      :font-size "clamp(0.72rem, 3.1cqi, 1rem)"
                      :color (color :text)}}
      [:thead
       [:tr
        (for [[k {:keys [title title-color width]}] (map-indexed vector columns)]
          ^{:key k}
          [:th {:style (cond-> th
                         title-color (assoc :color title-color)
                         width (assoc :width width))}
           title])]]
      [:tbody
       (for [i (range (dec n) (max -1 (- n (inc rows))) -1)
             :let [newest? (= i (dec n))
                   told? (boolean (and detail hovered-top (= hovered i)))]]
         ^{:key i}
         [:tr {:style {:background (cond
                                     (= hovered i) (color :accent-soft)
                                     newest? (color :soft)
                                     :else "transparent")
                       :font-weight (if newest? 700 400)
                       :border-bottom (str "1px solid " (color :line))
                       :cursor (when (or on-hover detail) "pointer")}
               :on-mouse-enter #(hover! i %)
               :on-mouse-leave #(hover! nil %)}
          (for [[k column] (map-indexed vector columns)
                :let [c (:color column)
                      shown ((:value column) i)]]
            ^{:key k}
            [:td {:style (cond-> td
                           c (assoc :color (c i)))}
             (if (and detail (zero? k)) (detail-button shown i options told? hover!) shown)])])
       (for [row (range rows)
             :let [i (- n 1 row)]
             :when (neg? i)]
         ^{:key (str "empty-" row)}
         [:tr {:style {:border-bottom (str "1px solid " (color :line))}}
          [:td {:style td
                :col-span (count columns)}
           "\u00a0"]])]
      (when (some #(contains? % :total) columns)
        [:tfoot
         [:tr
          (for [[k {:keys [total total-color label?]}] (map-indexed vector columns)]
            ^{:key k}
            [:td {:style (cond-> total-td
                           label? (assoc :color (color :muted) :font-size "0.95em")
                           total-color (assoc :color total-color))}
             total])]])]
     (when detail
       ;; There before what it tells, for a screen reader to say it
       [:div {:role "status"}
        (when (and hovered-top hovered (< hovered n))
          [:div {:style {:position "absolute"
                         :top hovered-top
                         :left "8%"
                         :right "8%"
                         :z-index 2
                         :pointer-events "none"}}
           (detail hovered)])])]))

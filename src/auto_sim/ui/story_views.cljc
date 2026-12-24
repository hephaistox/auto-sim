(ns auto-sim.ui.story-views
  "The views of a screen telling a story over a simulation (#77): panels, layouts, text with emphasis, levels of
  reading. Hiccup only, styles inline (CSP compatible), nothing of the browser."
  (:require
   [auto-sim.ui.palette :refer [color visually-hidden]]
   [clojure.string      :as str]))

(def dic
  "The texts of the views, in French and English."
  {:discovery {:fr "Découverte"
               :en "Discovery"}
   :school {:fr "Lycée"
            :en "High school"}
   :expert {:fr "Expert"
            :en "Expert"}
   :level {:fr "Niveau de lecture"
           :en "Reading level"}
   :tutorial {:fr "Mode d'emploi"
              :en "How to use"}})

(defn view-id "The id of the element showing the view `k`." [k] (str "sim-view-" (name k)))

(defn phone?
  "Whether the screen is a phone's: narrow, or low as a phone held flat. The controls and the levels of reading are
  then folded, to give their room to the story and the views."
  [{:keys [width height]}]
  (or (< width 600) (< height 500)))

(defn rich-text
  "`text` with the words between `**` emphasized, and the French punctuation kept on the line of its word."
  [text]
  (into [:<>]
        (map-indexed (fn [i part]
                       (if (odd? i)
                         ^{:key i}
                         [:strong {:style {:color (color :accent)}}
                          part]
                         ^{:key i} [:span part]))
                     (str/split (str/replace text #" ([?:;!])" "\u00a0$1") #"\*\*" -1))))

(defn panel
  "A view of the screen, lifted by a shadow when the story puts the focus on it, faded when the focus is elsewhere; no
  colored frame, which would be one more square around the drawing. Before the story reveals it, it is only a ghost,
  barely seen, so that nothing moves when it appears or takes the focus; or, on a narrow screen, where every view has
  the width of the screen, it is not there at all.
  `seen` is `:shown`, `:ghost`, `:gone` or, on a narrow screen, `{:folded label :on-unfold f}`: a view the story does
  not look at shrinks to its label, so the one it looks at comes up under the text; a touch unfolds it.
  `title`, its heading, is for the screen readers only when it is `title-hidden?`.
  `focus` is the set of the views in focus, `still?` removes the transitions: a printed page, or one shown at once."
  [{:keys [focus seen k title title-hidden? still?]} & children]
  (if (map? seen)
    [:button {:on-click (:on-unfold seen)
              :aria-expanded false
              :style {:display "flex"
                      :justify-content "space-between"
                      :width "100%"
                      :padding "0.6rem 1.2rem"
                      :background (color :card)
                      :border (str "1px solid " (color :control-line))
                      :border-radius "10px"
                      :color (color :muted)
                      :font-size "1rem"
                      :font-weight 600
                      :cursor "pointer"}}
     [:span (:folded seen)]
     [:span {:aria-hidden true}
      "▾"]]
    (let [visible? (= :shown seen)
          focused? (contains? focus k)
          faded? (and (seq focus) (not focused?))]
      (into [:section {:id (view-id k)
                       :aria-labelledby (when title (str (view-id k) "-title"))
                       :inert (not visible?)
                       :aria-hidden (not visible?)
                       :style {:background (color :card)
                               :border (str "1px solid " (color :line))
                               :border-radius "10px"
                               :padding "1rem 1.2rem"
                               :box-shadow (if focused? "0 6px 24px rgba(44, 62, 80, 0.16)" "none")
                               ;; A view not shown yet is a silhouette, out of reach (inert, hidden from assistive
                               ;; technologies); a view out of focus loses its colors, not its contrast (WCAG AA).
                               :opacity (if visible? 1 0.25)
                               :filter (if (and visible? faded?) "grayscale(1)" "none")
                               :pointer-events (if visible? "auto" "none")
                               :display (if (= :gone seen) "none" "block")
                               :transition
                               (if still? "none" "opacity 0.8s, filter 0.8s, box-shadow 0.6s")
                               ;; Holds what is hidden in it
                               :position "relative"
                               :min-width 0}}
             (when title
               [:h2 {:id (str (view-id k) "-title")
                     :style (if title-hidden?
                              visually-hidden
                              {:font-size "1.1rem"
                               :margin "0 0 0.6rem"
                               :color (color :text)})}
                title])]
            children))))

(defn tutorial-tag
  "The mark of a scene telling how to use the screen."
  [tr]
  [:div {:style {:display "inline-block"
                 :margin-bottom "0.3rem"
                 :padding "0.1rem 0.5rem"
                 :border-radius "999px"
                 :background (color :soft)
                 :border (str "1px solid " (color :line))
                 :color (color :muted)
                 :font-size "0.75rem"
                 :font-weight 600}}
   (str "ⓘ " (tr :tutorial))])

;; ********************************************************************************
;; Levels of reading
;; ********************************************************************************

(defn face
  "A face drawn with a line of `stroke`: a child, a pupil with a pencil, or a graduate with the cap of the American
  universities."
  [level stroke]
  (let [line {:fill "none"
              :stroke stroke
              :stroke-width 1.6
              :stroke-linecap "round"
              :stroke-linejoin "round"}]
    (into
     [:svg {:view-box "0 0 32 32"
            :width 30
            :height 30
            :aria-hidden true}]
     (case level
       :discovery [[:circle
                    (merge line
                           {:cx 16
                            :cy 18
                            :r 10})]
                   [:path (merge line {:d "M13 8 C12 4 17 3 17 6"})]
                   [:circle {:cx 12.5
                             :cy 17
                             :r 1.6
                             :fill stroke}]
                   [:circle {:cx 19.5
                             :cy 17
                             :r 1.6
                             :fill stroke}]
                   [:path (merge line {:d "M12 22 Q16 26 20 22"})]]
       :school [[:circle
                 (merge line
                        {:cx 15
                         :cy 17
                         :r 10})]
                [:path (merge line {:d "M7 13 Q15 4 23 13"})]
                [:circle {:cx 11.5
                          :cy 16.5
                          :r 1.2
                          :fill stroke}]
                [:circle {:cx 18.5
                          :cy 16.5
                          :r 1.2
                          :fill stroke}]
                [:path (merge line {:d "M12 22 L18 22"})]
                [:path (merge line {:d "M25 30 L31 18 L29.5 17 L23.5 29 Z"})]]
       :expert [[:circle
                 (merge line
                        {:cx 16
                         :cy 20
                         :r 9})]
                [:path {:d "M3 9 L16 4 L29 9 L16 14 Z"
                        :fill stroke}]
                [:path (merge line {:d "M9 11.5 L9 15 Q16 18 23 15 L23 11.5"})]
                [:path (merge line {:d "M27 9.5 L27 16"})]
                [:circle {:cx 12.5
                          :cy 20
                          :r 1.2
                          :fill stroke}]
                [:circle {:cx 19.5
                          :cy 20
                          :r 1.2
                          :fill stroke}]
                [:path (merge line {:d "M13 24.5 Q16 26.5 19 24.5"})]]))))

(defn level-picker
  "The three levels of reading, each shown by a face and a word; the chosen one in the accent color."
  [{:keys [levels chosen tr on-choose]}]
  [:div {:role "group"
         :aria-label (tr :level)
         :title (tr :level)
         :style {:display "flex"
                 :gap "0.3rem"}}
   (for [l levels
         :let [on? (= l chosen)
               c (color (if on? :accent :muted))]]
     ^{:key l}
     [:button {:on-click (fn [_] (on-choose l))
               :aria-pressed on?
               :style {:display "flex"
                       :flex-direction "column"
                       :align-items "center"
                       :gap "0.1rem"
                       :padding "0.25rem 0.45rem"
                       :border-radius "8px"
                       :border (str "1px solid " (if on? (color :accent) "transparent"))
                       :background (if on? (color :accent-soft) "transparent")
                       :color c
                       :font-size "0.72rem"
                       :font-weight (if on? 700 400)
                       :cursor (if on? "default" "pointer")}}
      [face l c]
      (tr l)])])

(defn level-toggle
  "On a phone, the level of reading chosen, by its face alone: a touch shows the three levels to choose another one."
  [{:keys [chosen tr on-open]}]
  (let [l chosen
        label (str (tr :level) " : " (tr l))]
    [:button {:on-click (fn [_] (on-open))
              :aria-label label
              :aria-expanded false
              :title label
              :style {:display "flex"
                      :align-items "center"
                      :gap "0.15rem"
                      :padding "0.2rem 0.35rem"
                      :border-radius "8px"
                      :border (str "1px solid " (color :accent))
                      :background (color :accent-soft)
                      :color (color :accent)
                      :cursor "pointer"}}
     [face l (color :accent)]
     [:span {:style {:font-size "0.7rem"}}
      "▾"]]))

;; ********************************************************************************
;; Layout
;; ********************************************************************************

(def wide-px "The width from which the views take two columns beside the whole story." 1300)

(def medium-px "The width from which the views are beside the story." 800)

(defn layout-of
  "The layout of a screen `width` pixels wide, or of a printed page: `:wide`, `:medium` or `:narrow`."
  [width print?]
  (cond
    print? :narrow
    (>= width wide-px) :wide
    (>= width medium-px) :medium
    :else :narrow))

(defn layout
  "The screen for its `kind`, see [[layout-of]]. `columns` tells where each view is, a map from the kind to its columns,
  vectors of keys of `views`:

  * `:wide`, two columns, beside the `whole` story, which stays in sight;
  * `:medium`, two columns, the first one under the `story`, so that no side stays empty;
  * `:narrow`, one column, under the `story`.

  Every view keeps its place from the start."
  [kind columns views story whole]
  (let [column {:display "flex"
                :flex-direction "column"
                :gap "1rem"
                :min-width 0}
        row {:display "flex"
             :gap "1rem"
             :align-items "flex-start"}
        [col-1 col-2] (get columns kind)]
    (case kind
      :wide [:div {:style row}
             (into [:div {:style (assoc column :flex "1 1 0")}]
                   (map views)
                   col-1)
             (into [:div {:style (assoc column :flex "1 1 0")}]
                   (map views)
                   col-2)
             [:div {:style {:position "sticky"
                            :top "1rem"
                            :flex "0 0 420px"}}
              whole]]
      :medium [:div {:style row}
               (into [:div {:style (assoc column :flex "0 0 380px")}
                      story]
                     (map views)
                     col-1)
               (into [:div {:style (assoc column :flex "1 1 0")}]
                     (map views)
                     col-2)]
      :narrow (into [:div {:style column}
                     story]
                    (map views)
                    col-1))))

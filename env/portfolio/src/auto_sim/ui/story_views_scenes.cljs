(ns auto-sim.ui.story-views-scenes
  (:require
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.palette     :refer [color]]
   [auto-sim.ui.story-views :as sim-views]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [reagent.core            :as r]))

(configure-scenes {:title "Views of a story"
                   :collection :story})

(def ^:private levels [:discovery :school :expert])

(defn- tr [k] (get-in sim-views/dic [k :en]))

(defn- swatch
  "A colored square, to see a view lose its colors when the focus is elsewhere."
  [text]
  [:div {:style {:display "flex"
                 :align-items "center"
                 :gap "0.6rem"}}
   [:div {:style {:width "2rem"
                  :height "2rem"
                  :border-radius "6px"
                  :background (color :accent)}}]
   text])

(defscene
 rich-text
 "### Text with emphasis
The words between `**` are in the accent color. In French, `?`, `:`, `;` and `!` stay on the line of their word."
 [:div
  [:p [sim-views/rich-text "Does a **dart** thrown at random land **inside** the circle?"]]
  [:p
   [sim-views/rich-text "Une **fléchette** lancée au hasard tombe-t-elle **dans** le cercle ?"]]])

(defscene
 panels
 "### Panels, as the story sees them
The story puts the focus on the first one: it is lifted, the second one loses its colors. With no focus, every view is
as the third one. The fourth one is not revealed yet: a ghost, out of reach, which keeps its place. The fifth one is
out of focus as the second one, but its colors tell something: it keeps them."
 [:div {:style {:display "grid"
                :grid-template-columns "repeat(2, minmax(0, 1fr))"
                :gap "1rem"}}
  [sim-views/panel {:k :a
                    :title "In focus"
                    :seen :shown
                    :focus #{:a}}
   [swatch "Lifted by a shadow"]]
  [sim-views/panel {:k :b
                    :title "Out of focus"
                    :seen :shown
                    :focus #{:a}}
   [swatch "In grey"]]
  [sim-views/panel {:k :c
                    :title "No focus at all"
                    :seen :shown
                    :focus #{}}
   [swatch "As it is"]]
  [sim-views/panel {:k :d
                    :title "Not revealed"
                    :seen :ghost
                    :focus #{}}
   [swatch "Barely seen"]]
  [sim-views/panel {:k :f
                    :title "Out of focus, colors kept"
                    :seen :shown
                    :keeps-colors? true
                    :focus #{:a}}
   [swatch "In color"]]])

(defn- folding
  []
  (let [folded? (r/atom true)]
    (fn [] [:div {:style {:max-width "24rem"}}
            [sim-views/panel {:k :e
                              :title "The table"
                              :focus #{}
                              :seen (if @folded?
                                      {:folded "The table"
                                       :on-unfold #(reset! folded? false)}
                                      :shown)}
             [swatch "Unfolded"]]
            [:button {:on-click #(reset! folded? true)
                      :style {:margin-top "0.6rem"}}
             "Fold it again"]])))

(defscene
 folded-panel
 "### A panel folded on a narrow screen
The story does not look at it: it shrinks to its label. A touch unfolds it."
 [(fn [] [folding])])

(defscene tutorial-tag
          "### The mark of a scene telling how to use the screen"
          [sim-views/tutorial-tag tr])

(defscene
 faces
 "### The faces of the levels of reading
A child, a pupil with a pencil, a graduate; in the muted color, then in the accent color."
 [:div {:style {:display "flex"
                :gap "1rem"}}
  (for [stroke [(color :muted) (color :accent)]
        l levels]
    ^{:key (str l stroke)} [sim-views/face l stroke])])

(defn- picking
  [_toggle?]
  (let [state (r/atom {:chosen :school
                       :open? false})]
    (fn [toggle?]
      (let [{:keys [chosen open?]} @state
            choose #(swap! state assoc :chosen % :open? false)]
        [:div
         (if (and toggle? (not open?))
           [sim-views/level-toggle {:chosen chosen
                                    :tr tr
                                    :on-open #(swap! state assoc :open? true)}]
           [sim-views/level-picker {:levels levels
                                    :chosen chosen
                                    :tr tr
                                    :on-choose choose}])
         [show-edn @state]]))))

(defscene level-picker
          "### The level of reading, chosen by a touch
The chosen one is in the accent color."
          [(fn [] [picking false])])

(defscene
 level-toggle
 "### The level of reading, folded on a phone
Its face alone; a touch shows the three levels, a choice folds them again."
 [(fn [] [picking true])])

(def ^:private columns
  {:wide [[:drawing] [:table :counter] [:chart]]
   :medium [[:drawing :chart] [:table :counter]]
   :narrow [[:drawing :table :counter :chart]]})

(defn- view
  [k]
  [sim-views/panel {:k k
                    :title (name k)
                    :seen :shown
                    :focus #{}}
   [swatch (str "The view " (name k))]])

(defn- story-box
  [text]
  [:div {:style {:padding "1rem"
                 :border (str "2px dashed " (color :line))
                 :border-radius "10px"}}
   text])

(defn- layout
  [kind width]
  [:div {:style {:width width}}
   [sim-views/layout kind columns view [story-box "The text of the scene"] false]])

(defscene layout-wide
          "### Wide layout, 1300 px and more
Three columns of views, under the text of the scene."
          [layout :wide "1300px"])

(defscene layout-medium
          "### Medium layout, from 800 px
Two columns of views, under the text of the scene."
          [layout :medium "900px"])

(defscene
 layout-narrow
 "### Narrow layout, under 800 px, and printed pages
One column, under the text of the scene."
 [layout :narrow "360px"])

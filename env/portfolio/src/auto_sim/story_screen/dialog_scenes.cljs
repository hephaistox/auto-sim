(ns auto-sim.story-screen.dialog-scenes
  (:require
   [auto-sim.scene-utils            :refer [show-edn]]
   [auto-sim.ui.story-screen.dialog :as sim-dialog]
   [auto-sim.ui.story-views         :as sim-views]
   [portfolio.reagent-18            :refer-macros [configure-scenes defscene]]
   [reagent.core                    :as r]))

(configure-scenes {:title "Questions before a story"
                   :collection :story})

(defn- tr-of [lang] #(get-in (merge sim-views/dic sim-dialog/dic) [% lang]))

(defn- asking
  "A button opening the `question`, a function of the callback of its answer; the last answer is shown. The frame of a
  scene takes the height of its content, where a dialog takes no room: the room of the dialog is kept."
  [_question]
  (let [state (r/atom {:open? false})]
    (fn [question] [:div {:style {:min-height "34rem"}}
                    [:button {:on-click #(swap! state assoc :open? true)}
                     "Open the question"]
                    (when (:open? @state)
                      [question
                       #(reset! state {:open? false
                                       :answer %})])
                    [show-edn (dissoc @state :open?)]])))

(defn- asking-level
  [lang minutes]
  [asking
   (fn [on-answer] [sim-dialog/level-question {:levels [:discovery :school :expert]
                                               :default-level :discovery
                                               :minutes minutes
                                               :tr (tr-of lang)
                                               :on-answer on-answer}])])

(defscene
 level-question
 "### The level of reading, asked at the first visit
A level is chosen by a click, the answer sent by the button or by a double click on a level. Escape, or a click on the
grey around, leaves the question with the level chosen. The duration follows the level chosen."
 [(fn [] [asking-level
          :en
          {:discovery 4
           :school 6
           :expert 9}])])

(defscene level-question-fr
          "### The same question, in French"
          [(fn [] [asking-level
                   :fr
                   {:discovery 4
                    :school 6
                    :expert 9}])])

(defscene
 level-question-no-duration
 "### Without a duration
When the screen can't tell it, the question says nothing about it."
 [(fn [] [asking-level :en nil])])

(defscene
 voice-question
 "### The voice, refused by the browser
Asked when the browser refuses to play a sound before the visitor touched the page. Escape, or a click on the grey
around, goes on without the voice."
 [(fn [] [asking
          (fn [on-answer] [sim-dialog/voice-question {:tr (tr-of :en)
                                                      :on-answer on-answer}])])])

(ns auto-sim.ui.story-start-scenes
  (:require
   [auto-sim.scene-utils    :refer [show-edn]]
   [auto-sim.ui.story-start :as sim-start]
   [auto-sim.ui.story-views :as sim-views]
   [portfolio.reagent-18    :refer-macros [configure-scenes defscene]]
   [reagent.core            :as r]))

(configure-scenes {:title "Page before a story"
                   :collection :story})

(def ^:private minutes
  {:discovery 4
   :school 6
   :expert 9})

(defn- starting
  [_lang _opts]
  (let [state (r/atom {:level :discovery})]
    (fn [lang opts]
      (let [{:keys [level]} @state]
        [:div
         [sim-start/start
          (merge {:tr #(get-in (merge sim-views/dic sim-start/dic) [% lang])
                  :levels [:discovery :school :expert]
                  :level level
                  :on-level #(swap! state assoc :level %)
                  :minutes (minutes level)
                  :on-listen #(swap! state assoc :clicked :listen)
                  :on-read #(swap! state assoc :clicked :read)
                  :on-restart #(swap! state assoc :clicked :restart)}
                 opts)]
         [show-edn @state]]))))

(def ^:private intro
  {:title "Queues, explained with a bakery"
   :text
   "Before opening a second till, a shop may try it out on a computer: that is **simulation**."})

(defscene
 first-visit
 "### At the first visit
What the story is about, the level of reading, and a button per mode: the voice reads, or the visitor does. The duration
follows the level."
 [(fn [] [starting :en intro])])

(defscene
 first-visit-fr
 "### The same page, in French"
 [(fn []
    [starting
     :fr
     {:title "Les files d'attente, expliquées avec une boulangerie"
      :text
      "Avant d'ouvrir une deuxième caisse, un magasin peut l'essayer sur ordinateur : c'est la **simulation**."}])])

(defscene
 back-from-the-story
 "### Back from the story, to change a setting
The buttons go back to the step left; a small one forgets it."
 [(fn [] [starting :en (assoc intro :resume-title "The second till")])])

(defscene
 voice-refused
 "### The voice, refused by the browser
Before the visitor touched the page, the browser may refuse any sound: it is told, the audio button gives the consent."
 [(fn [] [starting :en (assoc intro :voice-refused? true)])])

(defscene
 no-introduction
 "### Without an introduction, a voice nor a duration
A story may have none: the level and one button remain."
 [(fn [] [starting
          :en
          {:on-listen nil
           :minutes nil}])])

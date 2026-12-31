(ns auto-sim.story-screen-scenes
  (:require
   [auto-core.web.local-storage    :as local-storage]
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.event-queue    :as sim-queue]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.engine.scheduler      :as sim-engine]
   [auto-sim.ui.palette            :refer [color]]
   [auto-sim.ui.story-screen       :as sim-screen]
   [portfolio.reagent-18           :refer-macros [configure-scenes defscene]]
   [reagent.core                   :as r]))

(configure-scenes {:title "Screen of a story"
                   :collection :story})

(def ^:private model
  "A simulation with one event at each date."
  (sim-engine/initial-snapshot
   #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
          :event-registry {:tick (fn [event-return event bucket]
                                   (update event-return
                                           ::sim/future-events
                                           sim-queue/plan
                                           (assoc event ::sim/bucket (inc bucket))))}}
   0
   {}
   [#::sim{:type :tick
           :bucket 0}]))

(def ^:private story
  "A small story over that simulation: a counter, then a row of dots, one per event."
  {:intro {:title {:en "Counting events"
                   :fr "Compter des événements"}
           :text {:en "A **very** small simulation, to see how a story is told."
                  :fr "Une **toute** petite simulation, pour voir comment se raconte un récit."}}
   :scenes [{:id :counter
             :title {:en "A counter"
                     :fr "Un compteur"}
             :text {:en "A **counter** of the events, still at zero."
                    :fr "Un **compteur** des événements, encore à zéro."}
             :reveal #{:counter}
             :focus #{:counter}
             :draws [0 0]}
            {:id :help
             :tutorial? true
             :title {:en "How to use"
                     :fr "Mode d'emploi"}
             :text {:en "The bar plays, pauses and moves in the story."
                    :fr "La barre lance, arrête et déplace le récit."}
             :draws [0 0]}
            {:id :ten
             :title {:en "Ten events"
                     :fr "Dix événements"}
             :text {:en "The simulation runs: **ten** events, ten dots."
                    :fr "La simulation tourne : **dix** événements, dix points."}
             :levels {:expert {:text {:en "Ten events, one per date."
                                      :fr "Dix événements, un par date."}}}
             :reveal #{:dots}
             :focus #{:dots}
             :draws [0 10]}
            {:id :more
             :title {:en "Forty more"
                     :fr "Quarante de plus"}
             :text {:en "Then **forty** more."
                    :fr "Puis **quarante** de plus."}
             :draws [10 50]}]
   :langs [:en :fr]
   :levels [:discovery :school :expert]
   :default-level :discovery})

(def ^:private dic
  {:counter {:en "Counter"
             :fr "Compteur"}
   :dots {:en "Events"
          :fr "Événements"}})

(defn- views
  [{:keys [state shown]}]
  (let [n (::sim/iteration (sim-pilot/current (:pilot @state)) 0)]
    {:counter {:label :counter
               :title :counter
               :content [:p {:style {:font-size "2rem"
                                     :margin 0}}
                         n]}
     :dots {:label :dots
            :title :dots
            :revealed? (:dots shown)
            :content (into [:div {:style {:display "flex"
                                          :flex-wrap "wrap"
                                          :gap "4px"}}]
                           (repeat n
                                   [:span {:style {:width "8px"
                                                   :height "8px"
                                                   :border-radius "50%"
                                                   :background (color :accent)}}]))}}))

(def ^:private storage-key "auto-sim.story-screen-scenes")

(defn- screen
  [_lang]
  (let [run (r/atom 0)]
    (fn [lang] [:div
                [:button {:on-click #(do (local-storage/keep-edn! storage-key {:voice? false})
                                         (swap! run inc))
                          :style {:margin-bottom "1rem"}}
                 "Start again, as a first visit, without the voice"]
                ^{:key @run}
                [sim-screen/story-screen {:story story
                                          :pilot (sim-pilot/start model)
                                          :lang lang
                                          :voice-dir "/no-voice/"
                                          :storage-key storage-key
                                          :dic dic
                                          :view-of {:counter :counter
                                                    :dots :dots}
                                          :columns {:wide [[:counter] [:dots]]
                                                    :medium [[:counter] [:dots]]
                                                    :narrow [[:counter :dots]]}
                                          :views views}]])))

(defscene
 story-screen
 "### A story told over a simulation
Four scenes: a counter, how to use the bar, ten events, forty more. At the first visit, a page before
the story asks for the level and the voice; with no recording, the voice is the browser's. The width of the frame gives the layout."
 [(fn [] [screen :en])])

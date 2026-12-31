(ns auto-sim.ui.modal
  "The panel over a simulation: the iteration shown, and the details of the element selected.

  The client holds what it shows and changes it when it is told; the panel only keeps, while the user types it, a text
  which is no iteration."
  (:require
   [auto-sim.ui.control-bar :as sim-bar]
   [auto-sim.ui.opts        :refer [merge-opts]]
   [auto-sim.ui.palette     :refer [color]]
   [clojure.string          :as str]
   [reagent.core            :as r]))

(def dic
  "The texts of the panel, in French, English and Polish."
  (merge sim-bar/dic
         {:panel {:fr "Détails de la simulation"
                  :en "Details of the simulation"
                  :pl "Szczegóły symulacji"}
          :id {:fr "Identifiant"
               :en "Id"
               :pl "Identyfikator"}
          :input {:fr "Entrées"
                  :en "Input"
                  :pl "Wejścia"}
          :output {:fr "Sorties"
                   :en "Output"
                   :pl "Wyjścia"}}))

(defn iteration-field
  "The field of the number of the iteration shown; `on-iteration` is called with the one typed. A text which is no
  iteration stays in the field, with what is expected. `opts`: `:lang`, `:en` by default, `:id`, the one of the field,
  unique in the page, and `:style`."
  [_opts _iteration _on-iteration]
  (let [refused (r/atom nil)]
    (fn [{:keys [lang]
          :or {lang :en}
          :as opts}
         iteration
         on-iteration]
      [sim-bar/iteration-input
       (assoc (select-keys opts [:id :style])
              :tr #(get-in dic [% lang])
              :refused @refused
              :on-refused #(reset! refused %))
       iteration
       on-iteration])))

(defn simulation-control-panel
  "The panel, folded or not:

  * `:open?`, and `:on-toggle`, called when the user folds or unfolds it;
  * `:iteration`, and `:on-iteration`, called with the one typed;
  * `:selected`, optional, the element selected, a map of its `:id`, and of the ids of its `:input` and `:output`;
  * `:lang`, `:en` by default.

  `opts` are the options of its hiccup element."
  [opts
   {:keys [open? on-toggle iteration on-iteration selected lang]
    :or {lang :en}}]
  (let [tr #(get-in dic [% lang])]
    [:section
     (merge-opts {:aria-label (tr :panel)
                  :lang (name lang)
                  :style {:color (color :text)
                          :background (color :card)
                          :border (str "1px solid " (color :line))
                          :border-radius "10px"
                          :padding "0.6rem 1rem"}}
                 opts)
     [:button {:type "button"
               :aria-expanded (boolean open?)
               :on-click (fn [_] (on-toggle))
               :style {:display "flex"
                       :justify-content "space-between"
                       :gap "0.6rem"
                       :width "100%"
                       :min-height "28px"
                       :padding 0
                       :border "none"
                       :background "none"
                       :color "inherit"
                       :font "inherit"
                       :font-weight 600
                       :cursor "pointer"}}
      (tr :panel)
      [:span {:aria-hidden true}
       (if open? "▴" "▾")]]
     (when open?
       [:<>
        [iteration-field {:lang lang
                          :style {:margin-top "0.6rem"}}
         iteration
         on-iteration]
        (when-let [{:keys [id input output]} selected]
          (into
           [:dl {:style {:display "grid"
                         :grid-template-columns "auto 1fr"
                         :gap "0.3rem 1rem"
                         :margin "0.6rem 0 0"}}]
           (mapcat (fn [[k text]] [[:dt {:style {:color (color :muted)}}
                                    (tr k)]
                                   [:dd {:style {:margin 0}}
                                    text]]))
           [[:id (str id)] [:input (str/join ", " input)] [:output (str/join ", " output)]]))])]))

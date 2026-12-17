(ns auto-sim.demo.montecarlo-ui
  "Screen of the Monte-Carlo demonstrator (#47): one React component, written with reagent.

  It shows the drawing of the points (A), the last ten values (B) and the convergence chart (C), the control bar, the
  slider of the replications, the speed and the three modes of play, and the story synchronized with the simulation.
  The number of replications shown is the shared state: the story follows it, and its pages move it.

  The simulation is piloted by the pure functions of `auto-sim.engine.pilot`; only the timer of the automatic mode
  lives here. Everything is drawn in SVG, styles are inline (CSP compatible).

  The component fills the HTML element of id `demo-montecarlo`; its attribute `data-lang` (`fr` or `en`) chooses
  the language at start."
  (:require
   [auto-sim                 :as-alias sim]
   [auto-sim.demo.montecarlo :as mc]
   [auto-sim.engine.pilot    :as sim-pilot]
   [reagent.core             :as r]
   [reagent.dom.client       :as rdc]))

;; ********************************************************************************
;; Texts and colors
;; ********************************************************************************

(def dic
  {:rewind {:fr "Retour au début"
            :en "Back to start"}
   :back {:fr "Un pas en arrière"
          :en "One step back"}
   :play {:fr "Lecture"
          :en "Play"}
   :pause {:fr "Pause"
           :en "Pause"}
   :step {:fr "Un pas en avant"
          :en "One step forward"}
   :fast-forward {:fr "Aller à la fin"
                  :en "Go to the end"}
   :replications {:fr "Réplications"
                  :en "Replications"}
   :speed {:fr "Vitesse"
           :en "Speed"}
   :mode {:fr "Mode"
          :en "Mode"}
   :fast {:fr "Rapide, sans visuel"
          :en "Fast, no display"}
   :auto {:fr "Automatique"
          :en "Automatic"}
   :step-by-step {:fr "Pas à pas"
                  :en "Step by step"}
   :estimate {:fr "Estimation de π"
              :en "Estimation of π"}
   :last-values {:fr "Les 10 dernières valeurs"
                 :en "The last 10 values"}
   :distance {:fr "distance"
              :en "distance"}
   :previous-page {:fr "← Page précédente"
                   :en "← Previous page"}
   :next-page {:fr "Page suivante →"
               :en "Next page →"}
   :ci {:fr "intervalle de confiance à 95 %"
        :en "95% confidence interval"}
   :true-value {:fr "vraie valeur de π"
                :en "true value of π"}})

(def green "#1a9e55")
(def red "#d43d3d")
(def faded-green "#a9d8bd")
(def faded-red "#ecb3b3")
(def ink "#333")

(def speeds "Replications per second." [1 2 5 10 25 50 100])

;; ********************************************************************************
;; State
;; ********************************************************************************

(defn- n-shown
  "Number of replications shown."
  [pilot]
  (dec (::sim/iteration (sim-pilot/current pilot))))

(defn- go-to
  "Shows `n` replications."
  [state n]
  (swap! state update :pilot sim-pilot/advance-to-iteration (inc (max 0 (min mc/n-max n)))))

(defn- stop-timer!
  [state]
  (some-> (:timer @state)
          js/clearTimeout)
  (swap! state assoc :timer nil :playing? false))

(declare tick!)

(defn- schedule!
  [state]
  (swap! state assoc :timer (js/setTimeout #(tick! state) (/ 1000 (:speed @state)))))

(defn- tick!
  [state]
  (if (sim-pilot/at-end? (:pilot @state))
    (stop-timer! state)
    (do (swap! state update :pilot sim-pilot/step) (schedule! state))))

(defn- play!
  [state]
  (stop-timer! state)
  (if (= :fast (:mode @state))
    (swap! state update :pilot sim-pilot/fast-forward)
    (do (swap! state assoc :playing? true) (schedule! state))))

(defn- pause! [state] (stop-timer! state))

;; ********************************************************************************
;; Views
;; ********************************************************************************

(defn- fmt [x digits] (.toFixed x digits))

(defn- point-color
  "Vivid for the 10 last points, faded for the older ones."
  [in? age]
  (if (< age 10) (if in? green red) (if in? faded-green faded-red)))

(defn- drawing
  "A: the square, the circle and the points."
  [state points]
  (let [n (count points)
        hover (:hover @state)]
    [:svg {:view-box "-1.08 -1.08 2.16 2.16"
           :style {:width "100%"
                   :max-width "420px"
                   :background "#fafafa"}}
     [:g {:transform "scale(1,-1)"}
      [:rect {:x -1
              :y -1
              :width 2
              :height 2
              :fill "none"
              :stroke ink
              :stroke-width 0.008}]
      [:circle {:cx 0
                :cy 0
                :r 1
                :fill "none"
                :stroke ink
                :stroke-width 0.008}]
      (for [i (range n)
            :let [{::mc/keys [x y in?]} (points i)
                  age (- n 1 i)
                  hovered? (= hover i)]]
        ^{:key i}
        [:circle {:cx x
                  :cy y
                  :r (cond
                       hovered? 0.05
                       (zero? age) 0.04
                       (< age 10) 0.025
                       :else 0.015)
                  :fill (point-color in? age)
                  :stroke (when (or hovered? (zero? age)) ink)
                  :stroke-width 0.012
                  :style {:cursor "pointer"}
                  :on-mouse-enter #(swap! state assoc :hover i)
                  :on-mouse-leave #(swap! state assoc :hover nil)}])]]))

(defn- last-values
  "B: the 10 last values, hover linked with the drawing."
  [state points estimates tr]
  (let [n (count points)
        hover (:hover @state)]
    [:div
     [:h4 {:style {:margin "0.3em 0"}}
      (tr :last-values)]
     [:table {:style {:border-collapse "collapse"
                      :font-family "monospace"
                      :font-size "0.85em"}}
      [:tbody
       (for [i (range (dec n) (max -1 (- n 11)) -1)
             :let [{::mc/keys [x y distance in?]} (points i)]]
         ^{:key i}
         [:tr {:style {:background (when (= hover i) "#eee")
                       :cursor "pointer"}
               :on-mouse-enter #(swap! state assoc :hover i)
               :on-mouse-leave #(swap! state assoc :hover nil)}
          [:td {:style {:padding "0 0.5em"}}
           (str "#" (inc i))]
          [:td {:style {:padding "0 0.5em"
                        :color (if in? green red)}}
           "●"]
          [:td {:style {:padding "0 0.5em"}}
           (str "(" (fmt x 3) ", " (fmt y 3) ")")]
          [:td {:style {:padding "0 0.5em"}}
           (str (tr :distance) " " (fmt distance 3))]
          [:td {:style {:padding "0 0.5em"}}
           (str "π ≈ " (fmt (:mean (estimates i)) 4))]])]]]))

(defn- convergence-chart
  "C: the estimation after each replication, its confidence interval and the true value of π."
  [estimates tr]
  (let [w 460
        h 220
        pad 34
        y-min 2.4
        y-max 4.2
        n (max 10 (count estimates))
        sx #(+ pad (* (- w pad 8) (/ % n)))
        sy #(let [v (max y-min (min y-max %))]
              (- h pad (* (- h pad 8) (/ (- v y-min) (- y-max y-min)))))
        pts (map-indexed (fn [i e] [(sx (inc i)) (:mean e)]) estimates)
        band (filter (comp :ci second) (map-indexed (fn [i e] [(sx (inc i)) e]) estimates))
        poly (fn [ps] (apply str (interpose " " (map (fn [[x y]] (str x "," y)) ps))))]
    [:svg {:view-box (str "0 0 " w " " h)
           :style {:width "100%"
                   :max-width "520px"}}
     (when (seq band)
       [:polygon {:points (poly (concat (map (fn [[x e]] [x (sy (second (:ci e)))]) band)
                                        (reverse (map (fn [[x e]] [x (sy (first (:ci e)))]) band))))
                  :fill "#ddd"}
        [:title (tr :ci)]])
     [:line {:x1 pad
             :x2 (- w 8)
             :y1 (sy js/Math.PI)
             :y2 (sy js/Math.PI)
             :stroke ink
             :stroke-dasharray "4 3"}
      [:title (tr :true-value)]]
     [:polyline {:points (poly (map (fn [[x v]] [x (sy v)]) pts))
                 :fill "none"
                 :stroke "#2a6fdb"
                 :stroke-width 1.5}]
     [:line {:x1 pad
             :x2 pad
             :y1 8
             :y2 (- h pad)
             :stroke ink}]
     [:line {:x1 pad
             :x2 (- w 8)
             :y1 (- h pad)
             :y2 (- h pad)
             :stroke ink}]
     (for [v [2.5 3 3.5 4]]
       ^{:key v}
       [:text {:x (- pad 4)
               :y (+ 4 (sy v))
               :text-anchor "end"
               :font-size 10}
        (str v)])
     [:text {:x (- w 8)
             :y (- h 10)
             :text-anchor "end"
             :font-size 10}
      (str (tr :replications) " : " (count estimates))]]))

(def icons
  "Small inline SVG paths, in a 16x16 box."
  {:rewind "M3 3h2v10H3zM13 3v10L6 8z"
   :back "M12 3v10L5 8zM4 3h0z"
   :play "M4 3l9 5-9 5z"
   :pause "M4 3h3v10H4zM9 3h3v10H9z"
   :step "M4 3v10l7-5zM12 3h0z"
   :fast-forward "M3 3v10l7-5zM11 3h2v10h-2z"})

(defn- button
  [k tr disabled? on-click]
  [:button {:title (tr k)
            :aria-label (tr k)
            :disabled disabled?
            :on-click on-click
            :style {:margin "0 0.15em"
                    :padding "0.3em 0.5em"
                    :cursor (if disabled? "default" "pointer")
                    :opacity (if disabled? 0.4 1)}}
   [:svg {:view-box "0 0 16 16"
          :width 16
          :height 16}
    [:path {:d (icons k)
            :fill ink}]]])

(defn- control-bar
  [state tr]
  (let [{:keys [pilot playing? mode speed]} @state
        n (n-shown pilot)
        at-start? (zero? n)
        at-end? (>= n mc/n-max)]
    [:div {:style {:display "flex"
                   :flex-wrap "wrap"
                   :align-items "center"
                   :gap "0.6em"
                   :margin "0.5em 0"}}
     [:div
      [button :rewind tr at-start? #(do (pause! state) (go-to state 0))]
      [button :back tr at-start? #(do (pause! state) (go-to state (dec n)))]
      (if playing?
        [button :pause tr false #(pause! state)]
        [button :play tr at-end? #(play! state)])
      [button :step tr at-end? #(do (pause! state) (go-to state (inc n)))]
      [button :fast-forward tr at-end? #(do (pause! state) (go-to state mc/n-max))]]
     [:label {:style {:flex "1 1 200px"}}
      (str (tr :replications) " : " n)
      [:input {:type "range"
               :min 0
               :max mc/n-max
               :value n
               :style {:width "100%"}
               :on-change #(do (pause! state) (go-to state (js/parseInt (.. % -target -value))))}]]
     [:label
      (tr :speed)
      " "
      [:select {:value speed
                :on-change #(swap! state assoc :speed (js/parseInt (.. % -target -value)))}
       (for [s speeds]
         ^{:key s}
         [:option {:value s}
          (str s " /s")])]]
     [:label
      (tr :mode)
      " "
      [:select {:value (name mode)
                :on-change #(do (pause! state)
                                (swap! state assoc :mode (keyword (.. % -target -value))))}
       (for [m [:fast :auto :step-by-step]]
         ^{:key m}
         [:option {:value (name m)}
          (tr m)])]]]))

(defn- story-box
  "The story, synchronized with the number of replications shown; its pages move it."
  [state lang tr]
  (let [n (n-shown (:pilot @state))
        i (mc/slice-index n)
        {:keys [title text]} (mc/story i)]
    [:div {:style {:border "1px solid #ccc"
                   :border-radius "6px"
                   :padding "0.8em"
                   :background "#fcfcfc"}}
     [:h3 {:style {:margin-top 0}}
      (str (inc i) ". " (title lang))]
     [:p {:style {:line-height 1.5}}
      (text lang)]
     [:div {:style {:display "flex"
                    :justify-content "space-between"}}
      [:button {:disabled (zero? i)
                :on-click #(do (pause! state) (go-to state (:from (mc/story (dec i)))))}
       (tr :previous-page)]
      [:button {:disabled (= i (dec (count mc/story)))
                :on-click #(do (pause! state) (go-to state (:from (mc/story (inc i)))))}
       (tr :next-page)]]]))

(defn montecarlo
  "The demonstrator. At start, the story plays by itself, slowly."
  [lang]
  (let [state (r/atom {:pilot (sim-pilot/start (mc/model))
                       :lang (if (#{"en" :en} lang) :en :fr)
                       :mode :auto
                       :speed 2
                       :playing? false})]
    (r/create-class
     {:display-name "montecarlo"
      :component-did-mount #(play! state)
      :component-will-unmount #(stop-timer! state)
      :reagent-render (fn [_]
                        (let [{:keys [pilot lang mode]} @state
                              tr #(get-in dic [% lang])
                              points (mc/points (sim-pilot/current pilot))
                              estimates (mc/estimates points)
                              hide? (and (= mode :fast) (:playing? @state))]
                          [:div {:style {:font-family "sans-serif"
                                         :color ink}}
                           [:div {:style {:text-align "right"}}
                            (for [l [:fr :en]]
                              ^{:key l}
                              [:button {:disabled (= l lang)
                                        :on-click #(swap! state assoc :lang l)}
                               (name l)])]
                           [control-bar state tr]
                           [:div {:style {:display "flex"
                                          :flex-wrap "wrap"
                                          :gap "1em"}}
                            [:div {:style {:flex "2 1 480px"}}
                             (when-not hide?
                               [:div {:style {:display "flex"
                                              :flex-wrap "wrap"
                                              :gap "1em"}}
                                [:div {:style {:flex "1 1 300px"}}
                                 [drawing state points]]
                                [:div {:style {:flex "1 1 300px"}}
                                 [:h4 {:style {:margin "0.3em 0"}}
                                  (str (tr :estimate)
                                       " : "
                                       (if-let [e (peek estimates)]
                                         (fmt (:mean e) 4)
                                         "—"))]
                                 [last-values state points estimates tr]]])
                             (when-not hide? [convergence-chart estimates tr])]
                            [:div {:style {:flex "1 1 260px"}}
                             [story-box state lang tr]]]]))})))

(defn ^:export init
  "Fills the element of id `demo-montecarlo` with the demonstrator."
  []
  (when-let [el (js/document.getElementById "demo-montecarlo")]
    (rdc/render (rdc/create-root el) [montecarlo (.. el -dataset -lang)])))

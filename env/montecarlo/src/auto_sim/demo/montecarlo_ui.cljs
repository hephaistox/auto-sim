(ns auto-sim.demo.montecarlo-ui
  "Screen of the Monte-Carlo demonstrator (#47): the screen of a story (`auto-sim.ui.story-screen`), which tells its story
  (`auto-sim.demo.montecarlo-scene/story`) over its simulation (`auto-sim.demo.montecarlo`), with the views of its own:
  the drawing of the points, the counter of green and red points with the estimation of π they give, and the table of
  the last draws. The convergence chart is the generic one.

  The element of the page gives the language (`data-lang`), the address may give the scene, the level of reading and no
  voice, see `auto-sim.ui.story-screen`. The voice is recorded by `bb voice` and served with the demonstrator.

  Numbers sit in boxes of fixed width: nothing moves when a number changes. Everything is drawn in SVG, and in a canvas
  for the half million of old points, styles are inline (CSP compatible)."
  (:require
   [auto-opti.tb-var                 :as opt-tb-var]
   [auto-sim.demo.montecarlo         :as mc]
   [auto-sim.demo.montecarlo-scene   :as mcs]
   [auto-sim.engine.pilot            :as sim-pilot]
   [auto-sim.indicators              :as sim-indicators]
   [auto-sim.ui.convergence-chart    :refer [convergence-chart]]
   [auto-sim.ui.palette              :refer [color]]
   [auto-sim.ui.story-screen         :as sim-screen]
   [auto-sim.ui.story-screen.browser :as sim-browser]
   [auto-sim.ui.story-views          :as sim-views]
   [reagent.core                     :as r]
   [reagent.dom.client               :as rdc]))

(def dic
  "The texts of the views, in French, English and Polish."
  {:to-center {:fr "distance au centre"
               :en "distance to the center"
               :pl "odległość od środka"}
   :draw-one {:fr "Tirage"
              :en "Draw"
              :pl "Losowanie"}
   :side {:fr "côté 2"
          :en "side 2"
          :pl "bok 2"}
   :radius {:fr "rayon 1"
            :en "radius 1"
            :pl "promień 1"}
   :area {:fr "surface"
          :en "area"
          :pl "pole"}
   :drawing-title {:fr "Le dessin"
                   :en "The drawing"
                   :pl "Rysunek"}
   :counter-title {:fr "L'estimation de π"
                   :en "The estimation of π"
                   :pl "Oszacowanie π"}
   :green {:fr "verts"
           :en "green"
           :pl "zielone"}
   :red {:fr "rouges"
         :en "red"
         :pl "czerwone"}
   :gap {:fr "écart à π"
         :en "gap to π"
         :pl "różnica od π"}
   :last-draws {:fr "Les derniers tirages"
                :en "The last draws"
                :pl "Ostatnie losowania"}
   :distance {:fr "distance"
              :en "distance"
              :pl "odległość"}
   :formula {:fr "π = surface du cercle ≈ surface du carré × part des verts"
             :en "π = area of the circle ≈ area of the square × share of green"
             :pl "π = pole koła ≈ pole kwadratu × część zielonych"}
   :estimate {:fr "estimation de π"
              :en "estimation of π"
              :pl "oszacowanie π"}
   :chart {:fr "Estimation de π après chaque tirage"
           :en "Estimation of π after each draw"
           :pl "Oszacowanie π po każdym losowaniu"}
   :drawing-label
   {:fr
    "Le carré de côté 2, le cercle de rayon 1 inscrit et les fléchettes tirées : vertes dans le cercle, rouges dehors"
    :en
    "The square of side 2, the inscribed circle of radius 1 and the darts thrown: green inside the circle, red outside"
    :pl
    "Kwadrat o boku 2, wpisane koło o promieniu 1 i rzucone rzutki: zielone w kole, czerwone poza nim"}
   :chart-label
   {:fr
    "Courbe de l'estimation de π selon le nombre de tirages, avec son intervalle de confiance et la vraie valeur de π"
    :en
    "Curve of the estimation of π by the number of draws, with its confidence interval and the true value of π"
    :pl "Krzywa oszacowania π według liczby losowań, z przedziałem ufności i prawdziwą wartością π"}
   :total {:fr "total"
           :en "total"
           :pl "razem"}
   :target {:fr "La cible"
            :en "The target"
            :pl "Cel"}
   :estimate-title {:fr "Notre estimation"
                    :en "Our estimation"
                    :pl "Nasze oszacowanie"}
   :voice-credit
   {:fr
    "Voix de synthèse Piper : SIWIS (CC BY 4.0) en français, LJ Speech (domaine public) en anglais, MC Speech (CC0) en polonais."
    :en
    "Voice synthesized by Piper: SIWIS (CC BY 4.0) in French, LJ Speech (public domain) in English, MC Speech (CC0) in Polish."
    :pl
    "Synteza głosu Piper: SIWIS (CC BY 4.0) po francusku, LJ Speech (domena publiczna) po angielsku, MC Speech (CC0) po polsku."}
   :ci {:fr "intervalle de confiance à 95 %"
        :en "95% confidence interval"
        :pl "95-procentowy przedział ufności"}
   :true-value {:fr "vraie valeur de π"
                :en "true value of π"
                :pl "prawdziwa wartość π"}
   :draw-shown {:fr "Tirage détaillé"
                :en "Draw detailed"
                :pl "Wybrane losowanie"}
   :green-one {:fr "vert"
               :en "green"
               :pl "zielony"}
   :red-one {:fr "rouge"
             :en "red"
             :pl "czerwony"}
   :draw-details {:fr "Détails du tirage"
                  :en "Details of the draw"
                  :pl "Szczegóły losowania"}
   :how {:fr "D'où vient cette estimation ?"
         :en "Where does this estimation come from?"
         :pl "Skąd bierze się to oszacowanie?"}})

(defn- draws-of
  "What the views read in the indicators of `snapshot`: the points drawn, their number `:n` and `:darts`, see [[point-at]],
  and the green ones, `:n` and `:at`, the number of green points among the `i`+1 first ones."
  [snapshot]
  (let [n (mc/nb-darts snapshot)]
    {:points {:n n
              :darts (sim-indicators/value snapshot ::mc/darts)}
     :greens {:n n
              :at (partial opt-tb-var/get-measure (sim-indicators/value snapshot ::mc/greens))}}))

(defn- point-at
  "The point number `i`, from 0."
  [{:keys [darts]} i]
  (opt-tb-var/get-measure darts i))

(defn- count-at
  "The green and red points among the `i`+1 first ones."
  [greens i]
  (let [g ((:at greens) i)]
    {:green g
     :red (- (inc i) g)}))

(defn- estimate-at
  "The estimation of π with the `i`+1 first points."
  [greens i]
  (mc/estimate ((:at greens) i) (inc i)))

(def ^:private digits
  "Numbers in figures of equal width, so a number changing does not move what is around it."
  {:font-variant-numeric "tabular-nums"})

(defn- tr-distance [lang] (get-in dic [:to-center lang]))

(defn- tr-tirage [lang] (get-in dic [:draw-one lang]))

;; ********************************************************************************
;; Views
;; ********************************************************************************

(defn- on-escape
  "Calls `f` when the visitor presses Escape: what a pointer or the focus shows over a view can be sent away without
  moving."
  [f]
  (let [listener #(when (= "Escape" (.-key %)) (f))]
    (r/create-class {:display-name "on-escape"
                     :component-did-mount #(js/window.addEventListener "keydown" listener)
                     :component-will-unmount #(js/window.removeEventListener "keydown" listener)
                     :reagent-render (fn [_] nil)})))

(defn- old-points
  "The faded points, all but the 10 last ones, drawn on a canvas under the drawing, with the square and the circle
  colored under them: a new point draws only itself, so half a million points stay smooth. Everything is drawn again
  only when points go away or the square or the circle appears."
  [_points _n-old _square? _circle?]
  (let [canvas (atom nil)
        drawn (atom nil)
        size 1000
        px (fn [v] (* size (/ (+ v 1.06) 2.12)))
        py (fn [v] (* size (/ (- 1.06 v) 2.12)))
        paint! (fn [points n-old square? circle?]
                 (when-let [c @canvas]
                   (let [ctx (.getContext c "2d")
                         {:keys [k bg]} @drawn
                         green (sim-browser/css-color c :faded-green)
                         red (sim-browser/css-color c :faded-red)
                         soft (sim-browser/css-color c :soft)
                         ;; The page may change its colors, from light to dark
                         bg-now [square? circle? green red soft]
                         from (if (and (= bg bg-now) k (<= k n-old)) k 0)
                         r 3]
                     (when (zero? from)
                       (.clearRect ctx 0 0 size size)
                       (when square?
                         (set! (.-fillStyle ctx) soft)
                         (.fillRect ctx (px -1) (py 1) (- (px 1) (px -1)) (- (py -1) (py 1))))
                       (when circle?
                         (set! (.-fillStyle ctx) "rgba(46, 125, 50, 0.06)")
                         (.beginPath ctx)
                         (.arc ctx (px 0) (py 0) (- (px 1) (px 0)) 0 (* 2 js/Math.PI))
                         (.fill ctx)))
                     (loop [i from]
                       (when (< i n-old)
                         (let [{::mc/keys [x y in?]} (point-at points i)]
                           (set! (.-fillStyle ctx) (if in? green red))
                           (.fillRect ctx (- (px x) r) (- (py y) r) (* 2 r) (* 2 r)))
                         (recur (inc i))))
                     (reset! drawn {:k n-old
                                    :bg bg-now}))))
        paint-args! (fn [this]
                      (let [[_ points n-old square? circle?] (r/argv this)]
                        (paint! points n-old square? circle?)))]
    (r/create-class {:display-name "old-points"
                     :component-did-mount paint-args!
                     :component-did-update paint-args!
                     :reagent-render (fn [_ _ _ _] [:canvas {:ref #(reset! canvas %)
                                                             :width size
                                                             :height size
                                                             :style {:position "absolute"
                                                                     :inset 0
                                                                     :width "100%"
                                                                     :height "100%"
                                                                     :pointer-events "none"}}])})))

(defn- nearest
  "The number of the point of `points` nearest to (`px`, `py`) within `radius`: looked for among all the points when
  they are few, among the 10 last ones else; nil when none."
  [points px py radius]
  (let [n (:n points)]
    (loop [i (if (<= n 20000) 0 (max 0 (- n 10)))
           best nil
           best-d (* radius radius)]
      (if (< i n)
        (let [{::mc/keys [x y]} (point-at points i)
              d (+ (* (- x px) (- x px)) (* (- y py) (- y py)))]
          (if (<= d best-d) (recur (inc i) i d) (recur (inc i) best best-d)))
        best))))

(defn- rope
  "π told with a rope, at the level of discovery: a rope of length π winds into a perfect circle 1 wide, when `read?`
  turns true, as the scene is read. The rope and the circle are drawn by dashes of their exact length, the one of the
  circle a hair longer, so that it closes. Animated by `element.animate`, not by a `<style>` of keyframes, that the
  policy of the landing forbids (`style-src 'self'`); it is started once, a new rendering does not start it again. The
  circle is there at once when the visitor asked for less motion."
  [_read?]
  (let [d 0.6
        c (* js/Math.PI d)
        cy -0.25
        circle (atom nil)
        line (atom nil)
        started? (atom false)
        animate (fn [el from to]
                  (.animate el
                            (clj->js [{:strokeDashoffset from} {:strokeDashoffset to}])
                            #js {:duration (if (sim-browser/reduced-motion?) 0 4000)
                                 :easing "ease-in-out"
                                 :fill "forwards"}))
        start! (fn [read?]
                 (when (and read? (not @started?) @circle @line)
                   (reset! started? true)
                   (animate @circle c 0)
                   (animate @line 0 (- c))))
        label (fn [x y text color] [:text {:x x
                                           :y y
                                           :text-anchor "middle"
                                           :font-size 0.13
                                           :font-weight 700
                                           :fill color}
                                    text])]
    (r/create-class
     {:display-name "rope"
      :component-did-mount (fn [this] (start! (second (r/argv this))))
      :component-did-update (fn [this] (start! (second (r/argv this))))
      :reagent-render (fn [_read?] [:g
                                    [:line {:x1 (- (/ d 2))
                                            :y1 cy
                                            :x2 (/ d 2)
                                            :y2 cy
                                            :stroke (color :muted)
                                            :stroke-width 0.012
                                            :stroke-dasharray "0.03 0.03"}]
                                    (label 0 (- cy 0.05) "1" (color :muted))
                                    [:circle {:cx 0
                                              :cy cy
                                              :r (/ d 2)
                                              :fill "none"
                                              :stroke (color :accent)
                                              :stroke-width 0.03
                                              :stroke-linecap "round"
                                              :stroke-dasharray (str (+ c 0.01) " " c)
                                              :stroke-dashoffset c
                                              :transform (str "rotate(90 0 " cy ")")
                                              :data-mc-rope true
                                              :ref #(reset! circle %)}]
                                    [:line {:x1 (- (/ c 2))
                                            :y1 0.55
                                            :x2 (/ c 2)
                                            :y2 0.55
                                            :stroke (color :accent)
                                            :stroke-width 0.03
                                            :stroke-linecap "round"
                                            :stroke-dasharray (str c " " c)
                                            :ref #(reset! line %)}]
                                    (label 0 0.78 "π ≈ 3,14" (color :accent))])})))

(defn- distance-told
  "Where a draw fell, from its center, and on which side of the circle."
  [lang {::mc/keys [distance in?]}]
  (str (tr-distance lang) " : " (sim-browser/fmt lang distance 3) (if in? " < 1" " ≥ 1")))

(defn- draw-cursor
  "The point detailed on the drawing, chosen by the keyboard: a slider over the `points`, told in words by a screen
  reader, shown once it has the focus."
  [_state _lang _points]
  (let [focus? (r/atom false)]
    (fn [state lang points]
      (let [n (:n points)
            tr #(get-in dic [% lang])
            shown (min n (inc (or (:hover @state) (dec n))))
            {::mc/keys [in?]
             :as point}
            (point-at points (dec shown))]
        (when (pos? n)
          [:label {:style {:position "absolute"
                           :left "4%"
                           :right "4%"
                           :bottom "2%"
                           :display "flex"
                           :align-items "center"
                           :gap "0.6rem"
                           :padding "0.3rem 0.6rem"
                           :border (str "1px solid " (color :control-line))
                           :border-radius "8px"
                           :background (color :card)
                           :color (color :text)
                           :opacity (if @focus? 1 0)
                           :pointer-events (if @focus? "auto" "none")}}
           [:span (tr :draw-shown)]
           [:input {:type "range"
                    :min 1
                    :max n
                    :value shown
                    :aria-valuetext (str (tr-tirage lang)
                                         " " shown
                                         ", " (tr (if in? :green-one :red-one))
                                         ", " (distance-told lang point))
                    :on-focus (fn [_] (reset! focus? true) (swap! state assoc :hover (dec shown)))
                    :on-blur (fn [_] (reset! focus? false) (swap! state assoc :hover nil))
                    :on-change #(swap! state assoc :hover (dec (js/parseInt (.. % -target -value))))
                    :style {:flex "1 1 0"
                            :min-width 0
                            :min-height "24px"
                            :accent-color (color :accent)}}]])))))

(defn- drawing
  "The square, the circle and the points: the 10 last ones vivid, the last one circled, the older ones faded. The scene
  presenting the square, then the circle, draws it in the accent color with its measures."
  [state lang points revealed scene-id]
  (let [points (cond-> points
                 (not (:points revealed)) (assoc :n 0))
        n (:n points)
        hover (:hover @state)
        n-old (max 0 (- n 10))
        ;; Its color alone changes for who asks for less motion: a line getting thicker moves
        stroke-change
        (if (sim-browser/reduced-motion?) "stroke 0.6s" "stroke 0.6s, stroke-width 0.6s")]
    [:div {:style {:position "relative"}}
     [old-points points n-old (boolean (:square revealed)) (boolean (:circle revealed))]
     [:svg {:view-box "-1.06 -1.06 2.12 2.12"
            :role "img"
            :aria-label (get-in dic [:drawing-label lang])
            :style {:width "100%"
                    :display "block"
                    :position "relative"}
            :on-mouse-move
            (fn [e]
              (let [box (.getBoundingClientRect (.-currentTarget e))
                    x (- (* 2.12 (/ (- (.-clientX e) (.-left box)) (.-width box))) 1.06)
                    y (- 1.06 (* 2.12 (/ (- (.-clientY e) (.-top box)) (.-height box))))
                    i (nearest points x y 0.04)]
                (when (not= i (:hover @state)) (swap! state assoc :hover i))))
            :on-mouse-leave #(swap! state assoc :hover nil)}
      (when-not (:square revealed)
        (if (= :discovery (:level @state))
          [rope (let [{:keys [phase playing?]} @state] (and playing? (= :read phase)))]
          [:text {:x 0
                  :y 0.12
                  :text-anchor "middle"
                  :font-size 0.42
                  :font-weight 700
                  :fill (color :muted)}
           "π = ?"]))
      [:g {:transform "scale(1,-1)"
           :style {:opacity (if (:square revealed) 1 0)
                   :transition "opacity 1s"}}
       [:rect {:x -1
               :y -1
               :width 2
               :height 2
               :fill "none"
               :stroke (color (if (= scene-id :square) :accent :text))
               :stroke-width (if (= scene-id :square) 0.03 0.01)
               :style {:transition stroke-change}}]
       (when (:circle revealed)
         [:circle {:cx 0
                   :cy 0
                   :r 1
                   :fill "none"
                   :stroke (color (if (= scene-id :circle) :accent :text))
                   :stroke-width (if (= scene-id :circle) 0.03 0.01)
                   :style {:transition stroke-change}}])
       (when (= scene-id :circle)
         [:line {:x1 0
                 :y1 0
                 :x2 1
                 :y2 0
                 :stroke (color :accent)
                 :stroke-width 0.02}])
       (for [i (range n-old n)
             :let [{::mc/keys [x y in?]} (point-at points i)
                   last? (= i (dec n))]]
         ^{:key i}
         [:circle {:cx x
                   :cy y
                   :r (if last? 0.045 0.03)
                   :fill (color (if in? :green :red))
                   :stroke (when last? (color :text))
                   :stroke-width 0.014
                   :style {:cursor "pointer"}}])
       (when-let [{::mc/keys [x y in?]} (and hover (< hover n) (point-at points hover))]
         [:circle {:cx x
                   :cy y
                   :r 0.06
                   :fill (color (if in? :green :red))
                   :stroke (color :accent)
                   :stroke-width 0.02
                   :style {:pointer-events "none"}}])]
      (let [label (fn [x y size text] [:text {:x x
                                              :y y
                                              :text-anchor "middle"
                                              :font-size size
                                              :font-weight 700
                                              :fill (color :accent)}
                                       text])]
        (case scene-id
          :square [:g
                   (label 0 0.94 0.09 (get-in dic [:side lang]))
                   (label 0 0.05 0.16 (str (get-in dic [:area lang]) " 4"))]
          :circle [:g
                   (label 0.5 -0.05 0.09 (get-in dic [:radius lang]))
                   (label 0 0.3 0.16 (str (get-in dic [:area lang]) " π"))]
          nil))]
     (when-let [{::mc/keys [x y in?]} (and hover (< hover n) (point-at points hover))]
       [:div {:style (merge digits
                            {:position "absolute"
                             :left (str (* 100 (/ (+ x 1.06) 2.12)) "%")
                             :top (str (* 100 (/ (- 1.06 y) 2.12)) "%")
                             :transform (str "translate("
                                             (if (> x 0.2) "calc(-100% - 14px)" "14px")
                                             ", "
                                             (if (> y 0.6) "10px" "calc(-100% - 10px)")
                                             ")")
                             :pointer-events "none"
                             :white-space "nowrap"
                             :background (color :card)
                             :border (str "1px solid " (color :line))
                             :border-left (str "4px solid " (color (if in? :green :red)))
                             :border-radius "8px"
                             :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                             :padding "0.5rem 0.75rem"
                             :font-size "1rem"
                             :line-height 1.5
                             :color (color :text)})}
        [:div {:style {:font-weight 700}}
         (str (tr-tirage lang) " " (inc hover))]
        [:div (str "x = " (sim-browser/fmt lang x 3) "   y = " (sim-browser/fmt lang y 3))]
        [:div {:style {:color (color (if in? :green :red))}}
         (distance-told lang (point-at points hover))]])
     [draw-cursor state lang points]
     [on-escape #(swap! state assoc :hover nil :row-top nil)]]))

(defn- counter
  "The estimation of π given by the green and red points counted in the totals of the table, on the right under them,
  beside π, the target; the estimation hovered, or
  pressed, tells its formula: the area of the circle is about the area of the square times the share of green points."
  [_lang _tr _greens]
  (let [formula? (r/atom false)]
    (fn [lang tr greens]
      (let [n (:n greens)
            green (if (pos? n) ((:at greens) (dec n)) 0)
            mean (when (pos? n) (:mean (mc/estimate green n)))]
        [:div
         [:div {:style {:padding "0.8rem"
                        :border-radius "8px"
                        :background (color :accent-soft)
                        :color (color :text)}}
          [:div {:style {:font-size "1.5rem"
                         :font-weight 800
                         :color (color :text)
                         :text-align "center"}}
           "π"]
          (let [heading (fn [text] [:h3 {:style {:margin 0
                                                 :font-size "0.8rem"
                                                 :font-weight 700
                                                 :letter-spacing "0.05em"
                                                 :text-transform "uppercase"
                                                 :color (color :muted)}}
                                    text])
                side {:flex "1 1 13rem"
                      :text-align "center"
                      :padding "0.5rem"
                      :border-radius "8px"
                      :min-width 0}]
            [:div {:style {:display "flex"
                           :flex-direction "row-reverse"
                           :align-items "stretch"
                           :flex-wrap "wrap-reverse"
                           :gap "0.8rem"
                           :margin-top "0.4rem"}}
             [:div {:style (merge side {:position "relative"})
                    :on-mouse-enter #(reset! formula? true)
                    :on-mouse-leave #(reset! formula? false)}
              [heading (tr :estimate-title)]
              (when (and @formula? mean)
                [:div {:style (merge digits
                                     {:position "absolute"
                                      :top "100%"
                                      :right 0
                                      :z-index 2
                                      :margin-top "0.3rem"
                                      :white-space "normal"
                                      :width "max-content"
                                      :max-width "22rem"
                                      :text-align "left"
                                      :background (color :card)
                                      :border (str "1px solid " (color :line))
                                      :border-left (str "4px solid " (color :accent))
                                      :border-radius "8px"
                                      :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                                      :padding "0.5rem 0.75rem"
                                      :font-size "0.95rem"
                                      :line-height 1.5
                                      :color (color :text)})}
                 [:div (tr :formula)]
                 [:div {:style {:font-weight 700}}
                  "= 4 × " [:span {:style {:color (color :green)}}
                            green]
                  " / " n
                  " = " [:span {:style {:color (color :accent)}}
                         (sim-browser/fmt lang mean 4)]]])
              [:button {:type "button"
                        :aria-expanded (boolean (and @formula? mean))
                        :title (tr :how)
                        ;; The mouse opens it before the click
                        :on-click #(reset! formula? (not (and @formula? (zero? (.-detail %)))))
                        :on-blur #(reset! formula? false)
                        :style (merge digits
                                      {:padding 0
                                       :border "none"
                                       :background "none"
                                       :font-family "inherit"
                                       :font-size "clamp(1.8rem, 6.5vw, 2.8rem)"
                                       :font-weight 800
                                       :line-height 1.1
                                       :color (color :accent)
                                       :cursor "help"})}
               (if mean (sim-browser/fmt lang mean 5) "—")]
              [on-escape #(reset! formula? false)]]
             [:div {:style (merge side
                                  {:background (color :card)
                                   :border (str "1px solid " (color :line))
                                   :display "flex"
                                   :flex-direction "column"
                                   :justify-content "space-between"})}
              [heading (str "◎ " (tr :target))]
              [:div {:style (merge digits
                                   {:font-size "clamp(1.8rem, 6.5vw, 2.8rem)"
                                    :font-weight 800
                                    :line-height 1.1
                                    :color (color :text)})}
               (str (sim-browser/fmt lang 3.14159 5) "…")]]])
          [:div {:style (merge digits
                               {:font-size "0.95rem"
                                :color (color :muted)
                                :text-align "center"
                                :margin-top "0.2rem"})}
           (str (tr :gap)
                " : "
                (if mean (sim-browser/fmt lang (abs (- mean js/Math.PI)) 5) "—"))]]]))))

(defn- draw-told
  "The draw `k` told in words, under its row at `top`: where it fell, why it is green or red, and the estimation of
  π it gives with the draws before it; in darts and a round at the level of discovery."
  [lang level top {::mc/keys [distance in?]} {:keys [green]} {:keys [mean]} k]
  (let [darts? (= level :discovery)
        c (color (if in? :green :red))
        strong (fn [text] [:strong {:style {:color c}}
                           text])
        d (sim-browser/fmt lang distance 3)
        {:keys [title at inside outside where so-far]}
        (case lang
          :fr {:title (if darts? "Fléchette n° " "Tirage n° ")
               :at (str "À " d " du centre, ")
               :inside "moins de 1"
               :outside "1 ou plus"
               :where (str (if in? "dans le " "hors du ")
                           (if darts? "rond" "cercle")
                           (if in? ", vert." ", rouge."))
               :so-far (str green " vert" (when (> green 1) "s") " sur " k " jusque-là")}
          :pl {:title (if darts? "Rzutka nr " "Losowanie nr ")
               :at (str "W odległości " d " od środka, ")
               :inside "mniej niż 1"
               :outside "1 lub więcej"
               :where (str (if in? "w kole, " "poza kołem, ")
                           (cond
                             darts? (if in? "zielona." "czerwona.")
                             in? "zielony."
                             :else "czerwony."))
               :so-far (str "Zielone do tej pory: " green " z " k)}
          {:title (if darts? "Dart " "Draw ")
           :at (str "At " d " from the center, ")
           :inside "less than 1"
           :outside "1 or more"
           :where (str (if in? "in the " "out of the ")
                       (if darts? "round" "circle")
                       (if in? ", green." ", red."))
           :so-far (str green " green out of " k " so far")})]
    [:div {:style (merge digits
                         {:position "absolute"
                          :top top
                          :left "8%"
                          :right "8%"
                          :z-index 2
                          :pointer-events "none"
                          :background (color :card)
                          :border (str "1px solid " (color :line))
                          :border-left (str "4px solid " c)
                          :border-radius "8px"
                          :box-shadow "0 4px 14px rgba(44, 62, 80, 0.18)"
                          :padding "0.5rem 0.75rem"
                          :font-size "0.95rem"
                          :line-height 1.5
                          :color (color :text)})}
     [:div {:style {:font-weight 700}}
      (str title k)]
     [:div at (strong (if in? inside outside)) (if (= :fr lang) " : " ": ") where]
     [:div {:style {:color (color :muted)}}
      (str so-far
           (if (= :fr lang) " : " ": ")
           "π ≈ 4 × " green
           " / " k
           " = " (sim-browser/fmt lang mean 4))]]))

(def ^:private sticky-room
  "Room kept around a draw reached by the keyboard: the text of the story, which stays on top of the screen, and the bar
  at its bottom must not hide it."
  "20rem 0 9rem")

(defn- last-draws
  "The 10 last draws, newest first, hover linked with the drawing; a row hovered, or its number reached by the keyboard,
  tells its draw in words.

  On a 320 px phone, the gaps between columns and the totals shrink, so that numbers of 6 digits stay in the frame."
  [state lang tr points greens rows]
  (let [n (:n points)
        {:keys [hover row-top level]} @state
        tell! (fn [i row]
                (swap! state assoc :hover i :row-top (+ (.-offsetTop row) (.-offsetHeight row))))
        hush! (fn [& _] (swap! state assoc :hover nil :row-top nil))
        ;; Higher on a phone: two draws are never touched together, even half under the buttons of the story (WCAG 2.5.8)
        padding (str (if (sim-views/phone? @state) "0.65em" "0.4em")
                     " clamp(1px, calc(2cqi - 4px), 0.3em)")
        th {:text-align "right"
            :padding padding
            :white-space "nowrap"
            :font-weight 600
            :font-size "0.85em"
            :color (color :muted)
            :border-bottom (str "2px solid " (color :line))}
        td {:text-align "right"
            :padding padding
            :white-space "nowrap"
            :font-variant-numeric "tabular-nums"}]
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
        [:th {:style th}
         "#"]
        [:th {:style th}
         (tr :distance)]
        [:th {:style (assoc th :color (color :green))}
         (tr :green)]
        [:th {:style (assoc th :color (color :red))}
         (tr :red)]
        [:th {:style th}
         "π ≈"]]]
      [:tbody
       (for [i (range (dec n) (max -1 (- n (inc rows))) -1)
             :let [{::mc/keys [distance in?]} (point-at points i)
                   {:keys [green red]} (count-at greens i)
                   newest? (= i (dec n))]]
         ^{:key i}
         [:tr {:style {:background (cond
                                     (= hover i) (color :accent-soft)
                                     newest? (color :soft)
                                     :else "transparent")
                       :font-weight (if newest? 700 400)
                       :border-bottom (str "1px solid " (color :line))
                       :cursor "pointer"}
               :on-mouse-enter #(tell! i (.-currentTarget %))
               :on-mouse-leave hush!}
          [:td {:style td}
           [:button {:type "button"
                     :aria-expanded (boolean (and row-top (= hover i)))
                     :title (tr :draw-details)
                     :on-focus #(let [button (.-currentTarget %)]
                                  ;; The browser leaves it where it is when the story or the bar hides it
                                  (.scrollIntoView button #js {:block "nearest"})
                                  (tell! i (.closest button "tr")))
                     :on-blur hush!
                     :on-click #(if (and (= hover i) (zero? (.-detail %)))
                                  (hush!)
                                  (tell! i (.closest (.-currentTarget %) "tr")))
                     :style {:min-width "24px"
                             :min-height "24px"
                             :scroll-margin sticky-room
                             :padding 0
                             :border "none"
                             :background "none"
                             :color "inherit"
                             :font "inherit"
                             :text-align "right"
                             :cursor "pointer"}}
            (inc i)]]
          [:td {:style (assoc td :color (color (if in? :green :red)))}
           (str (sim-browser/fmt lang distance 3) (if in? " < 1" " ≥ 1"))]
          [:td {:style (assoc td :color (color :green))}
           green]
          [:td {:style (assoc td :color (color :red))}
           red]
          [:td {:style td}
           (sim-browser/fmt lang (:mean (estimate-at greens i)) 4)]])
       (for [row (range rows)
             :let [i (- n 1 row)]
             :when (neg? i)]
         ^{:key (str "empty-" row)}
         [:tr {:style {:border-bottom (str "1px solid " (color :line))}}
          [:td {:style td
                :col-span 5}
           "\u00a0"]])]
      [:tfoot
       (let [{:keys [green red]} (if (pos? (:n greens))
                                   (count-at greens (dec n))
                                   {:green 0
                                    :red 0})
             total (assoc td
                          :font-weight 800
                          :font-size "clamp(1em, 3.6cqi, 1.15em)"
                          :border-top (str "2px solid " (color :text)))]
         [:tr
          [:td {:style total}
           n]
          [:td {:style (assoc total :color (color :muted) :font-size "0.95em")}
           (tr :total)]
          [:td {:style (assoc total :color (color :green))}
           green]
          [:td {:style (assoc total :color (color :red))}
           red]
          [:td {:style (assoc total :color (color :muted) :font-size "0.95em")}
           "↓"]])]]
     [:div {:role "status"}
      (when (and row-top hover (< hover n))
        [draw-told
         lang
         level
         row-top
         (point-at points hover)
         (count-at greens hover)
         (estimate-at greens hover)
         (inc hover)])]]))

(def ^:private columns
  "The estimation is always under the table, whose totals it uses."
  {:wide [[:drawing] [:table :counter] [:chart]]
   :medium [[:drawing :chart] [:table :counter]]
   :narrow [[:drawing :table :counter :chart]]})

(defn- views
  "The views of the demonstrator, see `auto-sim.ui.story-screen/story-screen`."
  [{:keys [state tr kind shown]}]
  (let [{:keys [pilot lang height scene]} @state
        {:keys [points greens]} (draws-of (sim-pilot/current pilot))
        ;; As many rows as leave the estimation under the table in sight
        rows (case kind
               :narrow 10
               (max 3 (min 12 (js/Math.floor (/ (- height (if (= :wide kind) 730 820)) 35)))))]
    {:drawing {:label :drawing-title
               :title :drawing-title
               :title-hidden? true
               ;; Green or red is what a point tells
               :keeps-colors? true
               :content [:div {:style {:max-width "520px"
                                       :margin "0 auto"}}
                         [drawing state lang points shown (:id (nth mcs/scenes scene))]]}
     :counter {:label :counter-title
               :title :counter-title
               :title-hidden? true
               :revealed? (:counter shown)
               :content [counter lang tr greens]}
     :table {:label :last-draws
             :title :last-draws
             :revealed? (:table shown)
             :content [last-draws state lang tr points greens rows]}
     :chart {:label :chart
             :title :chart
             :revealed? (:chart shown)
             :content [convergence-chart {:n (:n greens)
                                          :estimator (partial estimate-at greens)
                                          :target js/Math.PI
                                          :band? (:band shown)
                                          :y-range [2.4 4.2]
                                          :y-ticks [2.5 3 3.5 4]
                                          :fmt (partial sim-browser/fmt lang)
                                          :labels {:chart (tr :chart-label)
                                                   :n (tr :draws)
                                                   :estimate (tr :estimate)
                                                   :target (tr :true-value)
                                                   :ci (tr :ci)}}]}}))

(defn- told
  "The estimation given by the draws shown, in a sentence."
  [{:keys [state shown]}]
  (let [{:keys [pilot lang]} @state
        {{:keys [n at]} :greens} (draws-of (sim-pilot/current pilot))]
    (when (and (:counter shown) (pos? n))
      (let [mean (sim-browser/fmt lang (:mean (mc/estimate (at (dec n)) n)) 5)
            n (sim-browser/fmt lang n 0)]
        (case lang
          :fr (str "Notre estimation après " n " tirages : " mean)
          :pl (str "Nasze oszacowanie, liczba losowań " n ": " mean)
          (str "Our estimation after " n " draws: " mean))))))

(defonce ^:private root (atom nil))

(defn ^:export init
  "Fills the element of id `demo-montecarlo` with the demonstrator, from its start."
  []
  (when-let [el (js/document.getElementById "demo-montecarlo")]
    (some-> @root
            .unmount)
    (reset! root (rdc/create-root el))
    (rdc/render @root
                [sim-screen/story-screen
                 {:story mcs/story
                  :pilot (sim-pilot/start (mc/model mc/master-seed mc/n-max))
                  :lang (get (set (:langs mcs/story)) (keyword (.. el -dataset -lang)) :fr)
                  :voice-dir "/demos/montecarlo/voice/"
                  :storage-key "auto-sim.demo.montecarlo"
                  :dic dic
                  :view-of {:square :drawing
                            :circle :drawing
                            :points :drawing
                            :table :table
                            :counter :counter
                            :chart :chart
                            :band :chart}
                  :columns columns
                  :views views
                  :status told
                  :credits :voice-credit}])))

(defn ^:dev/after-load reload
  "In development, after the code is reloaded: the demonstrator starts again with the new code, its model and seed
  included, rather than keeping the simulation drawn by the previous code."
  []
  (init))

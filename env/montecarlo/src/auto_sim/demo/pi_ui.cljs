(ns auto-sim.demo.pi-ui
  "Screen of the Monte-Carlo demonstrator (#47): the screen of a story (`auto-sim.ui.story-screen`), which tells its story
  (`auto-sim.demo.pi-scene/story`) over its simulation (`auto-sim.demo.pi`), with the views of its own:
  the drawing of the points, the counter of green and red points with the estimation of π they give, and the table of
  the last draws. They are built on generic components, given the rules of drawing, the columns and the texts of the
  demonstrator.

  The element of the page gives the language (`data-lang`), the address may give the scene, the level of reading and no
  voice, see `auto-sim.ui.story-screen`. The voice is recorded by `bb voice` and served with the demonstrator.

  Numbers sit in boxes of fixed width: nothing moves when a number changes. Everything is drawn in SVG, and in a canvas
  for the half million of old points, styles are inline (CSP compatible)."
  (:require
   [auto-opti.tb-var                 :as opt-tb-var]
   [auto-sim.demo.pi                 :as pi]
   [auto-sim.demo.pi-scene           :as pi-scene]
   [auto-sim.engine.pilot            :as sim-pilot]
   [auto-sim.indicators              :as sim-indicators]
   [auto-sim.ui.convergence-chart    :refer [convergence-chart]]
   [auto-sim.ui.cumulative-canvas    :refer [cumulative-canvas]]
   [auto-sim.ui.draws-table          :refer [draws-table]]
   [auto-sim.ui.estimate-card        :refer [estimate-card]]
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
  (let [n (pi/nb-darts snapshot)]
    {:points {:n n
              :darts (sim-indicators/value snapshot ::pi/darts)}
     :greens {:n n
              :at (partial opt-tb-var/get-measure (sim-indicators/value snapshot ::pi/greens))}}))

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
  (pi/estimate ((:at greens) i) (inc i)))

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

(def ^:private view-box
  "The square `[-1;1]²` and its margins; the ordinates of the SVG go down, those of the points go up."
  [-1.06 -1.06 2.12 2.12])

(defn- colors-of
  "The colors of the page the canvas `c` is painted with."
  [c]
  (mapv #(sim-browser/css-color c %) [:faded-green :faded-red :soft]))

(defn- draw-background
  "The square and the circle colored under the points."
  [square? circle? ctx px py [_ _ soft]]
  (when square?
    (set! (.-fillStyle ctx) soft)
    (.fillRect ctx (px -1) (py -1) (- (px 1) (px -1)) (- (py 1) (py -1))))
  (when circle?
    (set! (.-fillStyle ctx) "rgba(46, 125, 50, 0.06)")
    (.beginPath ctx)
    (.arc ctx (px 0) (py 0) (- (px 1) (px 0)) 0 (* 2 js/Math.PI))
    (.fill ctx)))

(defn- draw-old
  "The old point `i`, faded."
  [points ctx px py i [green red]]
  (let [{::pi/keys [x y in?]} (point-at points i)]
    (set! (.-fillStyle ctx) (if in? green red))
    (.fillRect ctx (- (px x) 3) (- (py (- y)) 3) 6 6)))

(defn- draw-recent
  "A recent point, vivid, the last one circled; the one hovered, ringed."
  [points {:keys [i age hovered?]}]
  (let [{::pi/keys [x y in?]} (point-at points i)
        last? (zero? age)]
    [:circle {:cx x
              :cy (- y)
              :r (cond
                   hovered? 0.06
                   last? 0.045
                   :else 0.03)
              :fill (color (if in? :green :red))
              :stroke (cond
                        hovered? (color :accent)
                        last? (color :text))
              :stroke-width (if hovered? 0.02 0.014)
              :style {:cursor "pointer"}}]))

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
  [lang {::pi/keys [distance in?]}]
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
            {::pi/keys [in?]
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
        square? (boolean (:square revealed))
        circle? (boolean (:circle revealed))
        ;; Its color alone changes for who asks for less motion: a line getting thicker moves
        stroke-change
        (if (sim-browser/reduced-motion?) "stroke 0.6s" "stroke 0.6s, stroke-width 0.6s")]
    [:div {:style {:position "relative"}}
     [cumulative-canvas
      {:n n
       :view-box view-box
       :colors-of colors-of
       :draw-old (partial draw-old points)
       :background-key [square? circle?]
       :draw-background (partial draw-background square? circle?)
       :draw-recent (partial draw-recent points)
       :locate #(let [{::pi/keys [x y]} (point-at points %)] [x (- y)])
       :hover-radius 0.04
       :hovered hover
       :on-hover #(swap! state assoc :hover %)
       :svg-attrs {:aria-label (get-in dic [:drawing-label lang])}
       :under [:g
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
               [:g {:style {:opacity (if (:square revealed) 1 0)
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
                          :stroke-width 0.02}])]]
       :over (let [label (fn [x y size text] [:text {:x x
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
                 nil))}]
     (when-let [{::pi/keys [x y in?]} (and hover (< hover n) (point-at points hover))]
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
  beside π, the target; the estimation hovered, or pressed, tells its formula: the area of the circle is about the area
  of the square times the share of green points."
  [_lang _tr _greens]
  (let [formula? (r/atom false)]
    (fn [lang tr greens]
      (let [n (:n greens)
            green (if (pos? n) ((:at greens) (dec n)) 0)
            mean (when (pos? n) (:mean (pi/estimate green n)))
            fmt (partial sim-browser/fmt lang)]
        [:div
         [estimate-card
          {:title "π"
           :estimate {:label (tr :estimate-title)
                      :value mean
                      :digits 5}
           :target {:label (str "◎ " (tr :target))
                    :value js/Math.PI
                    :digits 5
                    :suffix "…"}
           :gap-label (tr :gap)
           :explanation [:<>
                         [:div (tr :formula)]
                         [:div {:style {:font-weight 700}}
                          "= 4 × " [:span {:style {:color (color :green)}}
                                    green]
                          " / " n
                          " = " [:span {:style {:color (color :accent)}}
                                 (when mean (fmt mean 4))]]]
           :explain-label (tr :how)
           :explained? @formula?
           :on-explain #(reset! formula? %)
           :fmt fmt}]
         [on-escape #(reset! formula? false)]]))))

(defn- draw-told
  "The draw `k` told in words: where it fell, why it is green or red, and the estimation of
  π it gives with the draws before it; in darts and a round at the level of discovery."
  [lang level {::pi/keys [distance in?]} {:keys [green]} {:keys [mean]} k]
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
                         {:background (color :card)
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
  "The last draws, newest first, hover linked with the drawing; a row hovered, or its number reached by the keyboard,
  tells its draw in words. The widths of the columns are given, so that they do not move as the draws go by."
  [state lang tr points greens rows]
  (let [n (:n greens)
        {:keys [hover row-top level]} @state
        fmt (partial sim-browser/fmt lang)
        in? #(::pi/in? (point-at points %))
        green-red #(color (if (in? %) :green :red))
        {:keys [green red]} (if (pos? (:n greens))
                              (count-at greens (dec n))
                              {:green 0
                               :red 0})]
    [draws-table
     {:n n
      :rows rows
      :columns [{:title "#"
                 :value inc
                 :total n
                 :width "19%"}
                {:title (tr :distance)
                 :value #(str (fmt (::pi/distance (point-at points %)) 3)
                              (if (in? %) " < 1" " ≥ 1"))
                 :color green-red
                 :total (tr :total)
                 :label? true
                 :width "25%"}
                {:title (tr :green)
                 :title-color (color :green)
                 :value #(:green (count-at greens %))
                 :color (constantly (color :green))
                 :total green
                 :total-color (color :green)
                 :width "18%"}
                {:title (tr :red)
                 :title-color (color :red)
                 :value #(:red (count-at greens %))
                 :color (constantly (color :red))
                 :total red
                 :total-color (color :red)
                 :width "18%"}
                {:title "π ≈"
                 :value #(fmt (:mean (estimate-at greens %)) 4)
                 :total "↓"
                 :label? true
                 :width "20%"}]
      :hovered hover
      :hovered-top row-top
      :on-hover #(swap! state assoc :hover %1 :row-top %2)
      :detail-label (tr :draw-details)
      ;; Two draws are never touched together, even half under the buttons of the story (WCAG 2.5.8)
      :tall? (sim-views/phone? @state)
      :scroll-margin sticky-room
      :detail #(when-let [dart (point-at points %)]
                 (draw-told lang level dart (count-at greens %) (estimate-at greens %) (inc %)))}]))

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
                         [drawing state lang points shown (:id (nth pi-scene/scenes scene))]]}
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
      (let [mean (sim-browser/fmt lang (:mean (pi/estimate (at (dec n)) n)) 5)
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
                 {:story pi-scene/story
                  :pilot (sim-pilot/start (pi/model pi/master-seed pi/n-max))
                  :lang (get (set (:langs pi-scene/story)) (keyword (.. el -dataset -lang)) :fr)
                  :voice-dir "/demos/montecarlo/voice/"
                  ;; The former name of the demonstrator: another one would lose the choices of the visitors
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

(ns auto-sim.demo.montecarlo
  "Monte-Carlo demonstrator: estimation of π (#47).

  A discrete-event simulation throws a dart at each date (an integer, its bucket): a point of the square of side 2
  centered on the origin, green when its distance to the center is less than 1, inside the circle of radius 1, red
  otherwise. An indicator, a time-based variable of auto-opti (tb-var), gives the number of green darts at each date;
  the proportion of green darts times 4 estimates π, and its
  convergence is read from one date to the next. The dart of date `d` is drawn with the child `d` of the master seed,
  so it is the same whatever the way the simulation got there.

  The simulation runs without any display, piloted by `auto-sim.engine.pilot`; the screen
  (`auto-sim.demo.montecarlo-ui`) only reads it.

  The story is told in scenes, each one with its text, in French and in English, and its range of draws.

  This is the delivered version, drawing with auto-opti. A version written from scratch, with no auto-sim nor
  auto-opti, is its reference, test and documentation: `test/demo/cljc/auto_sim/demo/montecarlo_scratch_test.cljc`."
  (:require
   [auto-opti.maths                :as opt-maths]
   [auto-opti.tb-var               :as opt-tb-var]
   [auto-sim                       :as-alias sim]
   [auto-sim.alea                  :as sim-alea]
   [auto-sim.engine.discrete-event :as sim-engine]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [clojure.string                 :as str]))

(def master-seed
  "The master seed of the demonstrator, chosen so that the story can tell what it shows: a green point first, then a
  red one, 8 green points out of the 10 first ones (estimation 3,2), and 3,14113 after the 500 000 draws."
  #uuid "45ca1701-cff2-4982-a369-e297e4dd7a77")

(def n-max "Number of darts thrown by the demonstrator, one per date." 500000)

(defn draw-point
  "The dart of `seed`: a point drawn uniformly in the square `[-1, 1[²`."
  [seed]
  (let [d (sim-alea/distribution {:auto-opti/dstb-name :uniform
                                  :auto-opti/a -1
                                  :auto-opti/b 1}
                                 (sim-alea/prng seed))
        x (sim-alea/draw d)
        y (sim-alea/draw d)
        distance (opt-maths/sqrt (+ (* x x) (* y y)))]
    {::x x
     ::y y
     ::distance distance
     ::in? (< distance 1)}))

(defn- throw-dart
  "The event throwing the dart of its date `bucket`, drawn with the child `bucket` of `seed`: the point is kept, the
  indicator measures at this date the number of green darts so far, and the next dart is thrown at the next date, up
  to `n` darts."
  [seed n]
  (fn [{::sim/keys [state future-events]} _event bucket]
    (let [point (draw-point (sim-alea/child-seed seed bucket))
          greens (::greens state)
          green (cond-> (if (pos? bucket) (opt-tb-var/get-measure greens (dec bucket)) 0)
                  (::in? point) inc)]
      #::sim{:state (-> state
                        (update ::points conj point)
                        (assoc ::greens (opt-tb-var/measure greens bucket green)))
             :future-events (cond-> future-events
                              (< (inc bucket) n) (conj #::sim{:type ::throw
                                                              :bucket (inc bucket)}))})))

(defn model
  "The initial snapshot of the simulation throwing `n` darts (default [[n-max]]), one per date from 0, with `seed`
  (default [[master-seed]]). The indicator is a time-based variable of auto-opti (tb-var), the number of green darts
  up to each date, the last measure holding until the next one; its storage takes the `n` dates at once, so measuring
  never copies it."
  ([] (model master-seed n-max))
  ([seed n]
   (sim-engine/initial-snapshot #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields
                                                                     ::sim/bucket))
                                       :event-registry {::throw (throw-dart seed n)}}
                                0
                                {::points []
                                 ::greens (opt-tb-var/tb-var-latest-contiguous 0 n)}
                                (when (pos? n)
                                  [#::sim{:type ::throw
                                          :bucket 0}]))))

(defn points
  "The darts thrown in `snapshot`, in the order of their dates."
  [snapshot]
  (get-in snapshot [::sim/state ::points] []))

(defn green-at
  "The number of green darts among those thrown up to date `d` included, read from the indicator of `snapshot`."
  [snapshot d]
  (opt-tb-var/get-measure (get-in snapshot [::sim/state ::greens]) d))

(defn indicator
  "The indicator of `snapshot` at its last date: the number of green and red darts thrown."
  [snapshot]
  (let [n (count (points snapshot))
        green (if (pos? n) (green-at snapshot (dec n)) 0)]
    {:green green
     :red (- n green)}))

(def ^:private z-95
  "Quantile of the standard normal law for a 95% confidence interval, given by auto-opti."
  (sim-alea/critical-value {:auto-opti/dstb-name :normal
                            :auto-opti/location 0
                            :auto-opti/scale 1}
                           0.05))

(defn estimate
  "The estimation of π after `n` darts, `green` of them in the circle, read from the indicator: the mean of 4 for a dart
  in the circle and 0 outside, with its 95% confidence interval (none for a single dart), computed from the counts
  alone, online."
  [green n]
  (let [mean (/ (* 4.0 green) n)
        half-width (when (> n 1)
                     (let [variance (/ (+ (* green (- 4.0 mean) (- 4.0 mean))
                                          (* (- n green) mean mean))
                                       (dec n))]
                       (/ (* z-95 (opt-maths/sqrt variance)) (opt-maths/sqrt n))))]
    {:mean mean
     :ci (when half-width [(- mean half-width) (+ mean half-width)])}))

;; ********************************************************************************
;; Story
;; ********************************************************************************

(def scenes
  "The scenes of the story, played one after the other. Each one has its title and text in French and English (`**…**`
  marks the words to emphasize, `:say` the text as read aloud when it differs), the parts of the screen it reveals
  (`:square`, `:circle`, `:points`, `:table`, `:counter`, `:chart`, `:band`), the views it puts the focus on
  (`:drawing`, `:counter`, `:table`, `:chart`; none for all of them), and its draws: from the number of draws at its
  start to the number at its end. A scene `:tutorial?` tells how to use the demonstrator, not the method: it draws
  nothing, and the visitor may leave these scenes out.

  Played, a scene leaves `:look` seconds to look at what it reveals, then is read, aloud or in the time to read it:
  its draws are played during this reading, to end with it, or, for a scene `:draws-after` some seconds, in these
  seconds after the reading, which tells what is shown at the start of the scene; a scene `:draw-first?` draws its
  point before all of this."
  [{:id :question
    :title {:fr "Le défi"
            :en "The challenge"}
    :text
    {:fr
     "**π** vaut 3,14159… On sait le calculer avec des formules. Nous allons voir ensemble comment le retrouver **avec du hasard**, grâce à une méthode appelée **Monte-Carlo**."
     :en
     "**π** is 3.14159… Formulas compute it. Together, we will see how to find it again **by chance**, with a method called **Monte Carlo**."}
    :reveal #{}
    :focus #{:drawing}
    :draws [0 0]
    :say
    {:fr
     "Pi vaut trois virgule un, quatre, un, cinq, neuf, et ainsi de suite. On sait le calculer avec des formules. Nous allons voir ensemble comment le retrouver avec du hasard, grâce à une méthode appelée Monté Carlo."
     :en
     "Pi is three point one, four, one, five, nine, and so on. Formulas compute it. Together, we will see how to find it again by chance, with a method called Monte Carlo."}
    :levels
    {:discovery
     {:text
      {:fr
       "Connais-tu **π** ? C'est la longueur de **corde** qu'il faut pour faire un cercle parfait de **1 de large** : un peu plus de 3. On va le retrouver sans calcul compliqué, juste en lançant des points **au hasard**, comme des fléchettes sans viser. Cette méthode porte le nom d'une ville célèbre pour ses casinos : **Monte-Carlo**."
       :en
       "Do you know **π**? It is the length of **rope** needed to make a perfect circle **1 wide**: a bit more than 3. We are going to find it with no hard maths, just by throwing points **at random**, like darts thrown without aiming. This method is named after a city famous for its casinos: **Monte Carlo**."}
      :say
      {:fr
       "Connais-tu pi ? C'est la longueur de corde qu'il faut pour faire un cercle parfait de un de large : un peu plus de trois. On va le retrouver sans calcul compliqué, juste en lançant des points au hasard, comme des fléchettes sans viser. Cette méthode porte le nom d'une ville célèbre pour ses casinos : Monté Carlo."
       :en
       "Do you know pi? It is the length of rope needed to make a perfect circle one wide: a bit more than three. We are going to find it with no hard maths, just by throwing points at random, like darts thrown without aiming. This method is named after a city famous for its casinos: Monte Carlo."}}
     :expert
     {:text
      {:fr
       "Estimer **π** par **Monte-Carlo** : tirer des points uniformément sur [−1, 1]² et estimer la probabilité de tomber dans le disque unité. Nous suivons l'estimateur, sa variance et sa vitesse de convergence."
       :en
       "Estimating **π** by **Monte Carlo**: draw points uniformly on [−1, 1]² and estimate the probability of landing in the unit disc. We follow the estimator, its variance and its rate of convergence."}
      :say
      {:fr
       "Estimer pi par la méthode de Monté Carlo : tirer des points uniformément dans le carré allant de moins un à un, et estimer la probabilité de tomber dans le disque unité. Nous suivons l'estimateur, sa variance et sa vitesse de convergence."
       :en
       "Estimating pi by Monte Carlo: draw points uniformly in the square from minus one to one, and estimate the probability of landing in the unit disc. We follow the estimator, its variance and its rate of convergence."}}}}
   {:id :square
    :title {:fr "Le carré"
            :en "The square"}
    :text {:fr "Voici un **carré** de côté 2. Sa surface vaut 2 × 2 = **4**."
           :en "Here is a **square** of side 2. Its area is 2 × 2 = **4**."}
    :reveal #{:square}
    :focus #{:drawing}
    :draws [0 0]
    :look 1
    :say {:fr "Voici un carré de côté deux. Sa surface vaut deux fois deux, soit quatre."
          :en "Here is a square of side two. Its area is two times two, that is four."}
    :levels
    {:discovery
     {:text
      {:fr
       "Voici une **cible carrée**. Chaque côté mesure 2, donc sa surface vaut **4** : on pourrait y ranger 4 petits carreaux de 1 sur 1."
       :en
       "Here is a **square target**. Each side is 2 long, so its area is **4**: 4 small tiles of 1 by 1 would fit in it."}
      :say
      {:fr
       "Voici une cible carrée. Chaque côté mesure deux, donc sa surface vaut quatre : on pourrait y ranger quatre petits carreaux de un sur un."
       :en
       "Here is a square target. Each side is two long, so its area is four: four small tiles of one by one would fit in it."}}
     :expert
     {:text
      {:fr
       "Le domaine : le carré **[−1, 1]²**, d'aire **4**. Chaque tirage est un couple (x, y) de deux variables uniformes indépendantes sur [−1, 1]."
       :en
       "The domain: the square **[−1, 1]²**, of area **4**. Each draw is a pair (x, y) of two independent uniform variables on [−1, 1]."}
      :say
      {:fr
       "Le domaine : le carré allant de moins un à un, d'aire quatre. Chaque tirage est un couple x, y de deux variables uniformes indépendantes entre moins un et un."
       :en
       "The domain: the square from minus one to one, of area four. Each draw is a pair x, y of two independent uniform variables between minus one and one."}}}}
   {:id :circle
    :title {:fr "Le cercle"
            :en "The circle"}
    :text
    {:fr
     "Un **cercle** de rayon 1 est **inscrit** dans le carré : centré au milieu, il touche ses quatre côtés. Sa surface vaut π × 1 × 1 = **π**."
     :en
     "A **circle** of radius 1 is **inscribed** in the square: centered in the middle, it touches its four sides. Its area is π × 1 × 1 = **π**."}
    :reveal #{:circle}
    :focus #{:drawing}
    :draws [0 0]
    :look 1
    :say
    {:fr
     "Un cercle de rayon un est inscrit dans le carré : centré au milieu, il touche ses quatre côtés. Sa surface vaut pi fois un fois un, soit pi."
     :en
     "A circle of radius one is inscribed in the square: centered in the middle, it touches its four sides. Its area is pi times one times one, that is pi."}
    :levels
    {:discovery
     {:text
      {:fr
       "Dans la cible, on dessine un **rond inscrit** : il touche les quatre bords. Sa surface vaut **π**, un peu plus de 3 : il couvre presque tout le carré, sauf les coins."
       :en
       "In the target, we draw an **inscribed round**: it touches the four sides. Its area is **π**, a bit more than 3: it covers most of the square, except the corners."}
      :say
      {:fr
       "Dans la cible, on dessine un rond inscrit : il touche les quatre bords. Sa surface vaut pi, un peu plus de trois : il couvre presque tout le carré, sauf les coins."
       :en
       "In the target, we draw an inscribed round: it touches the four sides. Its area is pi, a bit more than three: it covers most of the square, except the corners."}}
     :expert
     {:text
      {:fr
       "Le **disque unité** x² + y² < 1, inscrit dans le carré, d'aire **π**. Un tirage y tombe avec la probabilité **p = π/4**, le rapport des aires."
       :en
       "The **unit disc** x² + y² < 1, inscribed in the square, of area **π**. A draw lands in it with probability **p = π/4**, the ratio of the areas."}
      :say
      {:fr
       "Le disque unité, x carré plus y carré inférieur à un, inscrit dans le carré, d'aire pi. Un tirage y tombe avec la probabilité p égale à pi sur quatre, le rapport des aires."
       :en
       "The unit disc, x squared plus y squared less than one, inscribed in the square, of area pi. A draw lands in it with probability p equal to pi over four, the ratio of the areas."}}}}
   {:id :idea
    :title {:fr "L'idée"
            :en "The idea"}
    :text
    {:fr
     "Lançons des points au hasard dans le carré. La **part** de ceux qui tombent dans le cercle mesure la part du carré qu'il couvre. Multipliée par la **surface du carré**, 4, elle donne la **surface du cercle** : π."
     :en
     "Let us throw points at random in the square. The **share** of those falling in the circle measures the share of the square it covers. Multiplied by the **area of the square**, 4, it gives the **area of the circle**: π."}
    :reveal #{}
    :focus #{:drawing}
    :draws [0 0]
    :say
    {:fr
     "Lançons des points au hasard dans le carré. La part de ceux qui tombent dans le cercle mesure la part du carré qu'il couvre. Multipliée par la surface du carré, quatre, elle donne la surface du cercle : pi."
     :en
     "Let us throw points at random in the square. The share of those falling in the circle measures the share of the square it covers. Multiplied by the area of the square, four, it gives the area of the circle: pi."}
    :levels
    {:discovery
     {:text
      {:fr
       "Le rond prend une **part** de la cible : sa surface, π, sur les 4 de la cible, soit un peu plus des **trois quarts**. Lançons des fléchettes sans viser : elles tombent dans le rond **dans la même proportion**. Si 79 sur 100 y tombent, le rond couvre 79 % de la cible. Et 79 % de 4, ça fait 3,16 : presque **π** !"
       :en
       "The round takes up a **share** of the target: its area, π, out of the target's 4, a bit more than **three quarters**. Let us throw darts without aiming: they land in the round **in the same proportion**. If 79 out of 100 land in it, the round covers 79% of the target. And 79% of 4 is 3.16: almost **π**!"}
      :say
      {:fr
       "Le rond prend une part de la cible : sa surface, pi, sur les quatre de la cible, soit un peu plus des trois quarts. Lançons des fléchettes sans viser : elles tombent dans le rond dans la même proportion. Si soixante-dix-neuf sur cent y tombent, le rond couvre soixante-dix-neuf pour cent de la cible. Et soixante-dix-neuf pour cent de quatre, ça fait trois virgule seize : presque pi !"
       :en
       "The round takes up a share of the target: its area, pi, out of the target's four, a bit more than three quarters. Let us throw darts without aiming: they land in the round in the same proportion. If seventy-nine out of a hundred land in it, the round covers seventy-nine percent of the target. And seventy-nine percent of four is three point one six: almost pi!"}}
     :expert
     {:text
      {:fr
       "L'indicatrice de x² + y² < 1 suit une loi de **Bernoulli** de paramètre p = π/4. Donc **4 p̂**, où p̂ est la proportion de succès, est un **estimateur sans biais** de π."
       :en
       "The indicator of x² + y² < 1 follows a **Bernoulli** law of parameter p = π/4. So **4 p̂**, where p̂ is the proportion of successes, is an **unbiased estimator** of π."}
      :say
      {:fr
       "L'indicatrice de l'événement x carré plus y carré inférieur à un suit une loi de Bernoulli de paramètre pi sur quatre. Donc quatre fois la proportion de succès est un estimateur sans biais de pi."
       :en
       "The indicator of the event x squared plus y squared less than one follows a Bernoulli law of parameter pi over four. So four times the proportion of successes is an unbiased estimator of pi."}}}}
   {:id :first-draw
    :title {:fr "Le premier tirage"
            :en "The first draw"}
    :text
    {:fr
     "Premier **tirage** : un point tombe au hasard dans le carré. Le tableau donne sa **distance au centre** : moins de 1, il est dans le cercle. Il est **vert**."
     :en
     "First **draw**: a point falls at random in the square. The table gives its **distance to the center**: below 1, it is in the circle. It is **green**."}
    :reveal #{:points :table}
    :focus #{:drawing :table}
    :draws [0 1]
    :look 1
    :draw-first? true
    :say
    {:fr
     "Premier tirage : un point tombe au hasard dans le carré. Le tableau donne sa distance au centre : moins de un, il est dans le cercle. Il est vert."
     :en
     "First draw: a point falls at random in the square. The table gives its distance to the center: below one, it is in the circle. It is green."}
    :levels
    {:discovery
     {:text
      {:fr
       "Première fléchette ! Elle tombe **dans le rond** : on la colorie en **vert**. Le tableau note sa distance au centre : moins de 1, c'est dans le rond."
       :en
       "First dart! It lands **in the round**: we color it **green**. The table writes down its distance to the center: less than 1 means in the round."}
      :say
      {:fr
       "Première fléchette ! Elle tombe dans le rond : on la colorie en vert. Le tableau note sa distance au centre : moins de un, c'est dans le rond."
       :en
       "First dart! It lands in the round: we color it green. The table writes down its distance to the center: less than one means in the round."}}
     :expert
     {:text
      {:fr
       "Premier tirage. Le tableau donne sa norme √(x² + y²) : inférieure à 1, c'est un **succès**, en vert."
       :en
       "First draw. The table gives its norm √(x² + y²): below 1, it is a **success**, in green."}
      :say
      {:fr
       "Premier tirage. Le tableau donne sa distance au centre, la racine de x carré plus y carré : inférieure à un, c'est un succès, en vert."
       :en
       "First draw. The table gives its distance to the center, the square root of x squared plus y squared: below one, it is a success, in green."}}}}
   {:id :table-help
    :tutorial? true
    :title {:fr "Le tableau des tirages"
            :en "The table of draws"}
    :text
    {:fr
     "Le **tableau** garde les **derniers tirages**, le plus récent en haut. Pour chacun : son **numéro**, sa **distance au centre**, colorée en vert si dans le cercle et colorée en rouge si hors du cercle, puis le **nombre de verts et de rouges** jusque-là. La dernière colonne, π ≈, sera expliquée plus loin. Survolez une ligne pour la lire en clair, ou un point du dessin pour voir son tirage."
     :en
     "The **table** keeps the **last draws**, the latest on top. For each one: its **number**, its **distance to the center**, colored green if in the circle and colored red if out of it, then the **number of green and red points** so far. The last column, π ≈, is explained further on. Hover a row to read it in words, or a point of the drawing to see its draw."}
    :reveal #{}
    :focus #{:table}
    :draws [1 1]
    :say
    {:fr
     "Le tableau garde les derniers tirages, le plus récent en haut. Pour chacun : son numéro, sa distance au centre, colorée en vert si dans le cercle et colorée en rouge si hors du cercle, puis le nombre de verts et de rouges jusque-là. La dernière colonne, pi environ, sera expliquée plus loin. Survolez une ligne pour la lire en clair, ou un point du dessin pour voir son tirage."
     :en
     "The table keeps the last draws, the latest on top. For each one: its number, its distance to the center, colored green if in the circle and colored red if out of it, then the number of green and red points so far. The last column, pi approximately, is explained further on. Hover a row to read it in words, or a point of the drawing to see its draw."}}
   {:id :red-point
    :title {:fr "Un point rouge"
            :en "A red point"}
    :text
    {:fr
     "Deuxième tirage : celui-ci tombe dans un coin. Sa distance au centre dépasse 1 : il est **hors du cercle**, il est **rouge**."
     :en
     "Second draw: this one falls in a corner. Its distance to the center is above 1: it is **out of the circle**, it is **red**."}
    :reveal #{}
    :focus #{:drawing :table}
    :draws [1 2]
    :look 1
    :draw-first? true
    :say
    {:fr
     "Deuxième tirage : celui-ci tombe dans un coin. Sa distance au centre dépasse un : il est hors du cercle, il est rouge."
     :en
     "Second draw: this one falls in a corner. Its distance to the center is above one: it is out of the circle, it is red."}
    :levels
    {:discovery
     {:text
      {:fr
       "Deuxième fléchette : elle tombe dans un **coin**, hors du rond. On la colorie en **rouge**."
       :en "Second dart: it lands in a **corner**, outside the round. We color it **red**."}}
     :expert {:text {:fr "Deuxième tirage : norme supérieure à 1, c'est un **échec**, en rouge."
                     :en "Second draw: norm above 1, it is a **failure**, in red."}
              :say
              {:fr "Deuxième tirage : distance au centre supérieure à un, c'est un échec, en rouge."
               :en "Second draw: distance to the center above one, it is a failure, in red."}}}}
   {:id :controls
    :tutorial? true
    :title {:fr "La barre de progression"
            :en "The progress bar"}
    :text
    {:fr
     "La **barre** en haut montre où en est l'histoire. Faites-la **glisser** pour aller où vous voulez, avancez ou reculez **d'un tirage** avec ◀ et ▶, revenez au début avec ⏮, ou mettez en **pause**. Le texte suit l'endroit où vous êtes. Sur grand écran, un clic sur une scène du récit y mène."
     :en
     "The **bar** at the top shows where the story is. **Drag** it to go anywhere, step **one draw** forward or back with ◀ and ▶, go back to the start with ⏮, or **pause**. The text follows where you are. On a wide screen, a click on a scene of the story goes to it."}
    :reveal #{}
    :focus #{:controls}
    :draws [2 2]
    :say
    {:fr
     "La barre en haut montre où en est l'histoire. Faites-la glisser pour aller où vous voulez, avancez ou reculez d'un tirage avec les flèches, revenez au début avec le premier bouton, ou mettez en pause. Le texte suit l'endroit où vous êtes. Sur grand écran, un clic sur une scène du récit y mène."
     :en
     "The bar at the top shows where the story is. Drag it to go anywhere, step one draw forward or back with the arrows, go back to the start with the first button, or pause. The text follows where you are. On a wide screen, a click on a scene of the story goes to it."}
    :levels
    {:expert
     {:text
      {:fr
       "Sous le récit tourne une **simulation à événements discrets** : à chaque date, un événement lance une **fléchette**, et un **indicateur** compte les vertes et les rouges. La barre **pilote** cette simulation : ▶ exécute l'événement suivant, ◀ revient à l'état précédent, gardé en mémoire, et glisser rejoue la simulation jusqu'à la date choisie. La fléchette d'une date est tirée avec sa propre graine, dérivée de la graine maîtresse : tout est **reproductible**."
       :en
       "Under the story runs a **discrete-event simulation**: at each date, an event throws a **dart**, and an **indicator** counts the green and red ones. The bar **drives** this simulation: ▶ executes the next event, ◀ goes back to the previous state, kept in memory, and dragging replays the simulation up to the chosen date. The dart of a date is drawn with its own seed, derived from the master seed: everything is **reproducible**."}
      :say
      {:fr
       "Sous le récit tourne une simulation à événements discrets : à chaque date, un événement lance une fléchette, et un indicateur compte les vertes et les rouges. La barre pilote cette simulation : la flèche de droite exécute l'événement suivant, celle de gauche revient à l'état précédent, gardé en mémoire, et glisser rejoue la simulation jusqu'à la date choisie. La fléchette d'une date est tirée avec sa propre graine, dérivée de la graine maîtresse : tout est reproductible."
       :en
       "Under the story runs a discrete-event simulation: at each date, an event throws a dart, and an indicator counts the green and red ones. The bar drives this simulation: the right arrow executes the next event, the left one goes back to the previous state, kept in memory, and dragging replays the simulation up to the chosen date. The dart of a date is drawn with its own seed, derived from the master seed: everything is reproducible."}}}}
   {:id :few-draws
    :title {:fr "Quelques tirages"
            :en "A few draws"}
    :text
    {:fr
     "Chaque tirage ajoute un point et une ligne au tableau. Personne ne peut prévoir où tombera le prochain : c'est le **hasard**."
     :en
     "Each draw adds a point and a row to the table. Nobody can tell where the next one will fall: that is **chance**."}
    :reveal #{}
    :focus #{:drawing :table}
    :draws [2 10]
    :levels
    {:discovery
     {:text
      {:fr
       "On continue. Personne ne peut deviner où tombera la prochaine fléchette : c'est le **hasard**. Au début, c'est un peu le **désordre**."
       :en
       "Let us go on. Nobody can guess where the next dart will land: that is **chance**. At first, it is a bit of a **mess**."}}
     :expert
     {:text
      {:fr
       "Les tirages sont **indépendants**. Pour n petit, l'estimateur ne prend que des valeurs de la forme **4k/n** : sa variance est énorme."
       :en
       "The draws are **independent**. For a small n, the estimator only takes values of the form **4k/n**: its variance is huge."}
      :say
      {:fr
       "Les tirages sont indépendants. Pour un petit nombre de tirages n, l'estimateur ne prend que des valeurs de la forme quatre k sur n : sa variance est énorme."
       :en
       "The draws are independent. For a small number of draws n, the estimator only takes values of the form four k over n: its variance is huge."}}}}
   {:id :counter
    :title {:fr "Le compteur"
            :en "The counter"}
    :text
    {:fr
     "Comptons. La **part des points verts**, multipliée par la **surface du carré**, 4, donne notre estimation de π. Avec si peu de points, elle est grossière, mais chaque tirage l'affine."
     :en
     "Let us count. The **share of green points**, multiplied by the **area of the square**, 4, gives our estimation of π. With so few points it is rough, but each draw refines it."}
    :reveal #{:counter}
    :focus #{:counter :table}
    :draws [10 50]
    :look 1
    :draws-after 10
    :say
    {:fr
     "Comptons. La part des points verts, multipliée par la surface du carré, quatre, donne notre estimation de pi. Avec si peu de points, elle est grossière, mais chaque tirage l'affine."
     :en
     "Let us count. The share of green points, multiplied by the area of the square, four, gives our estimation of pi. With so few points it is rough, but each draw refines it."}
    :levels
    {:discovery
     {:text
      {:fr
       "Comptons les fléchettes **vertes** et divisons par le total : c'est la part tombée dans le rond. Multipliée par 4, la surface de la cible, elle donne notre **estimation de π**. Après 10 fléchettes, 8 sont vertes : 8 sur 10, fois 4, ça fait **3,2**. Pas si loin de 3,14 ! Regarde-la bouger à chaque nouvelle fléchette."
       :en
       "Let us count the **green** darts and divide by the total: that is the share that fell in the round. Multiplied by 4, the area of the target, it gives our **estimation of π**. After 10 darts, 8 are green: 8 out of 10, times 4, makes **3.2**. Not so far from 3.14! Watch it move with each new dart."}
      :say
      {:fr
       "Comptons les fléchettes vertes et divisons par le total : c'est la part tombée dans le rond. Multipliée par quatre, la surface de la cible, elle donne notre estimation de pi. Après dix fléchettes, huit sont vertes : huit sur dix, fois quatre, ça fait trois virgule deux. Pas si loin de trois virgule quatorze ! Regarde-la bouger à chaque nouvelle fléchette."
       :en
       "Let us count the green darts and divide by the total: that is the share that fell in the round. Multiplied by four, the area of the target, it gives our estimation of pi. After ten darts, eight are green: eight out of ten, times four, makes three point two. Not so far from three point one four! Watch it move with each new dart."}}
     :expert
     {:text
      {:fr
       "L'estimateur vaut **4k/n**, avec k succès sur n tirages. Son **écart-type** vaut 4·√(p(1 − p)/n) ≈ **1,64/√n** : environ 0,5 à n = 10."
       :en
       "The estimator is **4k/n**, with k successes out of n draws. Its **standard deviation** is 4·√(p(1 − p)/n) ≈ **1.64/√n**: about 0.5 at n = 10."}
      :say
      {:fr
       "L'estimateur vaut quatre k sur n, avec k succès sur n tirages. Son écart-type vaut quatre fois la racine de p fois un moins p, sur n, soit environ un virgule six quatre sur racine de n : environ un demi pour dix tirages."
       :en
       "The estimator is four k over n, with k successes out of n draws. Its standard deviation is four times the square root of p times one minus p, over n, about one point six four over root n: about one half for ten draws."}}}}
   {:id :chart-help
    :tutorial? true
    :title {:fr "Le graphique"
            :en "The chart"}
    :text
    {:fr
     "Le **graphique** suit l'estimation au fil des tirages : à l'horizontale, le **nombre de tirages** ; à la verticale, l'**estimation de π** après chaque tirage. Les **pointillés orange** marquent la vraie valeur de π, la cible."
     :en
     "The **chart** follows the estimation draw after draw: horizontally, the **number of draws**; vertically, the **estimation of π** after each draw. The **orange dotted line** marks the true value of π, the target."}
    :reveal #{:chart}
    :focus #{:chart}
    :draws [50 50]
    :look 1
    :say
    {:fr
     "Le graphique suit l'estimation au fil des tirages : à l'horizontale, le nombre de tirages ; à la verticale, l'estimation de pi après chaque tirage. Les pointillés orange marquent la vraie valeur de pi, la cible."
     :en
     "The chart follows the estimation draw after draw: horizontally, the number of draws; vertically, the estimation of pi after each draw. The orange dotted line marks the true value of pi, the target."}}
   {:id :convergence
    :title {:fr "La convergence"
            :en "Convergence"}
    :text
    {:fr
     "La courbe **zigzague** au début : quand il y a peu de tirages, chacun pèse lourd. Puis elle se calme et se rapproche des pointillés : l'estimation **converge** vers π."
     :en
     "The curve **zigzags** at first: with few draws, each one weighs a lot. Then it calms down and gets closer to the dotted line: the estimation **converges** to π."}
    :reveal #{}
    :focus #{:chart}
    :draws [50 200]
    :levels
    {:discovery
     {:text
      {:fr
       "Notre courbe **saute dans tous les sens** au début : avec peu de fléchettes, chacune change beaucoup le résultat. Puis elle se **calme** et s'approche des pointillés, la vraie valeur de π."
       :en
       "Our curve **jumps all over** at first: with few darts, each one changes the result a lot. Then it **calms down** and gets closer to the dotted line, the true value of π."}
      :say
      {:fr
       "Notre courbe saute dans tous les sens au début : avec peu de fléchettes, chacune change beaucoup le résultat. Puis elle se calme et s'approche des pointillés, la vraie valeur de pi."
       :en
       "Our curve jumps all over at first: with few darts, each one changes the result a lot. Then it calms down and gets closer to the dotted line, the true value of pi."}}
     :expert
     {:text
      {:fr
       "La courbe trace l'estimateur cumulé en fonction de n, π en pointillés. Par la **loi forte des grands nombres**, il converge presque sûrement vers π."
       :en
       "The curve plots the running estimator against n, π dotted. By the **strong law of large numbers**, it converges almost surely to π."}
      :say
      {:fr
       "La courbe trace l'estimateur cumulé en fonction du nombre de tirages, pi en pointillés. Par la loi forte des grands nombres, il converge presque sûrement vers pi."
       :en
       "The curve plots the running estimator against the number of draws, pi dotted. By the strong law of large numbers, it converges almost surely to pi."}}}}
   {:id :confidence
    :title {:fr "La confiance"
            :en "Confidence"}
    :text
    {:fr
     "La bande colorée est l'**intervalle de confiance à 95 %** : π s'y trouve 19 fois sur 20. Elle se resserre lentement : pour la diviser par deux, il faut **quatre fois plus** de tirages."
     :en
     "The colored band is the **95% confidence interval**: π lies in it 19 times out of 20. It narrows slowly: halving it takes **four times as many** draws."}
    :reveal #{:band}
    :focus #{:chart :counter}
    :draws [200 600]
    :look 1
    :say
    {:fr
     "La bande colorée est l'intervalle de confiance à quatre-vingt-quinze pour cent : pi s'y trouve dix-neuf fois sur vingt. Elle se resserre lentement : pour la diviser par deux, il faut quatre fois plus de tirages."
     :en
     "The colored band is the ninety-five percent confidence interval: pi lies in it nineteen times out of twenty. It narrows slowly: halving it takes four times as many draws."}
    :levels
    {:discovery
     {:text
      {:fr
       "La **bande** autour de la courbe, c'est notre **marge de doute**. Elle n'est pas dessinée au jugé : les mathématiciens savent calculer sa largeur. La vraie valeur est dans cet intervalle à 95 chances sur 100, et la bande **rétrécit** à mesure qu'on lance."
       :en
       "The **band** around the curve is our **margin of doubt**. It is not drawn by eye: mathematicians know how to compute its width. The true value is in this interval with 95 chances out of 100, and the band **shrinks** as we throw more."}}
     :expert
     {:text
      {:fr
       "La bande est l'**intervalle de confiance à 95 %** du théorème central limite : ± 1,96·σ/√n. Sa demi-largeur, environ **3,2/√n**, décroît en **O(1/√n)**."
       :en
       "The band is the **95% confidence interval** of the central limit theorem: ± 1.96·σ/√n. Its half-width, about **3.2/√n**, decreases in **O(1/√n)**."}
      :say
      {:fr
       "La bande est l'intervalle de confiance à quatre-vingt-quinze pour cent donné par le théorème central limite : plus ou moins un virgule neuf six sigma sur racine de n. Sa demi-largeur, environ trois virgule deux sur racine de n, décroît comme un sur racine de n."
       :en
       "The band is the ninety-five percent confidence interval of the central limit theorem: plus or minus one point nine six sigma over root n. Its half-width, about three point two over root n, decreases as one over root n."}}}}
   {:id :decimals
    :title {:fr "Le prix d'une décimale"
            :en "The price of a decimal"}
    :text
    {:fr
     "Vers **4 000 tirages**, on peut affirmer que π commence par **3,1**. Chaque décimale de plus coûte **cent fois plus** de tirages : 3,14 en demanderait 400 000, et dix décimales 4 000 milliards de milliards. Le coût ne grandit pas, il **explose**."
     :en
     "Around **4,000 draws**, we can state that π starts with **3.1**. Each extra decimal costs **a hundred times more** draws: 3.14 would need 400,000, and ten decimals 4,000 billion billion. The cost does not grow, it **explodes**."}
    :reveal #{}
    :focus #{}
    :draws [600 500000]
    :say
    {:fr
     "Vers quatre mille tirages, on peut affirmer que pi commence par trois virgule un. Chaque décimale de plus coûte cent fois plus de tirages : trois virgule quatorze en demanderait quatre cent mille, et dix décimales quatre mille milliards de milliards. Le coût ne grandit pas, il explose."
     :en
     "Around four thousand draws, we can state that pi starts with three point one. Each extra decimal costs a hundred times more draws: three point one four would need four hundred thousand, and ten decimals four thousand billion billion. The cost does not grow, it explodes."}
    :levels
    {:discovery
     {:text
      {:fr
       "Vers quatre mille fléchettes, on tient le **3,1**. Pour **3,14**, il en faudrait cent fois plus. Et pour le chiffre suivant, encore cent fois plus : chaque chiffre coûte **cent fois plus** que le précédent. Pour 10 chiffres, il faudrait des milliers de milliards de milliards de fléchettes !"
       :en
       "Around four thousand darts, we hold **3.1**. For **3.14**, we would need a hundred times more. And for the next digit, a hundred times more again: each digit costs **a hundred times more** than the one before. For 10 digits, we would need thousands of billions of billions of darts!"}
      :say
      {:fr
       "Vers quatre mille fléchettes, on tient le trois virgule un. Pour trois virgule quatorze, il en faudrait cent fois plus. Et pour le chiffre suivant, encore cent fois plus : chaque chiffre coûte cent fois plus que le précédent. Pour dix chiffres, il faudrait des milliers de milliards de milliards de fléchettes !"
       :en
       "Around four thousand darts, we hold three point one. For three point one four, we would need a hundred times more. And for the next digit, a hundred times more again: each digit costs a hundred times more than the one before. For ten digits, we would need thousands of billions of billions of darts!"}}
     :expert
     {:text
      {:fr
       "La demi-largeur passe sous 0,05 vers n ≈ 4 000 : **3,1** est acquis. La convergence en O(1/√n) impose environ **4 × 10^(2d+1)** tirages pour d décimales : un coût **exponentiel** en la précision, soit 4 × 10²¹ tirages pour dix décimales."
       :en
       "The half-width drops below 0.05 around n ≈ 4,000: **3.1** is settled. The O(1/√n) convergence requires about **4 × 10^(2d+1)** draws for d decimals: a cost **exponential** in the precision, that is 4 × 10²¹ draws for ten decimals."}
      :say
      {:fr
       "La demi-largeur passe sous cinq centièmes vers quatre mille tirages : trois virgule un est acquis. La convergence en un sur racine de n impose environ quatre fois dix puissance deux d plus un tirages pour d décimales : un coût exponentiel en la précision, soit quatre mille milliards de milliards de tirages pour dix décimales."
       :en
       "The half-width drops below five hundredths around four thousand draws: three point one is settled. The one over root n convergence requires about four times ten to the power two d plus one draws for d decimals: a cost exponential in the precision, that is four thousand billion billion draws for ten decimals."}}}}
   {:id :by-hand
    :title {:fr "Contre un mathématicien"
            :en "Against a mathematician"}
    :text
    {:fr
     "Vers 1610, **Ludolph van Ceulen** obtient **35 décimales** de π, à la main, au prix de longues années de calcul. Par tirages, il en faudrait environ 4 × 10⁷¹, bien plus que d'atomes sur Terre. À un milliard de milliards de tirages par seconde, le plus gros ordinateur du monde y passerait **10³⁶ fois l'âge de l'univers**."
     :en
     "Around 1610, **Ludolph van Ceulen** got **35 decimals** of π, by hand, after long years of calculation. By draws, we would need about 4 × 10⁷¹ of them, far more than there are atoms on Earth. At a billion billion draws a second, the largest computer in the world would spend **10³⁶ times the age of the universe** on it."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Vers seize cent dix, Ludolph van Ceulen obtient trente-cinq décimales de pi, à la main, au prix de longues années de calcul. Par tirages, il en faudrait environ quatre fois dix puissance soixante et onze, bien plus que d'atomes sur Terre. À un milliard de milliards de tirages par seconde, le plus gros ordinateur du monde y passerait dix puissance trente-six fois l'âge de l'univers."
     :en
     "Around sixteen ten, Ludolph van Ceulen got thirty-five decimals of pi, by hand, after long years of calculation. By draws, we would need about four times ten to the power seventy-one of them, far more than there are atoms on Earth. At a billion billion draws a second, the largest computer in the world would spend ten to the power thirty-six times the age of the universe on it."}
    :levels
    {:discovery
     {:text
      {:fr
       "Il y a plus de 400 ans, un mathématicien, **Ludolph van Ceulen**, a trouvé **35 chiffres** de π, à la main, avec beaucoup de patience. Avec nos fléchettes, il en faudrait plus qu'il n'y a d'atomes sur la Terre. Même l'ordinateur le plus rapide du monde ne finirait pas **avant la fin de l'univers**, et de très loin !"
       :en
       "More than 400 years ago, a mathematician, **Ludolph van Ceulen**, found **35 digits** of π, by hand, with a lot of patience. With our darts, we would need more than there are atoms on Earth. Even the fastest computer in the world would not finish **before the end of the universe**, far from it!"}
      :say
      {:fr
       "Il y a plus de quatre cents ans, un mathématicien, Ludolph van Ceulen, a trouvé trente-cinq chiffres de pi, à la main, avec beaucoup de patience. Avec nos fléchettes, il en faudrait plus qu'il n'y a d'atomes sur la Terre. Même l'ordinateur le plus rapide du monde ne finirait pas avant la fin de l'univers, et de très loin !"
       :en
       "More than four hundred years ago, a mathematician, Ludolph van Ceulen, found thirty-five digits of pi, by hand, with a lot of patience. With our darts, we would need more than there are atoms on Earth. Even the fastest computer in the world would not finish before the end of the universe, far from it!"}}
     :expert
     {:text
      {:fr
       "Van Ceulen, vers 1610 : **35 décimales** par la méthode d'Archimède, avec un polygone de 2⁶² côtés. Monte-Carlo demanderait n ≈ 4 × 10⁷¹ tirages ; à 10¹⁸ tirages par seconde, environ **4 × 10⁵³ s**, soit 10³⁶ fois l'âge de l'univers."
       :en
       "Van Ceulen, around 1610: **35 decimals** by Archimedes' method, with a polygon of 2⁶² sides. Monte Carlo would need n ≈ 4 × 10⁷¹ draws; at 10¹⁸ draws a second, about **4 × 10⁵³ s**, that is 10³⁶ times the age of the universe."}
      :say
      {:fr
       "Van Ceulen, vers seize cent dix : trente-cinq décimales par la méthode d'Archimède, avec un polygone de deux puissance soixante-deux côtés. Monté Carlo demanderait environ quatre fois dix puissance soixante et onze tirages ; à dix puissance dix-huit tirages par seconde, environ quatre fois dix puissance cinquante-trois secondes, soit dix puissance trente-six fois l'âge de l'univers."
       :en
       "Van Ceulen, around sixteen ten: thirty-five decimals by Archimedes' method, with a polygon of two to the power sixty-two sides. Monte Carlo would need about four times ten to the power seventy-one draws; at ten to the power eighteen draws a second, about four times ten to the power fifty-three seconds, that is ten to the power thirty-six times the age of the universe."}}}}
   {:id :all-digits
    :title {:fr "Tous les chiffres connus"
            :en "All the known digits"}
    :text
    {:fr
     "Aujourd'hui, on connaît **314 000 milliards** de décimales de π, calculées par des formules (record de 2025). Par tirages, le seul **nombre** de tirages nécessaires compte environ 628 000 milliards de chiffres : l'écrire, à un chiffre par seconde, prendrait **20 millions d'années**."
     :en
     "Today, **314 trillion** decimals of π are known, computed with formulas (2025 record). By draws, the mere **number** of draws needed has about 628 trillion digits: writing it down, at one digit a second, would take **20 million years**."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Aujourd'hui, on connaît trois cent quatorze mille milliards de décimales de pi, calculées par des formules, record de deux mille vingt-cinq. Par tirages, le seul nombre de tirages nécessaires compte environ six cent vingt-huit mille milliards de chiffres : l'écrire, à un chiffre par seconde, prendrait vingt millions d'années."
     :en
     "Today, three hundred and fourteen trillion decimals of pi are known, computed with formulas, a twenty twenty-five record. By draws, the mere number of draws needed has about six hundred and twenty-eight trillion digits: writing it down, at one digit a second, would take twenty million years."}
    :levels
    {:discovery
     {:text
      {:fr
       "Aujourd'hui, les ordinateurs connaissent **314 000 milliards** de chiffres de π, grâce à des formules très malignes. Avec des fléchettes ? Le nombre de lancers nécessaires est si grand que, rien que pour l'**écrire**, à un chiffre par seconde, il faudrait **20 millions d'années** !"
       :en
       "Today, computers know **314 trillion** digits of π, thanks to very clever formulas. With darts? The number of throws needed is so large that just **writing it down**, at one digit a second, would take **20 million years**!"}
      :say
      {:fr
       "Aujourd'hui, les ordinateurs connaissent trois cent quatorze mille milliards de chiffres de pi, grâce à des formules très malignes. Avec des fléchettes ? Le nombre de lancers nécessaires est si grand que, rien que pour l'écrire, à un chiffre par seconde, il faudrait vingt millions d'années !"
       :en
       "Today, computers know three hundred and fourteen trillion digits of pi, thanks to very clever formulas. With darts? The number of throws needed is so large that just writing it down, at one digit a second, would take twenty million years!"}}
     :expert
     {:text
      {:fr
       "Record de 2025 : **3,14 × 10¹⁴** décimales, par la formule des Chudnovsky, qui en gagne environ 14 par terme. Monte-Carlo demanderait 4 × 10^(6,28 × 10¹⁴ + 1) tirages : l'exposant seul a 15 chiffres. Convergence **exponentielle** d'un côté, en **O(1/√n)** de l'autre."
       :en
       "2025 record: **3.14 × 10¹⁴** decimals, by the Chudnovsky formula, which gains about 14 per term. Monte Carlo would need 4 × 10^(6.28 × 10¹⁴ + 1) draws: the exponent alone has 15 digits. **Exponential** convergence on one side, **O(1/√n)** on the other."}
      :say
      {:fr
       "Record de deux mille vingt-cinq : trois virgule un quatre fois dix puissance quatorze décimales, par la formule des Chudnovsky, qui en gagne environ quatorze par terme. Monté Carlo demanderait un nombre de tirages dont l'exposant seul a quinze chiffres. Convergence exponentielle d'un côté, en un sur racine de n de l'autre."
       :en
       "Twenty twenty-five record: three point one four times ten to the power fourteen decimals, by the Chudnovsky formula, which gains about fourteen per term. Monte Carlo would need a number of draws whose exponent alone has fifteen digits. Exponential convergence on one side, one over root n on the other."}}}}
   {:id :industry
    :title {:fr "Vers l'industrie"
            :en "Towards industry"}
    :text
    {:fr
     "Pour π, on a mieux que Monte-Carlo, alors on s'en sert. Sa force est ailleurs : il **marche toujours**, quel que soit le problème. Or, pour les problèmes de la vie réelle, un atelier avec ses pannes, une chaîne logistique avec ses retards, on n'a souvent **pas mieux**. En les simulant des milliers de fois, Monte-Carlo fait comprendre l'**impact** de ces aléas sur les délais et les coûts."
     :en
     "For π, we have better than Monte Carlo, so we use it. Its strength lies elsewhere: it **always works**, whatever the problem. And for real-life problems, a workshop with its failures, a supply chain with its delays, we often have **nothing better**. Simulating them thousands of times, Monte Carlo shows the **impact** of these hazards on lead times and costs."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Pour pi, on a mieux que Monté Carlo, alors on s'en sert. Sa force est ailleurs : il marche toujours, quel que soit le problème. Or, pour les problèmes de la vie réelle, un atelier avec ses pannes, une chaîne logistique avec ses retards, on n'a souvent pas mieux. En les simulant des milliers de fois, Monté Carlo fait comprendre l'impact de ces aléas sur les délais et les coûts."
     :en
     "For pi, we have better than Monte Carlo, so we use it. Its strength lies elsewhere: it always works, whatever the problem. And for real-life problems, a workshop with its failures, a supply chain with its delays, we often have nothing better. Simulating them thousands of times, Monte Carlo shows the impact of these hazards on lead times and costs."}
    :levels
    {:discovery
     {:text
      {:fr
       "Pour π, on a mieux que des fléchettes, alors on s'en sert. Mais la grande force de **Monte-Carlo**, c'est qu'il **marche toujours**, quel que soit le problème. Combien de camions pour livrer à temps ? Que se passe-t-il si une machine tombe en panne ? Pour ces questions de la vraie vie, on n'a souvent **rien de mieux**. On fait vivre la situation des milliers de fois, avec ses imprévus, et on comprend ce qu'ils changent."
       :en
       "For π, we have better than darts, so we use it. But the great strength of **Monte Carlo** is that it **always works**, whatever the problem. How many trucks to deliver on time? What if a machine breaks down? For these real-life questions, we often have **nothing better**. We play the situation thousands of times, with its surprises, and we understand what they change."}
      :say
      {:fr
       "Pour pi, on a mieux que des fléchettes, alors on s'en sert. Mais la grande force de Monté Carlo, c'est qu'il marche toujours, quel que soit le problème. Combien de camions pour livrer à temps ? Que se passe-t-il si une machine tombe en panne ? Pour ces questions de la vraie vie, on n'a souvent rien de mieux. On fait vivre la situation des milliers de fois, avec ses imprévus, et on comprend ce qu'ils changent."
       :en
       "For pi, we have better than darts, so we use it. But the great strength of Monte Carlo is that it always works, whatever the problem. How many trucks to deliver on time? What if a machine breaks down? For these real-life questions, we often have nothing better. We play the situation thousands of times, with its surprises, and we understand what they change."}}
     :expert
     {:text
      {:fr
       "Pour π, des méthodes à convergence exponentielle existent : on les préfère. La force de Monte-Carlo est sa **généralité** : il estime toute espérance qu'on sait simuler, sans hypothèse de régularité, en O(1/√n) quelle que soit la dimension. Pour les systèmes réels, sans forme fermée, il est souvent **la seule méthode** et quantifie l'**impact** des aléas sur les indicateurs."
       :en
       "For π, methods with exponential convergence exist: we prefer them. The strength of Monte Carlo is its **generality**: it estimates any expectation we can simulate, with no regularity assumption, in O(1/√n) whatever the dimension. For real systems, with no closed form, it is often **the only method**, and it quantifies the **impact** of hazards on the indicators."}
      :say
      {:fr
       "Pour pi, des méthodes à convergence exponentielle existent : on les préfère. La force de Monté Carlo est sa généralité : il estime toute espérance qu'on sait simuler, sans hypothèse de régularité, en un sur racine de n quelle que soit la dimension. Pour les systèmes réels, sans forme fermée, il est souvent la seule méthode, et quantifie l'impact des aléas sur les indicateurs."
       :en
       "For pi, methods with exponential convergence exist: we prefer them. The strength of Monte Carlo is its generality: it estimates any expectation we can simulate, with no regularity assumption, in one over root n whatever the dimension. For real systems, with no closed form, it is often the only method, and it quantifies the impact of hazards on the indicators."}}}}])

(defn revealed
  "The parts of the screen revealed at the scene `i`."
  [i]
  (into #{} (mapcat :reveal) (take (inc i) scenes)))

(defn scene-of
  "The scene showing `n` draws: the first one ending at or after `n`."
  [n]
  (or (first (keep-indexed (fn [i {[_ to] :draws}]
                             (when (<= n to) i))
                           scenes))
      (dec (count scenes))))

(def levels
  "The levels of reading, from the one needing nothing to know to the one of the expert; the story is told at the
  middle one when nothing else is chosen."
  [:discovery :school :expert])

(def default-level :school)

(defn text
  "The text of the scene `i` at the `level` of reading, in `lang`: the one written for this level under `:levels`,
  else the scene's own."
  [i level lang]
  (let [{:keys [text]
         :as scene}
        (scenes i)]
    (or (get-in scene [:levels level :text lang]) (get text lang))))

(defn spoken
  "The text of the scene `i` at the `level` of reading as it is read aloud, in `lang`: its `:say` if any, else its
  text without the marks of emphasis, π read pi."
  [i level lang]
  (let [scene (scenes i)
        own (get-in scene [:levels level])
        say (if own (:say own) (:say scene))]
    (or (get say lang)
        (-> (text i level lang)
            (str/replace "**" "")
            (str/replace "π" "pi")))))

(defn voice-file
  "The audio file reading the scene `i` at the `level` of reading in `lang`, relative to the directory of the voice;
  named after the scene, so that a scene added does not change the files of the others."
  [level lang i]
  (str (name lang) "/" (name level) "/" (name (:id (scenes i))) ".mp3"))

(defn voice-texts
  "Every audio file of the story, with the text it reads."
  []
  (into (sorted-map)
        (for [lang [:fr :en]
              level levels
              i (range (count scenes))]
          [(voice-file level lang i) (spoken i level lang)])))

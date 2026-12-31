(ns auto-sim.demo.montecarlo-scene
  "The story of the Monte-Carlo demonstrator (#47): its scenes, in the format of `auto-sim.story` (#74).")

(def scenes
  "The scenes of the story, played one after the other. Each one has its title and text in French, English and Polish (`**…**`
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
            :en "The challenge"
            :pl "Wyzwanie"}
    :text
    {:fr
     "**π** vaut 3,14159… On sait le calculer avec des formules. Nous allons voir ensemble comment le retrouver **avec du hasard**, grâce à une méthode appelée **Monte-Carlo**."
     :en
     "**π** is 3.14159… Formulas compute it. Together, we will see how to find it again **by chance**, with a method called **Monte Carlo**."
     :pl
     "**π** wynosi 3,14159… Tę liczbę umiemy obliczyć ze wzorów. Zobaczymy razem, jak odnaleźć ją **dzięki przypadkowi**, metodą zwaną **Monte Carlo**."}
    :reveal #{}
    :focus #{:drawing}
    :draws [0 0]
    :say
    {:fr
     "Pi vaut trois virgule un, quatre, un, cinq, neuf, et ainsi de suite. On sait le calculer avec des formules. Nous allons voir ensemble comment le retrouver avec du hasard, grâce à une méthode appelée Monté Carlo."
     :en
     "Pi is three point one, four, one, five, nine, and so on. Formulas compute it. Together, we will see how to find it again by chance, with a method called Monte Carlo."
     :pl
     "Pi wynosi trzy przecinek jeden, cztery, jeden, pięć, dziewięć i tak dalej. Tę liczbę umiemy obliczyć ze wzorów. Zobaczymy razem, jak odnaleźć ją dzięki przypadkowi, metodą zwaną Monte Carlo."}
    :levels
    {:discovery
     {:text
      {:fr
       "Connais-tu **π** ? C'est la longueur de **corde** qu'il faut pour faire un cercle parfait de **1 de large** : un peu plus de 3. On va le retrouver sans calcul compliqué, juste en lançant des points **au hasard**, comme des fléchettes sans viser. Cette méthode porte le nom d'une ville célèbre pour ses casinos : **Monte-Carlo**."
       :en
       "Do you know **π**? It is the length of **rope** needed to make a perfect circle **1 wide**: a bit more than 3. We are going to find it with no hard maths, just by throwing points **at random**, like darts thrown without aiming. This method is named after a city famous for its casinos: **Monte Carlo**."
       :pl
       "Czy znasz liczbę **π**? To długość **sznurka** potrzebnego do ułożenia idealnego okręgu o **szerokości 1**: trochę więcej niż 3. Odnajdziemy ją bez trudnych obliczeń, po prostu rzucając punkty **na chybił trafił**, jak rzutki bez celowania. Ta metoda nosi nazwę miasta słynącego z kasyn: **Monte Carlo**."}
      :say
      {:fr
       "Connais-tu pi ? C'est la longueur de corde qu'il faut pour faire un cercle parfait de un de large : un peu plus de trois. On va le retrouver sans calcul compliqué, juste en lançant des points au hasard, comme des fléchettes sans viser. Cette méthode porte le nom d'une ville célèbre pour ses casinos : Monté Carlo."
       :en
       "Do you know pi? It is the length of rope needed to make a perfect circle one wide: a bit more than three. We are going to find it with no hard maths, just by throwing points at random, like darts thrown without aiming. This method is named after a city famous for its casinos: Monte Carlo."
       :pl
       "Czy znasz liczbę pi? To długość sznurka potrzebnego do ułożenia idealnego okręgu o szerokości jeden: trochę więcej niż trzy. Odnajdziemy ją bez trudnych obliczeń, po prostu rzucając punkty na chybił trafił, jak rzutki bez celowania. Ta metoda nosi nazwę miasta słynącego z kasyn: Monte Carlo."}}
     :expert
     {:text
      {:fr
       "Estimer **π** par **Monte-Carlo** : tirer des points uniformément sur [−1, 1]² et estimer la probabilité de tomber dans le disque unité. Nous suivons l'estimateur, sa variance et sa vitesse de convergence."
       :en
       "Estimating **π** by **Monte Carlo**: draw points uniformly on [−1, 1]² and estimate the probability of landing in the unit disc. We follow the estimator, its variance and its rate of convergence."
       :pl
       "Szacowanie **π** metodą **Monte Carlo**: losujemy punkty jednostajnie z [−1, 1]² i szacujemy prawdopodobieństwo trafienia w koło jednostkowe. Śledzimy estymator, jego wariancję i szybkość zbieżności."}
      :say
      {:fr
       "Estimer pi par la méthode de Monté Carlo : tirer des points uniformément dans le carré allant de moins un à un, et estimer la probabilité de tomber dans le disque unité. Nous suivons l'estimateur, sa variance et sa vitesse de convergence."
       :en
       "Estimating pi by Monte Carlo: draw points uniformly in the square from minus one to one, and estimate the probability of landing in the unit disc. We follow the estimator, its variance and its rate of convergence."
       :pl
       "Szacowanie pi metodą Monte Carlo: losujemy punkty jednostajnie z kwadratu od minus jeden do jednego i szacujemy prawdopodobieństwo trafienia w koło jednostkowe. Śledzimy estymator, jego wariancję i szybkość zbieżności."}}}}
   {:id :square
    :title {:fr "Le carré"
            :en "The square"
            :pl "Kwadrat"}
    :text {:fr "Voici un **carré** de côté 2. Sa surface vaut 2 × 2 = **4**."
           :en "Here is a **square** of side 2. Its area is 2 × 2 = **4**."
           :pl "Oto **kwadrat** o boku 2. Jego pole wynosi 2 × 2 = **4**."}
    :reveal #{:square}
    :focus #{:drawing}
    :draws [0 0]
    :look 1
    :say {:fr "Voici un carré de côté deux. Sa surface vaut deux fois deux, soit quatre."
          :en "Here is a square of side two. Its area is two times two, that is four."
          :pl "Oto kwadrat o boku dwa. Jego pole wynosi dwa razy dwa, czyli cztery."}
    :levels
    {:discovery
     {:text
      {:fr
       "Voici une **cible carrée**. Chaque côté mesure 2, donc sa surface vaut **4** : on pourrait y ranger 4 petits carreaux de 1 sur 1."
       :en
       "Here is a **square target**. Each side is 2 long, so its area is **4**: 4 small tiles of 1 by 1 would fit in it."
       :pl
       "Oto **kwadratowa tarcza**. Każdy bok ma długość 2, więc jej pole wynosi **4**: zmieściłyby się w niej 4 małe płytki 1 na 1."}
      :say
      {:fr
       "Voici une cible carrée. Chaque côté mesure deux, donc sa surface vaut quatre : on pourrait y ranger quatre petits carreaux de un sur un."
       :en
       "Here is a square target. Each side is two long, so its area is four: four small tiles of one by one would fit in it."
       :pl
       "Oto kwadratowa tarcza. Każdy bok ma długość dwa, więc jej pole wynosi cztery: zmieściłyby się w niej cztery małe płytki jeden na jeden."}}
     :expert
     {:text
      {:fr
       "Le domaine : le carré **[−1, 1]²**, d'aire **4**. Chaque tirage est un couple (x, y) de deux variables uniformes indépendantes sur [−1, 1]."
       :en
       "The domain: the square **[−1, 1]²**, of area **4**. Each draw is a pair (x, y) of two independent uniform variables on [−1, 1]."
       :pl
       "Dziedzina: kwadrat **[−1, 1]²** o polu **4**. Każde losowanie to para (x, y) dwóch niezależnych zmiennych o rozkładzie jednostajnym na [−1, 1]."}
      :say
      {:fr
       "Le domaine : le carré allant de moins un à un, d'aire quatre. Chaque tirage est un couple x, y de deux variables uniformes indépendantes entre moins un et un."
       :en
       "The domain: the square from minus one to one, of area four. Each draw is a pair x, y of two independent uniform variables between minus one and one."
       :pl
       "Dziedzina: kwadrat od minus jeden do jednego, o polu cztery. Każde losowanie to para iks, igrek dwóch niezależnych zmiennych o rozkładzie jednostajnym między minus jeden a jeden."}}}}
   {:id :circle
    :title {:fr "Le cercle"
            :en "The circle"
            :pl "Koło"}
    :text
    {:fr
     "Un **cercle** de rayon 1 est **inscrit** dans le carré : centré au milieu, il touche ses quatre côtés. Sa surface vaut π × 1 × 1 = **π**."
     :en
     "A **circle** of radius 1 is **inscribed** in the square: centered in the middle, it touches its four sides. Its area is π × 1 × 1 = **π**."
     :pl
     "**Koło** o promieniu 1 jest **wpisane** w kwadrat: ma ten sam środek i dotyka jego czterech boków. Jego pole wynosi π × 1 × 1 = **π**."}
    :reveal #{:circle}
    :focus #{:drawing}
    :draws [0 0]
    :look 1
    :say
    {:fr
     "Un cercle de rayon un est inscrit dans le carré : centré au milieu, il touche ses quatre côtés. Sa surface vaut pi fois un fois un, soit pi."
     :en
     "A circle of radius one is inscribed in the square: centered in the middle, it touches its four sides. Its area is pi times one times one, that is pi."
     :pl
     "Koło o promieniu jeden jest wpisane w kwadrat: ma ten sam środek i dotyka jego czterech boków. Jego pole wynosi pi razy jeden razy jeden, czyli pi."}
    :levels
    {:discovery
     {:text
      {:fr
       "Dans la cible, on dessine un **rond inscrit** : il touche les quatre bords. Sa surface vaut **π**, un peu plus de 3 : il couvre presque tout le carré, sauf les coins."
       :en
       "In the target, we draw an **inscribed round**: it touches the four sides. Its area is **π**, a bit more than 3: it covers most of the square, except the corners."
       :pl
       "W tarczy rysujemy **wpisane koło**: dotyka czterech brzegów. Jego pole wynosi **π**, trochę więcej niż 3: zajmuje prawie cały kwadrat, oprócz rogów."}
      :say
      {:fr
       "Dans la cible, on dessine un rond inscrit : il touche les quatre bords. Sa surface vaut pi, un peu plus de trois : il couvre presque tout le carré, sauf les coins."
       :en
       "In the target, we draw an inscribed round: it touches the four sides. Its area is pi, a bit more than three: it covers most of the square, except the corners."
       :pl
       "W tarczy rysujemy wpisane koło: dotyka czterech brzegów. Jego pole wynosi pi, trochę więcej niż trzy: zajmuje prawie cały kwadrat, oprócz rogów."}}
     :expert
     {:text
      {:fr
       "Le **disque unité** x² + y² < 1, inscrit dans le carré, d'aire **π**. Un tirage y tombe avec la probabilité **p = π/4**, le rapport des aires."
       :en
       "The **unit disc** x² + y² < 1, inscribed in the square, of area **π**. A draw lands in it with probability **p = π/4**, the ratio of the areas."
       :pl
       "**Koło jednostkowe** x² + y² < 1, wpisane w kwadrat, o polu **π**. Losowany punkt trafia w nie z prawdopodobieństwem **p = π/4**, równym stosunkowi pól."}
      :say
      {:fr
       "Le disque unité, x carré plus y carré inférieur à un, inscrit dans le carré, d'aire pi. Un tirage y tombe avec la probabilité p égale à pi sur quatre, le rapport des aires."
       :en
       "The unit disc, x squared plus y squared less than one, inscribed in the square, of area pi. A draw lands in it with probability p equal to pi over four, the ratio of the areas."
       :pl
       "Koło jednostkowe, iks kwadrat plus igrek kwadrat mniejsze od jednego, wpisane w kwadrat, o polu pi. Losowany punkt trafia w nie z prawdopodobieństwem p równym pi przez cztery, czyli stosunkowi pól."}}}}
   {:id :idea
    :title {:fr "L'idée"
            :en "The idea"
            :pl "Pomysł"}
    :text
    {:fr
     "Lançons des points au hasard dans le carré. La **part** de ceux qui tombent dans le cercle mesure la part du carré qu'il couvre. Multipliée par la **surface du carré**, 4, elle donne la **surface du cercle** : π."
     :en
     "Let us throw points at random in the square. The **share** of those falling in the circle measures the share of the square it covers. Multiplied by the **area of the square**, 4, it gives the **area of the circle**: π."
     :pl
     "Rzucajmy punkty losowo w kwadrat. **Część** punktów, które trafiają w koło, mówi, jaką część kwadratu ono zajmuje. Pomnożona przez **pole kwadratu**, 4, daje **pole koła**: π."}
    :reveal #{}
    :focus #{:drawing}
    :draws [0 0]
    :say
    {:fr
     "Lançons des points au hasard dans le carré. La part de ceux qui tombent dans le cercle mesure la part du carré qu'il couvre. Multipliée par la surface du carré, quatre, elle donne la surface du cercle : pi."
     :en
     "Let us throw points at random in the square. The share of those falling in the circle measures the share of the square it covers. Multiplied by the area of the square, four, it gives the area of the circle: pi."
     :pl
     "Rzucajmy punkty losowo w kwadrat. Część punktów, które trafiają w koło, mówi, jaką część kwadratu ono zajmuje. Pomnożona przez pole kwadratu, cztery, daje pole koła: pi."}
    :levels
    {:discovery
     {:text
      {:fr
       "Le rond prend une **part** de la cible : sa surface, π, sur les 4 de la cible, soit un peu plus des **trois quarts**. Lançons des fléchettes sans viser : elles tombent dans le rond **dans la même proportion**. Si 79 sur 100 y tombent, le rond couvre 79 % de la cible. Et 79 % de 4, ça fait 3,16 : presque **π** !"
       :en
       "The round takes up a **share** of the target: its area, π, out of the target's 4, a bit more than **three quarters**. Let us throw darts without aiming: they land in the round **in the same proportion**. If 79 out of 100 land in it, the round covers 79% of the target. And 79% of 4 is 3.16: almost **π**!"
       :pl
       "Koło zajmuje **część** tarczy: jego pole, π, z 4 całej tarczy, czyli trochę ponad **trzy czwarte**. Rzucajmy rzutki bez celowania: trafiają w koło **w tej samej proporcji**. Jeśli trafi 79 na 100, koło zajmuje 79% tarczy. A 79% z 4 to 3,16: prawie **π**!"}
      :say
      {:fr
       "Le rond prend une part de la cible : sa surface, pi, sur les quatre de la cible, soit un peu plus des trois quarts. Lançons des fléchettes sans viser : elles tombent dans le rond dans la même proportion. Si soixante-dix-neuf sur cent y tombent, le rond couvre soixante-dix-neuf pour cent de la cible. Et soixante-dix-neuf pour cent de quatre, ça fait trois virgule seize : presque pi !"
       :en
       "The round takes up a share of the target: its area, pi, out of the target's four, a bit more than three quarters. Let us throw darts without aiming: they land in the round in the same proportion. If seventy-nine out of a hundred land in it, the round covers seventy-nine percent of the target. And seventy-nine percent of four is three point one six: almost pi!"
       :pl
       "Koło zajmuje część tarczy: jego pole, pi, z czterech całej tarczy, czyli trochę ponad trzy czwarte. Rzucajmy rzutki bez celowania: trafiają w koło w tej samej proporcji. Jeśli trafi siedemdziesiąt dziewięć na sto, koło zajmuje siedemdziesiąt dziewięć procent tarczy. A siedemdziesiąt dziewięć procent z czterech to trzy przecinek szesnaście: prawie pi!"}}
     :expert
     {:text
      {:fr
       "L'indicatrice de x² + y² < 1 suit une loi de **Bernoulli** de paramètre p = π/4. Donc **4 p̂**, où p̂ est la proportion de succès, est un **estimateur sans biais** de π."
       :en
       "The indicator of x² + y² < 1 follows a **Bernoulli** law of parameter p = π/4. So **4 p̂**, where p̂ is the proportion of successes, is an **unbiased estimator** of π."
       :pl
       "Funkcja wskaźnikowa zdarzenia x² + y² < 1 ma rozkład **Bernoulliego** z parametrem p = π/4. Zatem **4 p̂**, gdzie p̂ to odsetek sukcesów, jest **nieobciążonym estymatorem** π."}
      :say
      {:fr
       "L'indicatrice de l'événement x carré plus y carré inférieur à un suit une loi de Bernoulli de paramètre pi sur quatre. Donc quatre fois la proportion de succès est un estimateur sans biais de pi."
       :en
       "The indicator of the event x squared plus y squared less than one follows a Bernoulli law of parameter pi over four. So four times the proportion of successes is an unbiased estimator of pi."
       :pl
       "Funkcja wskaźnikowa zdarzenia iks kwadrat plus igrek kwadrat mniejsze od jednego ma rozkład Bernoulliego z parametrem pi przez cztery. Zatem czterokrotność odsetka sukcesów jest nieobciążonym estymatorem pi."}}}}
   {:id :first-draw
    :title {:fr "Le premier tirage"
            :en "The first draw"
            :pl "Pierwsze losowanie"}
    :text
    {:fr
     "Premier **tirage** : un point tombe au hasard dans le carré. Le tableau donne sa **distance au centre** : moins de 1, il est dans le cercle. Il est **vert**."
     :en
     "First **draw**: a point falls at random in the square. The table gives its **distance to the center**: below 1, it is in the circle. It is **green**."
     :pl
     "Pierwsze **losowanie**: punkt spada losowo w kwadrat. Tabela podaje jego **odległość od środka**: mniej niż 1, więc jest w kole. Jest **zielony**."}
    :reveal #{:points :table}
    :focus #{:drawing :table}
    :draws [0 1]
    :look 1
    :draw-first? true
    :say
    {:fr
     "Premier tirage : un point tombe au hasard dans le carré. Le tableau donne sa distance au centre : moins de un, il est dans le cercle. Il est vert."
     :en
     "First draw: a point falls at random in the square. The table gives its distance to the center: below one, it is in the circle. It is green."
     :pl
     "Pierwsze losowanie: punkt spada losowo w kwadrat. Tabela podaje jego odległość od środka: mniej niż jeden, więc jest w kole. Jest zielony."}
    :levels
    {:discovery
     {:text
      {:fr
       "Première fléchette ! Elle tombe **dans le rond** : on la colorie en **vert**. Le tableau note sa distance au centre : moins de 1, c'est dans le rond."
       :en
       "First dart! It lands **in the round**: we color it **green**. The table writes down its distance to the center: less than 1 means in the round."
       :pl
       "Pierwsza rzutka! Trafia **w koło**: kolorujemy ją na **zielono**. Tabela zapisuje jej odległość od środka: mniej niż 1 oznacza, że jest w kole."}
      :say
      {:fr
       "Première fléchette ! Elle tombe dans le rond : on la colorie en vert. Le tableau note sa distance au centre : moins de un, c'est dans le rond."
       :en
       "First dart! It lands in the round: we color it green. The table writes down its distance to the center: less than one means in the round."
       :pl
       "Pierwsza rzutka! Trafia w koło: kolorujemy ją na zielono. Tabela zapisuje jej odległość od środka: mniej niż jeden oznacza, że jest w kole."}}
     :expert
     {:text
      {:fr
       "Premier tirage. Le tableau donne sa norme √(x² + y²) : inférieure à 1, c'est un **succès**, en vert."
       :en
       "First draw. The table gives its norm √(x² + y²): below 1, it is a **success**, in green."
       :pl
       "Pierwsze losowanie. Tabela podaje normę √(x² + y²): mniejsza od 1, to **sukces**, na zielono."}
      :say
      {:fr
       "Premier tirage. Le tableau donne sa distance au centre, la racine de x carré plus y carré : inférieure à un, c'est un succès, en vert."
       :en
       "First draw. The table gives its distance to the center, the square root of x squared plus y squared: below one, it is a success, in green."
       :pl
       "Pierwsze losowanie. Tabela podaje odległość od środka, pierwiastek z iks kwadrat plus igrek kwadrat: mniejsza od jednego, to sukces, na zielono."}}}}
   {:id :table-help
    :tutorial? true
    :title {:fr "Le tableau des tirages"
            :en "The table of draws"
            :pl "Tabela losowań"}
    :text
    {:fr
     "Le **tableau** garde les **derniers tirages**, le plus récent en haut. Pour chacun : son **numéro**, sa **distance au centre**, colorée en vert si dans le cercle et colorée en rouge si hors du cercle, puis le **nombre de verts et de rouges** jusque-là. La dernière colonne, π ≈, sera expliquée plus loin. Survolez une ligne pour la lire en clair, ou un point du dessin pour voir son tirage."
     :en
     "The **table** keeps the **last draws**, the latest on top. For each one: its **number**, its **distance to the center**, colored green if in the circle and colored red if out of it, then the **number of green and red points** so far. The last column, π ≈, is explained further on. Hover a row to read it in words, or a point of the drawing to see its draw."
     :pl
     "**Tabela** pokazuje **ostatnie losowania**, najnowsze na górze. Dla każdego: **numer**, **odległość od środka**, zielona, jeśli punkt jest w kole, i czerwona, jeśli jest poza nim, a potem **liczba zielonych i czerwonych** do tej pory. Ostatnią kolumnę, π ≈, wyjaśnimy później. Najedź na wiersz, aby przeczytać go słowami, lub na punkt rysunku, aby zobaczyć jego losowanie."}
    :reveal #{}
    :focus #{:table}
    :draws [1 1]
    :say
    {:fr
     "Le tableau garde les derniers tirages, le plus récent en haut. Pour chacun : son numéro, sa distance au centre, colorée en vert si dans le cercle et colorée en rouge si hors du cercle, puis le nombre de verts et de rouges jusque-là. La dernière colonne, pi environ, sera expliquée plus loin. Survolez une ligne pour la lire en clair, ou un point du dessin pour voir son tirage."
     :en
     "The table keeps the last draws, the latest on top. For each one: its number, its distance to the center, colored green if in the circle and colored red if out of it, then the number of green and red points so far. The last column, pi approximately, is explained further on. Hover a row to read it in words, or a point of the drawing to see its draw."
     :pl
     "Tabela pokazuje ostatnie losowania, najnowsze na górze. Dla każdego: numer, odległość od środka, zielona, jeśli punkt jest w kole, i czerwona, jeśli jest poza nim, a potem liczba zielonych i czerwonych do tej pory. Ostatnią kolumnę, pi w przybliżeniu, wyjaśnimy później. Najedź na wiersz, aby przeczytać go słowami, lub na punkt rysunku, aby zobaczyć jego losowanie."}}
   {:id :red-point
    :title {:fr "Un point rouge"
            :en "A red point"
            :pl "Czerwony punkt"}
    :text
    {:fr
     "Deuxième tirage : celui-ci tombe dans un coin. Sa distance au centre dépasse 1 : il est **hors du cercle**, il est **rouge**."
     :en
     "Second draw: this one falls in a corner. Its distance to the center is above 1: it is **out of the circle**, it is **red**."
     :pl
     "Drugie losowanie: ten punkt spada w róg. Jego odległość od środka przekracza 1: jest **poza kołem**, jest **czerwony**."}
    :reveal #{}
    :focus #{:drawing :table}
    :draws [1 2]
    :look 1
    :draw-first? true
    :say
    {:fr
     "Deuxième tirage : celui-ci tombe dans un coin. Sa distance au centre dépasse un : il est hors du cercle, il est rouge."
     :en
     "Second draw: this one falls in a corner. Its distance to the center is above one: it is out of the circle, it is red."
     :pl
     "Drugie losowanie: ten punkt spada w róg. Jego odległość od środka przekracza jeden: jest poza kołem, jest czerwony."}
    :levels
    {:discovery
     {:text
      {:fr
       "Deuxième fléchette : elle tombe dans un **coin**, hors du rond. On la colorie en **rouge**."
       :en "Second dart: it lands in a **corner**, outside the round. We color it **red**."
       :pl "Druga rzutka: trafia w **róg**, poza kołem. Kolorujemy ją na **czerwono**."}}
     :expert
     {:text {:fr "Deuxième tirage : norme supérieure à 1, c'est un **échec**, en rouge."
             :en "Second draw: norm above 1, it is a **failure**, in red."
             :pl "Drugie losowanie: norma większa od 1, to **porażka**, na czerwono."}
      :say {:fr "Deuxième tirage : distance au centre supérieure à un, c'est un échec, en rouge."
            :en "Second draw: distance to the center above one, it is a failure, in red."
            :pl
            "Drugie losowanie: odległość od środka większa od jednego, to porażka, na czerwono."}}}}
   {:id :controls
    :tutorial? true
    :title {:fr "À votre rythme"
            :en "At your own pace"
            :pl "We własnym tempie"}
    :text
    {:fr
     "Le **haut-parleur** change de mode : la voix lit et enchaîne les étapes, ou vous avancez avec **Suivant** et **Précédent**. Sur grand écran, un clic sur la **barre des étapes** mène où vous voulez. Pour aller plus loin, une **barre** apparaît en bas de l'écran : avancer d'**un seul tirage**, faire glisser le curseur, changer le rythme. Elle se replie ensuite en un onglet **⚙**, au même endroit."
     :en
     "The **loudspeaker** changes the mode: the voice reads the steps one after the other, or you go on with **Next** and **Previous**. On a wide screen, a click on the **bar of the steps** takes you anywhere. To go further, a **bar** appears at the bottom of the screen: move by **a single draw**, drag the slider, change the pace. It then folds to a **⚙** tab, at the same place."
     :pl
     "**Głośnik** zmienia tryb: głos czyta i przechodzi przez kolejne etapy albo przechodzisz dalej we własnym tempie, przyciskami **Dalej** i **Wstecz**. Na dużym ekranie kliknięcie **paska etapów** prowadzi, dokąd chcesz. Aby pójść dalej, na dole ekranu pojawia się **pasek**: przejdź o **jedno losowanie**, przesuń suwak, zmień tempo. Potem zwija się do zakładki **⚙** w tym samym miejscu."}
    :reveal #{}
    :focus #{:controls}
    :draws [2 2]
    :say
    {:fr
     "Le haut-parleur change de mode : la voix lit et enchaîne les étapes, ou vous avancez avec Suivant et Précédent. Sur grand écran, un clic sur la barre des étapes mène où vous voulez. Pour aller plus loin, une barre apparaît en bas de l'écran : avancer d'un seul tirage, faire glisser le curseur, changer le rythme. Elle se replie ensuite en un onglet, au même endroit."
     :en
     "The loudspeaker changes the mode: the voice reads the steps one after the other, or you go on with Next and Previous. On a wide screen, a click on the bar of the steps takes you anywhere. To go further, a bar appears at the bottom of the screen: move by a single draw, drag the slider, change the pace. It then folds to a tab, at the same place."
     :pl
     "Głośnik zmienia tryb: głos czyta i przechodzi przez kolejne etapy albo przechodzisz dalej we własnym tempie, przyciskami Dalej i Wstecz. Na dużym ekranie kliknięcie paska etapów prowadzi, dokąd chcesz. Aby pójść dalej, na dole ekranu pojawia się pasek: przejdź o jedno losowanie, przesuń suwak, zmień tempo. Potem zwija się do zakładki w tym samym miejscu."}
    :levels
    {:expert
     {:text
      {:fr
       "Sous le récit tourne une **simulation à événements discrets** : à chaque date, un événement lance une **fléchette**, et un **indicateur** compte les vertes et les rouges. La barre en bas de l'écran, qui se replie en un onglet **⚙**, la **pilote** : ▶ exécute l'événement suivant, ◀ revient à l'état précédent, gardé en mémoire, et glisser rejoue la simulation jusqu'à la date choisie. Toutes les fléchettes sortent d'un seul générateur, créé à partir d'une graine : tout est **reproductible**."
       :en
       "Under the story runs a **discrete-event simulation**: at each date, an event throws a **dart**, and an **indicator** counts the green and red ones. The bar at the bottom of the screen, which folds to a **⚙** tab, **drives** it: ▶ executes the next event, ◀ goes back to the previous state, kept in memory, and dragging replays the simulation up to the chosen date. All the darts come from a single generator, made from a seed: everything is **reproducible**."
       :pl
       "Pod opowieścią działa **symulacja zdarzeń dyskretnych**: w każdej chwili zdarzenie rzuca **rzutkę**, a **wskaźnik** liczy zielone i czerwone. Pasek na dole ekranu, zwijany do zakładki **⚙**, nią **steruje**: ▶ wykonuje następne zdarzenie, ◀ wraca do poprzedniego stanu, zachowanego w pamięci, a przesuwanie odtwarza symulację do wybranej chwili. Wszystkie rzutki pochodzą z jednego generatora, utworzonego z ziarna: wszystko jest **powtarzalne**."}
      :say
      {:fr
       "Sous le récit tourne une simulation à événements discrets : à chaque date, un événement lance une fléchette, et un indicateur compte les vertes et les rouges. La barre en bas de l'écran, qui se replie en un onglet, la pilote : la flèche de droite exécute l'événement suivant, celle de gauche revient à l'état précédent, gardé en mémoire, et glisser rejoue la simulation jusqu'à la date choisie. Toutes les fléchettes sortent d'un seul générateur, créé à partir d'une graine : tout est reproductible."
       :en
       "Under the story runs a discrete-event simulation: at each date, an event throws a dart, and an indicator counts the green and red ones. The bar at the bottom of the screen, which folds to a tab, drives it: the right arrow executes the next event, the left one goes back to the previous state, kept in memory, and dragging replays the simulation up to the chosen date. All the darts come from a single generator, made from a seed: everything is reproducible."
       :pl
       "Pod opowieścią działa symulacja zdarzeń dyskretnych: w każdej chwili zdarzenie rzuca rzutkę, a wskaźnik liczy zielone i czerwone. Pasek na dole ekranu, zwijany do zakładki, nią steruje: strzałka w prawo wykonuje następne zdarzenie, strzałka w lewo wraca do poprzedniego stanu, zachowanego w pamięci, a przesuwanie odtwarza symulację do wybranej chwili. Wszystkie rzutki pochodzą z jednego generatora, utworzonego z ziarna: wszystko jest powtarzalne."}}}}
   {:id :few-draws
    :title {:fr "Quelques tirages"
            :en "A few draws"
            :pl "Kilka losowań"}
    :text
    {:fr
     "Chaque tirage ajoute un point et une ligne au tableau. Personne ne peut prévoir où tombera le prochain : c'est le **hasard**."
     :en
     "Each draw adds a point and a row to the table. Nobody can tell where the next one will fall: that is **chance**."
     :pl
     "Każde losowanie dodaje punkt i wiersz w tabeli. Nikt nie może przewidzieć, gdzie spadnie następny: to **przypadek**."}
    :reveal #{}
    :focus #{:drawing :table}
    :draws [2 10]
    :levels
    {:discovery
     {:text
      {:fr
       "On continue. Personne ne peut deviner où tombera la prochaine fléchette : c'est le **hasard**. Au début, c'est un peu le **désordre**."
       :en
       "Let us go on. Nobody can guess where the next dart will land: that is **chance**. At first, it is a bit of a **mess**."
       :pl
       "Rzucajmy dalej. Nikt nie zgadnie, gdzie trafi następna rzutka: to **przypadek**. Na początku panuje lekki **bałagan**."}}
     :expert
     {:text
      {:fr
       "Les tirages sont **indépendants**. Pour n petit, l'estimateur ne prend que des valeurs de la forme **4k/n** : sa variance est énorme."
       :en
       "The draws are **independent**. For a small n, the estimator only takes values of the form **4k/n**: its variance is huge."
       :pl
       "Losowania są **niezależne**. Dla małego n estymator przyjmuje tylko wartości postaci **4k/n**: jego wariancja jest ogromna."}
      :say
      {:fr
       "Les tirages sont indépendants. Pour un petit nombre de tirages n, l'estimateur ne prend que des valeurs de la forme quatre k sur n : sa variance est énorme."
       :en
       "The draws are independent. For a small number of draws n, the estimator only takes values of the form four k over n: its variance is huge."
       :pl
       "Losowania są niezależne. Dla małej liczby losowań n estymator przyjmuje tylko wartości postaci cztery k przez n: jego wariancja jest ogromna."}}}}
   {:id :counter
    :title {:fr "Le compteur"
            :en "The counter"
            :pl "Licznik"}
    :text
    {:fr
     "Comptons. La **part des points verts**, multipliée par la **surface du carré**, 4, donne notre estimation de π. Avec si peu de points, elle est grossière, mais chaque tirage l'affine."
     :en
     "Let us count. The **share of green points**, multiplied by the **area of the square**, 4, gives our estimation of π. With so few points it is rough, but each draw refines it."
     :pl
     "Policzmy. **Część zielonych punktów**, pomnożona przez **pole kwadratu**, 4, daje nasze oszacowanie π. Przy tak małej liczbie punktów jest zgrubne, ale każde losowanie je poprawia."}
    :reveal #{:counter}
    :focus #{:counter :table}
    :draws [10 50]
    :look 1
    :draws-after 10
    :say
    {:fr
     "Comptons. La part des points verts, multipliée par la surface du carré, quatre, donne notre estimation de pi. Avec si peu de points, elle est grossière, mais chaque tirage l'affine."
     :en
     "Let us count. The share of green points, multiplied by the area of the square, four, gives our estimation of pi. With so few points it is rough, but each draw refines it."
     :pl
     "Policzmy. Część zielonych punktów, pomnożona przez pole kwadratu, cztery, daje nasze oszacowanie pi. Przy tak małej liczbie punktów jest zgrubne, ale każde losowanie je poprawia."}
    :levels
    {:discovery
     {:text
      {:fr
       "Comptons les fléchettes **vertes** et divisons par le total : c'est la part tombée dans le rond. Multipliée par 4, la surface de la cible, elle donne notre **estimation de π**. Après 10 fléchettes, 8 sont vertes : 8 sur 10, fois 4, ça fait **3,2**. Pas si loin de 3,14 ! Regarde-la bouger à chaque nouvelle fléchette."
       :en
       "Let us count the **green** darts and divide by the total: that is the share that fell in the round. Multiplied by 4, the area of the target, it gives our **estimation of π**. After 10 darts, 8 are green: 8 out of 10, times 4, makes **3.2**. Not so far from 3.14! Watch it move with each new dart."
       :pl
       "Policzmy **zielone** rzutki i podzielmy przez liczbę wszystkich: to część, która trafiła w koło. Pomnożona przez 4, pole tarczy, daje nasze **oszacowanie π**. Po 10 rzutkach 8 jest zielonych: 8 na 10, razy 4, to **3,2**. Całkiem blisko 3,14! Patrz, jak się zmienia z każdą nową rzutką."}
      :say
      {:fr
       "Comptons les fléchettes vertes et divisons par le total : c'est la part tombée dans le rond. Multipliée par quatre, la surface de la cible, elle donne notre estimation de pi. Après dix fléchettes, huit sont vertes : huit sur dix, fois quatre, ça fait trois virgule deux. Pas si loin de trois virgule quatorze ! Regarde-la bouger à chaque nouvelle fléchette."
       :en
       "Let us count the green darts and divide by the total: that is the share that fell in the round. Multiplied by four, the area of the target, it gives our estimation of pi. After ten darts, eight are green: eight out of ten, times four, makes three point two. Not so far from three point one four! Watch it move with each new dart."
       :pl
       "Policzmy zielone rzutki i podzielmy przez liczbę wszystkich: to część, która trafiła w koło. Pomnożona przez cztery, pole tarczy, daje nasze oszacowanie pi. Po dziesięciu rzutkach osiem jest zielonych: osiem na dziesięć, razy cztery, to trzy przecinek dwa. Całkiem blisko trzy przecinek czternaście! Patrz, jak się zmienia z każdą nową rzutką."}}
     :expert
     {:text
      {:fr
       "L'estimateur vaut **4k/n**, avec k succès sur n tirages. Son **écart-type** vaut 4·√(p(1 − p)/n) ≈ **1,64/√n** : environ 0,5 à n = 10."
       :en
       "The estimator is **4k/n**, with k successes out of n draws. Its **standard deviation** is 4·√(p(1 − p)/n) ≈ **1.64/√n**: about 0.5 at n = 10."
       :pl
       "Estymator wynosi **4k/n**, przy k sukcesach w n losowaniach. Jego **odchylenie standardowe** to 4·√(p(1 − p)/n) ≈ **1,64/√n**: około 0,5 przy n = 10."}
      :say
      {:fr
       "L'estimateur vaut quatre k sur n, avec k succès sur n tirages. Son écart-type vaut quatre fois la racine de p fois un moins p, sur n, soit environ un virgule six quatre sur racine de n : environ un demi pour dix tirages."
       :en
       "The estimator is four k over n, with k successes out of n draws. Its standard deviation is four times the square root of p times one minus p, over n, about one point six four over root n: about one half for ten draws."
       :pl
       "Estymator wynosi cztery k przez n, przy k sukcesach w n losowaniach. Jego odchylenie standardowe to cztery razy pierwiastek z p razy jeden minus p, przez n, czyli około jeden przecinek sześć cztery przez pierwiastek z n: około jednej drugiej przy dziesięciu losowaniach."}}}}
   {:id :chart-help
    :tutorial? true
    :title {:fr "Le graphique"
            :en "The chart"
            :pl "Wykres"}
    :text
    {:fr
     "Le **graphique** suit l'estimation au fil des tirages : à l'horizontale, le **nombre de tirages** ; à la verticale, l'**estimation de π** après chaque tirage. Les **pointillés orange** marquent la vraie valeur de π, la cible."
     :en
     "The **chart** follows the estimation draw after draw: horizontally, the **number of draws**; vertically, the **estimation of π** after each draw. The **orange dotted line** marks the true value of π, the target."
     :pl
     "**Wykres** śledzi oszacowanie losowanie po losowaniu: w poziomie **liczba losowań**, w pionie **oszacowanie π** po każdym losowaniu. **Pomarańczowa linia przerywana** oznacza prawdziwą wartość π, nasz cel."}
    :reveal #{:chart}
    :focus #{:chart}
    :draws [50 50]
    :look 1
    :say
    {:fr
     "Le graphique suit l'estimation au fil des tirages : à l'horizontale, le nombre de tirages ; à la verticale, l'estimation de pi après chaque tirage. Les pointillés orange marquent la vraie valeur de pi, la cible."
     :en
     "The chart follows the estimation draw after draw: horizontally, the number of draws; vertically, the estimation of pi after each draw. The orange dotted line marks the true value of pi, the target."
     :pl
     "Wykres śledzi oszacowanie losowanie po losowaniu: w poziomie liczba losowań, w pionie oszacowanie pi po każdym losowaniu. Pomarańczowa linia przerywana oznacza prawdziwą wartość pi, nasz cel."}}
   {:id :convergence
    :title {:fr "La convergence"
            :en "Convergence"
            :pl "Zbieżność"}
    :text
    {:fr
     "La courbe **zigzague** au début : quand il y a peu de tirages, chacun pèse lourd. Puis elle se calme et se rapproche des pointillés : l'estimation **converge** vers π."
     :en
     "The curve **zigzags** at first: with few draws, each one weighs a lot. Then it calms down and gets closer to the dotted line: the estimation **converges** to π."
     :pl
     "Krzywa na początku **skacze zygzakiem**: przy małej liczbie losowań każde dużo waży. Potem uspokaja się i zbliża do linii przerywanej: oszacowanie **zbiega** do π."}
    :reveal #{}
    :focus #{:chart}
    :draws [50 200]
    :levels
    {:discovery
     {:text
      {:fr
       "Notre courbe **saute dans tous les sens** au début : avec peu de fléchettes, chacune change beaucoup le résultat. Puis elle se **calme** et s'approche des pointillés, la vraie valeur de π."
       :en
       "Our curve **jumps all over** at first: with few darts, each one changes the result a lot. Then it **calms down** and gets closer to the dotted line, the true value of π."
       :pl
       "Nasza krzywa na początku **skacze we wszystkie strony**: przy małej liczbie rzutek każda bardzo zmienia wynik. Potem **uspokaja się** i zbliża do linii przerywanej, prawdziwej wartości π."}
      :say
      {:fr
       "Notre courbe saute dans tous les sens au début : avec peu de fléchettes, chacune change beaucoup le résultat. Puis elle se calme et s'approche des pointillés, la vraie valeur de pi."
       :en
       "Our curve jumps all over at first: with few darts, each one changes the result a lot. Then it calms down and gets closer to the dotted line, the true value of pi."
       :pl
       "Nasza krzywa na początku skacze we wszystkie strony: przy małej liczbie rzutek każda bardzo zmienia wynik. Potem uspokaja się i zbliża do linii przerywanej, prawdziwej wartości pi."}}
     :expert
     {:text
      {:fr
       "La courbe trace l'estimateur cumulé en fonction de n, π en pointillés. Par la **loi forte des grands nombres**, il converge presque sûrement vers π."
       :en
       "The curve plots the running estimator against n, π dotted. By the **strong law of large numbers**, it converges almost surely to π."
       :pl
       "Krzywa przedstawia skumulowany estymator w zależności od n, π linią przerywaną. Na mocy **mocnego prawa wielkich liczb** zbiega on prawie na pewno do π."}
      :say
      {:fr
       "La courbe trace l'estimateur cumulé en fonction du nombre de tirages, pi en pointillés. Par la loi forte des grands nombres, il converge presque sûrement vers pi."
       :en
       "The curve plots the running estimator against the number of draws, pi dotted. By the strong law of large numbers, it converges almost surely to pi."
       :pl
       "Krzywa przedstawia skumulowany estymator w zależności od liczby losowań, pi linią przerywaną. Na mocy mocnego prawa wielkich liczb zbiega on prawie na pewno do pi."}}}}
   {:id :confidence
    :title {:fr "La confiance"
            :en "Confidence"
            :pl "Pewność"}
    :text
    {:fr
     "La bande colorée est l'**intervalle de confiance à 95 %** : π s'y trouve 19 fois sur 20. Elle se resserre lentement : pour la diviser par deux, il faut **quatre fois plus** de tirages."
     :en
     "The colored band is the **95% confidence interval**: π lies in it 19 times out of 20. It narrows slowly: halving it takes **four times as many** draws."
     :pl
     "Kolorowy pas to **95-procentowy przedział ufności**: π leży w nim 19 razy na 20. Zwęża się powoli: aby zmniejszyć go o połowę, trzeba **cztery razy więcej** losowań."}
    :reveal #{:band}
    :focus #{:chart :counter}
    :draws [200 600]
    :look 1
    :say
    {:fr
     "La bande colorée est l'intervalle de confiance à quatre-vingt-quinze pour cent : pi s'y trouve dix-neuf fois sur vingt. Elle se resserre lentement : pour la diviser par deux, il faut quatre fois plus de tirages."
     :en
     "The colored band is the ninety-five percent confidence interval: pi lies in it nineteen times out of twenty. It narrows slowly: halving it takes four times as many draws."
     :pl
     "Kolorowy pas to dziewięćdziesięciopięcioprocentowy przedział ufności: pi leży w nim dziewiętnaście razy na dwadzieścia. Zwęża się powoli: aby zmniejszyć go o połowę, trzeba cztery razy więcej losowań."}
    :levels
    {:discovery
     {:text
      {:fr
       "La **bande** autour de la courbe, c'est notre **marge de doute**. Elle n'est pas dessinée au jugé : les mathématiciens savent calculer sa largeur. La vraie valeur est dans cet intervalle à 95 chances sur 100, et la bande **rétrécit** à mesure qu'on lance."
       :en
       "The **band** around the curve is our **margin of doubt**. It is not drawn by eye: mathematicians know how to compute its width. The true value is in this interval with 95 chances out of 100, and the band **shrinks** as we throw more."
       :pl
       "**Pas** wokół krzywej to nasz **margines wątpliwości**. Nie jest narysowany na oko: matematycy umieją obliczyć jego szerokość. Prawdziwa wartość leży w tym przedziale z szansą 95 na 100, a pas **zwęża się**, im więcej rzucamy."}}
     :expert
     {:text
      {:fr
       "La bande est l'**intervalle de confiance à 95 %** du théorème central limite : ± 1,96·σ/√n. Sa demi-largeur, environ **3,2/√n**, décroît en **O(1/√n)**."
       :en
       "The band is the **95% confidence interval** of the central limit theorem: ± 1.96·σ/√n. Its half-width, about **3.2/√n**, decreases in **O(1/√n)**."
       :pl
       "Pas to **95-procentowy przedział ufności** z centralnego twierdzenia granicznego: ± 1,96·σ/√n. Połowa jego szerokości, około **3,2/√n**, maleje jak **O(1/√n)**."}
      :say
      {:fr
       "La bande est l'intervalle de confiance à quatre-vingt-quinze pour cent donné par le théorème central limite : plus ou moins un virgule neuf six sigma sur racine de n. Sa demi-largeur, environ trois virgule deux sur racine de n, décroît comme un sur racine de n."
       :en
       "The band is the ninety-five percent confidence interval of the central limit theorem: plus or minus one point nine six sigma over root n. Its half-width, about three point two over root n, decreases as one over root n."
       :pl
       "Pas to dziewięćdziesięciopięcioprocentowy przedział ufności z centralnego twierdzenia granicznego: plus minus jeden przecinek dziewięć sześć sigma przez pierwiastek z n. Połowa jego szerokości, około trzy przecinek dwa przez pierwiastek z n, maleje jak jeden przez pierwiastek z n."}}}}
   {:id :decimals
    :title {:fr "Le prix d'une décimale"
            :en "The price of a decimal"
            :pl "Cena jednej cyfry po przecinku"}
    :text
    {:fr
     "Vers **4 000 tirages**, on peut affirmer que π commence par **3,1**. Chaque décimale de plus coûte **cent fois plus** de tirages : 3,14 en demanderait 400 000, et dix décimales 4 000 milliards de milliards. Le coût ne grandit pas, il **explose**."
     :en
     "Around **4,000 draws**, we can state that π starts with **3.1**. Each extra decimal costs **a hundred times more** draws: 3.14 would need 400,000, and ten decimals 4,000 billion billion. The cost does not grow, it **explodes**."
     :pl
     "Około **4000 losowań** pozwala stwierdzić, że π zaczyna się od **3,1**. Każda kolejna cyfra po przecinku kosztuje **sto razy więcej** losowań: 3,14 wymagałoby 400 000, a dziesięć cyfr 4000 miliardów miliardów. Koszt nie rośnie, on **eksploduje**."}
    :reveal #{}
    :focus #{}
    :draws [600 500000]
    :say
    {:fr
     "Vers quatre mille tirages, on peut affirmer que pi commence par trois virgule un. Chaque décimale de plus coûte cent fois plus de tirages : trois virgule quatorze en demanderait quatre cent mille, et dix décimales quatre mille milliards de milliards. Le coût ne grandit pas, il explose."
     :en
     "Around four thousand draws, we can state that pi starts with three point one. Each extra decimal costs a hundred times more draws: three point one four would need four hundred thousand, and ten decimals four thousand billion billion. The cost does not grow, it explodes."
     :pl
     "Około czterech tysięcy losowań pozwala stwierdzić, że pi zaczyna się od trzy przecinek jeden. Każda kolejna cyfra po przecinku kosztuje sto razy więcej losowań: trzy przecinek czternaście wymagałoby czterystu tysięcy, a dziesięć cyfr czterech tysięcy miliardów miliardów. Koszt nie rośnie, on eksploduje."}
    :levels
    {:discovery
     {:text
      {:fr
       "Vers quatre mille fléchettes, on tient le **3,1**. Pour **3,14**, il en faudrait cent fois plus. Et pour le chiffre suivant, encore cent fois plus : chaque chiffre coûte **cent fois plus** que le précédent. Pour 10 chiffres, il faudrait des milliers de milliards de milliards de fléchettes !"
       :en
       "Around four thousand darts, we hold **3.1**. For **3.14**, we would need a hundred times more. And for the next digit, a hundred times more again: each digit costs **a hundred times more** than the one before. For 10 digits, we would need thousands of billions of billions of darts!"
       :pl
       "Po około czterech tysiącach rzutek mamy **3,1**. Dla **3,14** trzeba by ich sto razy więcej. A dla następnej cyfry znowu sto razy więcej: każda cyfra kosztuje **sto razy więcej** niż poprzednia. Dla 10 cyfr trzeba by tysięcy miliardów miliardów rzutek!"}
      :say
      {:fr
       "Vers quatre mille fléchettes, on tient le trois virgule un. Pour trois virgule quatorze, il en faudrait cent fois plus. Et pour le chiffre suivant, encore cent fois plus : chaque chiffre coûte cent fois plus que le précédent. Pour dix chiffres, il faudrait des milliers de milliards de milliards de fléchettes !"
       :en
       "Around four thousand darts, we hold three point one. For three point one four, we would need a hundred times more. And for the next digit, a hundred times more again: each digit costs a hundred times more than the one before. For ten digits, we would need thousands of billions of billions of darts!"
       :pl
       "Po około czterech tysiącach rzutek mamy trzy przecinek jeden. Dla trzy przecinek czternaście trzeba by ich sto razy więcej. A dla następnej cyfry znowu sto razy więcej: każda cyfra kosztuje sto razy więcej niż poprzednia. Dla dziesięciu cyfr trzeba by tysięcy miliardów miliardów rzutek!"}}
     :expert
     {:text
      {:fr
       "La demi-largeur passe sous 0,05 vers n ≈ 4 000 : **3,1** est acquis. La convergence en O(1/√n) impose environ **4 × 10^(2d+1)** tirages pour d décimales : un coût **exponentiel** en la précision, soit 4 × 10²¹ tirages pour dix décimales."
       :en
       "The half-width drops below 0.05 around n ≈ 4,000: **3.1** is settled. The O(1/√n) convergence requires about **4 × 10^(2d+1)** draws for d decimals: a cost **exponential** in the precision, that is 4 × 10²¹ draws for ten decimals."
       :pl
       "Połowa szerokości spada poniżej 0,05 przy n ≈ 4000: **3,1** jest pewne. Zbieżność O(1/√n) wymaga około **4 × 10^(2d+1)** losowań dla d cyfr po przecinku: koszt **wykładniczy** względem dokładności, czyli 4 × 10²¹ losowań dla dziesięciu cyfr."}
      :say
      {:fr
       "La demi-largeur passe sous cinq centièmes vers quatre mille tirages : trois virgule un est acquis. La convergence en un sur racine de n impose environ quatre fois dix puissance deux d plus un tirages pour d décimales : un coût exponentiel en la précision, soit quatre mille milliards de milliards de tirages pour dix décimales."
       :en
       "The half-width drops below five hundredths around four thousand draws: three point one is settled. The one over root n convergence requires about four times ten to the power two d plus one draws for d decimals: a cost exponential in the precision, that is four thousand billion billion draws for ten decimals."
       :pl
       "Połowa szerokości spada poniżej pięciu setnych przy około czterech tysiącach losowań: trzy przecinek jeden jest pewne. Zbieżność jak jeden przez pierwiastek z n wymaga około cztery razy dziesięć do potęgi dwa d plus jeden losowań dla d cyfr po przecinku: koszt wykładniczy względem dokładności, czyli cztery tysiące miliardów miliardów losowań dla dziesięciu cyfr."}}}}
   {:id :by-hand
    :title {:fr "Contre un mathématicien"
            :en "Against a mathematician"
            :pl "Przeciw matematykowi"}
    :text
    {:fr
     "Vers 1610, **Ludolph van Ceulen** obtient **35 décimales** de π, à la main, au prix de longues années de calcul. Par tirages, il en faudrait environ 4 × 10⁷¹, bien plus que d'atomes sur Terre. À un milliard de milliards de tirages par seconde, le plus gros ordinateur du monde y passerait **10³⁶ fois l'âge de l'univers**."
     :en
     "Around 1610, **Ludolph van Ceulen** got **35 decimals** of π, by hand, after long years of calculation. By draws, we would need about 4 × 10⁷¹ of them, far more than there are atoms on Earth. At a billion billion draws a second, the largest computer in the world would spend **10³⁶ times the age of the universe** on it."
     :pl
     "Około 1610 roku **Ludolph van Ceulen** otrzymał **35 cyfr po przecinku** liczby π, ręcznie, po długich latach obliczeń. Losując, trzeba by około 4 × 10⁷¹ prób, znacznie więcej niż jest atomów na Ziemi. Przy miliardzie miliardów losowań na sekundę największy komputer świata potrzebowałby **10³⁶ razy tyle czasu, ile istnieje wszechświat**."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Vers seize cent dix, Ludolph van Ceulen obtient trente-cinq décimales de pi, à la main, au prix de longues années de calcul. Par tirages, il en faudrait environ quatre fois dix puissance soixante et onze, bien plus que d'atomes sur Terre. À un milliard de milliards de tirages par seconde, le plus gros ordinateur du monde y passerait dix puissance trente-six fois l'âge de l'univers."
     :en
     "Around sixteen ten, Ludolph van Ceulen got thirty-five decimals of pi, by hand, after long years of calculation. By draws, we would need about four times ten to the power seventy-one of them, far more than there are atoms on Earth. At a billion billion draws a second, the largest computer in the world would spend ten to the power thirty-six times the age of the universe on it."
     :pl
     "Około tysiąc sześćset dziesiątego roku Ludolph van Ceulen otrzymał trzydzieści pięć cyfr po przecinku liczby pi, ręcznie, po długich latach obliczeń. Losując, trzeba by około cztery razy dziesięć do potęgi siedemdziesiątej pierwszej prób, znacznie więcej niż jest atomów na Ziemi. Przy miliardzie miliardów losowań na sekundę największy komputer świata potrzebowałby dziesięć do potęgi trzydziestej szóstej razy tyle czasu, ile istnieje wszechświat."}
    :levels
    {:discovery
     {:text
      {:fr
       "Il y a plus de 400 ans, un mathématicien, **Ludolph van Ceulen**, a trouvé **35 chiffres** de π, à la main, avec beaucoup de patience. Avec nos fléchettes, il en faudrait plus qu'il n'y a d'atomes sur la Terre. Même l'ordinateur le plus rapide du monde ne finirait pas **avant la fin de l'univers**, et de très loin !"
       :en
       "More than 400 years ago, a mathematician, **Ludolph van Ceulen**, found **35 digits** of π, by hand, with a lot of patience. With our darts, we would need more than there are atoms on Earth. Even the fastest computer in the world would not finish **before the end of the universe**, far from it!"
       :pl
       "Ponad 400 lat temu matematyk **Ludolph van Ceulen** znalazł **35 cyfr** liczby π, ręcznie, z ogromną cierpliwością. Naszych rzutek trzeba by więcej, niż jest atomów na Ziemi. Nawet najszybszy komputer świata nie skończyłby **przed końcem wszechświata**, i to z ogromnym zapasem!"}
      :say
      {:fr
       "Il y a plus de quatre cents ans, un mathématicien, Ludolph van Ceulen, a trouvé trente-cinq chiffres de pi, à la main, avec beaucoup de patience. Avec nos fléchettes, il en faudrait plus qu'il n'y a d'atomes sur la Terre. Même l'ordinateur le plus rapide du monde ne finirait pas avant la fin de l'univers, et de très loin !"
       :en
       "More than four hundred years ago, a mathematician, Ludolph van Ceulen, found thirty-five digits of pi, by hand, with a lot of patience. With our darts, we would need more than there are atoms on Earth. Even the fastest computer in the world would not finish before the end of the universe, far from it!"
       :pl
       "Ponad czterysta lat temu matematyk Ludolph van Ceulen znalazł trzydzieści pięć cyfr liczby pi, ręcznie, z ogromną cierpliwością. Naszych rzutek trzeba by więcej, niż jest atomów na Ziemi. Nawet najszybszy komputer świata nie skończyłby przed końcem wszechświata, i to z ogromnym zapasem!"}}
     :expert
     {:text
      {:fr
       "Van Ceulen, vers 1610 : **35 décimales** par la méthode d'Archimède, avec un polygone de 2⁶² côtés. Monte-Carlo demanderait n ≈ 4 × 10⁷¹ tirages ; à 10¹⁸ tirages par seconde, environ **4 × 10⁵³ s**, soit 10³⁶ fois l'âge de l'univers."
       :en
       "Van Ceulen, around 1610: **35 decimals** by Archimedes' method, with a polygon of 2⁶² sides. Monte Carlo would need n ≈ 4 × 10⁷¹ draws; at 10¹⁸ draws a second, about **4 × 10⁵³ s**, that is 10³⁶ times the age of the universe."
       :pl
       "Van Ceulen, około 1610 roku: **35 cyfr po przecinku** metodą Archimedesa, z wielokątem o 2⁶² bokach. Monte Carlo wymagałoby n ≈ 4 × 10⁷¹ losowań; przy 10¹⁸ losowań na sekundę to około **4 × 10⁵³ s**, czyli 10³⁶ razy wiek wszechświata."}
      :say
      {:fr
       "Van Ceulen, vers seize cent dix : trente-cinq décimales par la méthode d'Archimède, avec un polygone de deux puissance soixante-deux côtés. Monté Carlo demanderait environ quatre fois dix puissance soixante et onze tirages ; à dix puissance dix-huit tirages par seconde, environ quatre fois dix puissance cinquante-trois secondes, soit dix puissance trente-six fois l'âge de l'univers."
       :en
       "Van Ceulen, around sixteen ten: thirty-five decimals by Archimedes' method, with a polygon of two to the power sixty-two sides. Monte Carlo would need about four times ten to the power seventy-one draws; at ten to the power eighteen draws a second, about four times ten to the power fifty-three seconds, that is ten to the power thirty-six times the age of the universe."
       :pl
       "Van Ceulen, około tysiąc sześćset dziesiątego roku: trzydzieści pięć cyfr po przecinku metodą Archimedesa, z wielokątem o liczbie boków dwa do potęgi sześćdziesiątej drugiej. Monte Carlo wymagałoby około cztery razy dziesięć do potęgi siedemdziesiątej pierwszej losowań; przy dziesięć do potęgi osiemnastej losowań na sekundę to około cztery razy dziesięć do potęgi pięćdziesiątej trzeciej sekund, czyli dziesięć do potęgi trzydziestej szóstej razy wiek wszechświata."}}}}
   {:id :all-digits
    :title {:fr "Tous les chiffres connus"
            :en "All the known digits"
            :pl "Wszystkie znane cyfry"}
    :text
    {:fr
     "Aujourd'hui, on connaît **314 000 milliards** de décimales de π, calculées par des formules (record de 2025). Par tirages, le seul **nombre** de tirages nécessaires compte environ 628 000 milliards de chiffres : l'écrire, à un chiffre par seconde, prendrait **20 millions d'années**."
     :en
     "Today, **314 trillion** decimals of π are known, computed with formulas (2025 record). By draws, the mere **number** of draws needed has about 628 trillion digits: writing it down, at one digit a second, would take **20 million years**."
     :pl
     "Dziś znamy **314 bilionów** cyfr π po przecinku, obliczonych ze wzorów (rekord z 2025 roku). Sama **liczba** potrzebnych losowań ma około 628 bilionów cyfr: zapisanie jej, po jednej cyfrze na sekundę, zajęłoby **20 milionów lat**."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Aujourd'hui, on connaît trois cent quatorze mille milliards de décimales de pi, calculées par des formules, record de deux mille vingt-cinq. Par tirages, le seul nombre de tirages nécessaires compte environ six cent vingt-huit mille milliards de chiffres : l'écrire, à un chiffre par seconde, prendrait vingt millions d'années."
     :en
     "Today, three hundred and fourteen trillion decimals of pi are known, computed with formulas, a twenty twenty-five record. By draws, the mere number of draws needed has about six hundred and twenty-eight trillion digits: writing it down, at one digit a second, would take twenty million years."
     :pl
     "Dziś znamy trzysta czternaście bilionów cyfr pi po przecinku, obliczonych ze wzorów, rekord z dwa tysiące dwudziestego piątego roku. Sama liczba potrzebnych losowań ma około sześciuset dwudziestu ośmiu bilionów cyfr: zapisanie jej, po jednej cyfrze na sekundę, zajęłoby dwadzieścia milionów lat."}
    :levels
    {:discovery
     {:text
      {:fr
       "Aujourd'hui, les ordinateurs connaissent **314 000 milliards** de chiffres de π, grâce à des formules très malignes. Avec des fléchettes ? Le nombre de lancers nécessaires est si grand que, rien que pour l'**écrire**, à un chiffre par seconde, il faudrait **20 millions d'années** !"
       :en
       "Today, computers know **314 trillion** digits of π, thanks to very clever formulas. With darts? The number of throws needed is so large that just **writing it down**, at one digit a second, would take **20 million years**!"
       :pl
       "Dziś komputery znają **314 bilionów** cyfr π, dzięki bardzo sprytnym wzorom. A z rzutkami? Liczba potrzebnych rzutów jest tak wielka, że samo jej **zapisanie**, po jednej cyfrze na sekundę, zajęłoby **20 milionów lat**!"}
      :say
      {:fr
       "Aujourd'hui, les ordinateurs connaissent trois cent quatorze mille milliards de chiffres de pi, grâce à des formules très malignes. Avec des fléchettes ? Le nombre de lancers nécessaires est si grand que, rien que pour l'écrire, à un chiffre par seconde, il faudrait vingt millions d'années !"
       :en
       "Today, computers know three hundred and fourteen trillion digits of pi, thanks to very clever formulas. With darts? The number of throws needed is so large that just writing it down, at one digit a second, would take twenty million years!"
       :pl
       "Dziś komputery znają trzysta czternaście bilionów cyfr pi, dzięki bardzo sprytnym wzorom. A z rzutkami? Liczba potrzebnych rzutów jest tak wielka, że samo jej zapisanie, po jednej cyfrze na sekundę, zajęłoby dwadzieścia milionów lat!"}}
     :expert
     {:text
      {:fr
       "Record de 2025 : **3,14 × 10¹⁴** décimales, par la formule des Chudnovsky, qui en gagne environ 14 par terme. Monte-Carlo demanderait 4 × 10^(6,28 × 10¹⁴ + 1) tirages : l'exposant seul a 15 chiffres. Convergence **exponentielle** d'un côté, en **O(1/√n)** de l'autre."
       :en
       "2025 record: **3.14 × 10¹⁴** decimals, by the Chudnovsky formula, which gains about 14 per term. Monte Carlo would need 4 × 10^(6.28 × 10¹⁴ + 1) draws: the exponent alone has 15 digits. **Exponential** convergence on one side, **O(1/√n)** on the other."
       :pl
       "Rekord z 2025 roku: **3,14 × 10¹⁴** cyfr po przecinku, ze wzoru braci Chudnovsky, który daje około 14 cyfr na wyraz. Monte Carlo wymagałoby 4 × 10^(6,28 × 10¹⁴ + 1) losowań: sam wykładnik ma 15 cyfr. Zbieżność **wykładnicza** z jednej strony, **O(1/√n)** z drugiej."}
      :say
      {:fr
       "Record de deux mille vingt-cinq : trois virgule un quatre fois dix puissance quatorze décimales, par la formule des Chudnovsky, qui en gagne environ quatorze par terme. Monté Carlo demanderait un nombre de tirages dont l'exposant seul a quinze chiffres. Convergence exponentielle d'un côté, en un sur racine de n de l'autre."
       :en
       "Twenty twenty-five record: three point one four times ten to the power fourteen decimals, by the Chudnovsky formula, which gains about fourteen per term. Monte Carlo would need a number of draws whose exponent alone has fifteen digits. Exponential convergence on one side, one over root n on the other."
       :pl
       "Rekord z dwa tysiące dwudziestego piątego roku: trzy przecinek jeden cztery razy dziesięć do potęgi czternastej cyfr po przecinku, ze wzoru braci Chudnovsky, który daje około czternastu cyfr na wyraz. Monte Carlo wymagałoby liczby losowań, której sam wykładnik ma piętnaście cyfr. Zbieżność wykładnicza z jednej strony, jak jeden przez pierwiastek z n z drugiej."}}}}
   {:id :industry
    :title {:fr "Vers l'industrie"
            :en "Towards industry"
            :pl "W stronę przemysłu"}
    :text
    {:fr
     "Pour π, on a mieux que Monte-Carlo, alors on s'en sert. Sa force est ailleurs : il **marche toujours**, quel que soit le problème. Or, pour les problèmes de la vie réelle, un atelier avec ses pannes, une chaîne logistique avec ses retards, on n'a souvent **pas mieux**. En les simulant des milliers de fois, Monte-Carlo fait comprendre l'**impact** de ces aléas sur les délais et les coûts."
     :en
     "For π, we have better than Monte Carlo, so we use it. Its strength lies elsewhere: it **always works**, whatever the problem. And for real-life problems, a workshop with its failures, a supply chain with its delays, we often have **nothing better**. Simulating them thousands of times, Monte Carlo shows the **impact** of these hazards on lead times and costs."
     :pl
     "Dla π mamy coś lepszego niż Monte Carlo, więc z tego korzystamy. Siła tej metody leży gdzie indziej: **działa zawsze**, bez względu na problem. A dla problemów z prawdziwego życia, warsztatu z awariami, łańcucha dostaw z opóźnieniami, często nie mamy **nic lepszego**. Symulując je tysiące razy, Monte Carlo pokazuje **wpływ** tych zakłóceń na terminy i koszty."}
    :reveal #{}
    :focus #{}
    :draws [500000 500000]
    :say
    {:fr
     "Pour pi, on a mieux que Monté Carlo, alors on s'en sert. Sa force est ailleurs : il marche toujours, quel que soit le problème. Or, pour les problèmes de la vie réelle, un atelier avec ses pannes, une chaîne logistique avec ses retards, on n'a souvent pas mieux. En les simulant des milliers de fois, Monté Carlo fait comprendre l'impact de ces aléas sur les délais et les coûts."
     :en
     "For pi, we have better than Monte Carlo, so we use it. Its strength lies elsewhere: it always works, whatever the problem. And for real-life problems, a workshop with its failures, a supply chain with its delays, we often have nothing better. Simulating them thousands of times, Monte Carlo shows the impact of these hazards on lead times and costs."
     :pl
     "Dla pi mamy coś lepszego niż Monte Carlo, więc z tego korzystamy. Siła tej metody leży gdzie indziej: działa zawsze, bez względu na problem. A dla problemów z prawdziwego życia, warsztatu z awariami, łańcucha dostaw z opóźnieniami, często nie mamy nic lepszego. Symulując je tysiące razy, Monte Carlo pokazuje wpływ tych zakłóceń na terminy i koszty."}
    :levels
    {:discovery
     {:text
      {:fr
       "Pour π, on a mieux que des fléchettes, alors on s'en sert. Mais la grande force de **Monte-Carlo**, c'est qu'il **marche toujours**, quel que soit le problème. Combien de camions pour livrer à temps ? Que se passe-t-il si une machine tombe en panne ? Pour ces questions de la vraie vie, on n'a souvent **rien de mieux**. On fait vivre la situation des milliers de fois, avec ses imprévus, et on comprend ce qu'ils changent."
       :en
       "For π, we have better than darts, so we use it. But the great strength of **Monte Carlo** is that it **always works**, whatever the problem. How many trucks to deliver on time? What if a machine breaks down? For these real-life questions, we often have **nothing better**. We play the situation thousands of times, with its surprises, and we understand what they change."
       :pl
       "Dla π mamy coś lepszego niż rzutki, więc z tego korzystamy. Ale wielką siłą **Monte Carlo** jest to, że **działa zawsze**, bez względu na problem. Ile ciężarówek trzeba, by dostarczyć na czas? Co się stanie, gdy zepsuje się maszyna? Na takie pytania z prawdziwego życia często nie mamy **nic lepszego**. Odgrywamy sytuację tysiące razy, z jej niespodziankami, i rozumiemy, co one zmieniają."}
      :say
      {:fr
       "Pour pi, on a mieux que des fléchettes, alors on s'en sert. Mais la grande force de Monté Carlo, c'est qu'il marche toujours, quel que soit le problème. Combien de camions pour livrer à temps ? Que se passe-t-il si une machine tombe en panne ? Pour ces questions de la vraie vie, on n'a souvent rien de mieux. On fait vivre la situation des milliers de fois, avec ses imprévus, et on comprend ce qu'ils changent."
       :en
       "For pi, we have better than darts, so we use it. But the great strength of Monte Carlo is that it always works, whatever the problem. How many trucks to deliver on time? What if a machine breaks down? For these real-life questions, we often have nothing better. We play the situation thousands of times, with its surprises, and we understand what they change."
       :pl
       "Dla pi mamy coś lepszego niż rzutki, więc z tego korzystamy. Ale wielką siłą Monte Carlo jest to, że działa zawsze, bez względu na problem. Ile ciężarówek trzeba, by dostarczyć na czas? Co się stanie, gdy zepsuje się maszyna? Na takie pytania z prawdziwego życia często nie mamy nic lepszego. Odgrywamy sytuację tysiące razy, z jej niespodziankami, i rozumiemy, co one zmieniają."}}
     :expert
     {:text
      {:fr
       "Pour π, des méthodes à convergence exponentielle existent : on les préfère. La force de Monte-Carlo est sa **généralité** : il estime toute espérance qu'on sait simuler, sans hypothèse de régularité, en O(1/√n) quelle que soit la dimension. Pour les systèmes réels, sans forme fermée, il est souvent **la seule méthode** et quantifie l'**impact** des aléas sur les indicateurs."
       :en
       "For π, methods with exponential convergence exist: we prefer them. The strength of Monte Carlo is its **generality**: it estimates any expectation we can simulate, with no regularity assumption, in O(1/√n) whatever the dimension. For real systems, with no closed form, it is often **the only method**, and it quantifies the **impact** of hazards on the indicators."
       :pl
       "Dla π istnieją metody o zbieżności wykładniczej: wolimy je. Siłą Monte Carlo jest **ogólność**: szacuje każdą wartość oczekiwaną, którą umiemy symulować, bez założeń o regularności, w O(1/√n) niezależnie od wymiaru. Dla rzeczywistych systemów, bez postaci zamkniętej, to często **jedyna metoda**, która mierzy **wpływ** zakłóceń na wskaźniki."}
      :say
      {:fr
       "Pour pi, des méthodes à convergence exponentielle existent : on les préfère. La force de Monté Carlo est sa généralité : il estime toute espérance qu'on sait simuler, sans hypothèse de régularité, en un sur racine de n quelle que soit la dimension. Pour les systèmes réels, sans forme fermée, il est souvent la seule méthode, et quantifie l'impact des aléas sur les indicateurs."
       :en
       "For pi, methods with exponential convergence exist: we prefer them. The strength of Monte Carlo is its generality: it estimates any expectation we can simulate, with no regularity assumption, in one over root n whatever the dimension. For real systems, with no closed form, it is often the only method, and it quantifies the impact of hazards on the indicators."
       :pl
       "Dla pi istnieją metody o zbieżności wykładniczej: wolimy je. Siłą Monte Carlo jest ogólność: szacuje każdą wartość oczekiwaną, którą umiemy symulować, bez założeń o regularności, jak jeden przez pierwiastek z n, niezależnie od wymiaru. Dla rzeczywistych systemów, bez postaci zamkniętej, to często jedyna metoda, która mierzy wpływ zakłóceń na wskaźniki."}}}}])

(def story
  "The story of the demonstrator, in the format of `auto-sim.story`: its introduction, its scenes, in French, English and Polish, at three levels of
  reading, the first one, needing nothing to know, proposed at the start (#79); π is read pi."
  {:intro
   {:title {:fr "La simulation, expliquée avec des fléchettes"
            :en "Simulation, explained with darts"
            :pl "Symulacja wyjaśniona rzutkami"}
    :text
    {:fr
     "Avant de changer une usine ou un entrepôt, l'industrie l'essaie sur ordinateur : c'est la **simulation**. Voici comment ça marche, avec un jouet : des **fléchettes** lancées au hasard pour trouver le nombre **π**."
     :en
     "Before changing a factory or a warehouse, industry tries it out on a computer: that is **simulation**. Here is how it works, with a toy: **darts** thrown at random to find the number **π**."
     :pl
     "Zanim zmieni się fabrykę lub magazyn, przemysł wypróbowuje zmianę na komputerze: to **symulacja**. Oto jak to działa, na zabawce: **rzutki** rzucane losowo, by znaleźć liczbę **π**."}}
   :scenes scenes
   :langs [:fr :en :pl]
   :levels [:discovery :school :expert]
   :default-level :discovery
   :say-as {"π" "pi"}})

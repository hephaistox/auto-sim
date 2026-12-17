(ns auto-sim.demo.montecarlo
  "Monte-Carlo demonstrator: estimation of π (#47).

  A replication is one draw, one point of the square of side 2 centered on the origin; it is green when its distance
  to the center is less than 1, inside the circle of radius 1, red otherwise. The proportion of green points times 4
  estimates π: the convergence is read from one replication to the next.

  The simulation runs without any display: it is the replications of `auto-sim.replications`, piloted by
  `auto-sim.engine.pilot`; the screen (`auto-sim.demo.montecarlo-ui`) only reads it.

  The story is told in slices, each attached to a range of replications, in French and in English.

  This is the delivered version, drawing with auto-opti. A version written from scratch, with no auto-sim nor
  auto-opti, is its reference, test and documentation: `test/demo/cljc/auto_sim/demo/montecarlo_scratch_test.cljc`."
  (:require
   [auto-opti.maths       :as opt-maths]
   [auto-sim              :as-alias sim]
   [auto-sim.alea         :as sim-alea]
   [auto-sim.replications :as sim-replications]))

(def master-seed
  "The master seed of the demonstrator."
  #uuid "3a0c7f52-9c1e-4d1b-8d0e-5f6a2b7c9e14")

(def n-max "Number of replications of the demonstrator." 1000)

(defn draw-point
  "The replication of `seed`: a point drawn uniformly in the square `[-1, 1[²`."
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

(defn model
  "The initial snapshot running `n` replications (default [[n-max]]) from `seed` (default [[master-seed]])."
  ([] (model master-seed n-max))
  ([seed n] (sim-replications/model draw-point seed n)))

(defn points
  "The points drawn in `snapshot`, in the order of the replications."
  [snapshot]
  (mapv ::sim/result (sim-replications/replications snapshot)))

(defn estimates
  "For each of the `points`, the estimation of π with the points up to it: the cumulated mean of 4 for a point in the
  circle and 0 outside, with its 95% confidence interval."
  [points]
  (sim-replications/convergence (map #(if (::in? %) 4.0 0.0) points)))

;; ********************************************************************************
;; Story
;; ********************************************************************************

(def story
  "The slices of the story: the first replication of each one, its title and text in French and English. A slice
  lasts until the first replication of the next one."
  [{:from 0
    :title {:fr "Un tirage"
            :en "One draw"}
    :text
    {:fr
     "On lance des points au hasard dans un carré de côté 2. Au centre, un cercle de rayon 1. Chaque point est un tirage : vert s'il tombe dans le cercle, rouge sinon. Le dernier point est entouré ; les plus anciens s'estompent."
     :en
     "Points are thrown at random in a square of side 2. In its center, a circle of radius 1. Each point is one draw: green if it falls in the circle, red otherwise. The last point is circled; the older ones fade away."}}
   {:from 10
    :title {:fr "Une estimation de π"
            :en "An estimation of π"}
    :text
    {:fr
     "Le cercle couvre π/4 de la surface du carré. La proportion de points verts, multipliée par 4, estime donc π. Dès le premier tirage on a une estimation : 0 ou 4. Elle est mauvaise, mais c'est la meilleure dont on dispose ; chaque tirage l'affine."
     :en
     "The circle covers π/4 of the square. The share of green points, times 4, thus estimates π. From the first draw there is an estimation: 0 or 4. It is poor, but it is the best one at hand; each draw refines it."}}
   {:from 50
    :title {:fr "La convergence"
            :en "Convergence"}
    :text
    {:fr
     "Le graphique suit l'estimation après chaque tirage. Elle zigzague au début, puis s'aplatit et se rapproche des pointillés, la vraie valeur de π. Personne ne sait où tombera le prochain point, mais la moyenne d'un grand nombre de tirages est prévisible."
     :en
     "The chart follows the estimation after each draw. It zigzags at first, then flattens and gets close to the dotted line, the true value of π. Nobody knows where the next point will fall, yet the mean of many draws is predictable."}}
   {:from 200
    :title {:fr "Les réplications"
            :en "Replications"}
    :text
    {:fr
     "Chaque tirage est une réplication, avec sa propre graine : la rejouer redonne le même point. La bande grise est l'intervalle de confiance à 95 % : large au début, elle se resserre comme un entonnoir couché. Pour la diviser par deux, il faut quatre fois plus de réplications."
     :en
     "Each draw is a replication, with its own seed: replaying it gives the same point. The grey band is the 95% confidence interval: wide at first, it narrows like a funnel lying down. Halving it takes four times as many replications."}}
   {:from 600
    :title {:fr "Vers l'industrie"
            :en "Towards industry"}
    :text
    {:fr
     "Remplacez le point par une journée d'atelier simulée : pannes, arrivées et durées tirées au hasard. Chaque réplication rend un délai ou un coût ; leur moyenne et son intervalle de confiance estiment ce délai ou ce coût, comme ici π."
     :en
     "Replace the point by a simulated day of a workshop: failures, arrivals and durations drawn at random. Each replication gives a lead time or a cost; their mean and its confidence interval estimate that lead time or cost, as π here."}}])

(defn slice-index
  "Index in [[story]] of the slice shown after `n` replications."
  [n]
  (or (last (keep-indexed (fn [i {:keys [from]}] (when (<= from n) i)) story)) 0))

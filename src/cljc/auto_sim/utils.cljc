(ns auto-sim.utils
  "Petits utilitaires repris d'auto-core (anciens `automaton-core.utils.sequences` / `.map`),
  qui ont été retirés/restructurés dans l'auto-core actuel. Reconstruits ici à partir de leur
  usage dans auto-sim — À VÉRIFIER si leur comportement doit coller exactement à l'ancien
  auto-core (cf. historique d'auto-core).")

(defn maps-to-key
  "Indexe une collection de maps par la valeur de la clé `k` : `{(get m k) m, …}`.
  (ex-`automaton-core.utils.map/maps-to-key`)"
  [maps k]
  (into {} (map (fn [m] [(get m k) m])) maps))

(defn concat-at
  "Dans la séquence `coll`, remplace l'élément marqueur `marker` par les éléments de `insertion`
  (splice). (ex-`automaton-core.utils.sequences/concat-at`)"
  [coll marker insertion]
  (mapcat (fn [x] (if (= x marker) insertion [x])) coll))

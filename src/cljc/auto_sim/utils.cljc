(ns auto-sim.utils
  "Petits utilitaires repris tels quels de l'ancien automaton-core 1.6.4 (`automaton-core.utils.map` et
  `automaton-core.utils.sequences`), retirés de l'auto-core actuel.")

(defn maps-to-key
  "`maps` is a list of map which value matching key `k` is used as a key to store the map as a value.
  (ex-`automaton-core.utils.map/maps-to-key`)"
  [maps k]
  (->> (for [m maps] [(get m k) m])
       (filter (comp some? first))
       (into {})))

(defn- positions
  "Indexes of the elements of `coll` matching `pred`."
  [pred coll]
  (keep-indexed (fn [idx x] (when (pred x) idx)) coll))

(defn concat-at
  "Concatenate sequences `x` and `y`, `y` is inserted at position `kw`.
  If `kw` not found, `y` is concatenated at the end of `x`.
  (ex-`automaton-core.utils.sequences/concat-at`)"
  [x kw y]
  (if-let [i (first (positions #{kw} x))]
    (concat (take i x) y (drop (inc i) x))
    (concat x y)))

(defn keys->sequence-number
  "Return a map associating a key of the map `m` with a number, numbered from 1 to n.
  (ex-`automaton-core.utils.map/keys->sequence-number`)"
  [m]
  (zipmap (keys (into {} m)) (iterate inc 1)))

(defn translate-keys
  "Translate keys of map `m` thanks to the `translation`.
  (ex-`automaton-core.utils.map/translate-keys`)"
  [m translation]
  (->> m
       (map (fn [[k v]] [(get translation k k) v]))
       (into {})))

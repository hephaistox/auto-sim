(ns auto-sim.ui.draws-table-test
  (:require
   [auto-sim.ui.draws-table :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- elements
  "The elements of `hiccup` of this `tag`."
  [tag hiccup]
  (filter #(and (vector? %) (= tag (first %))) (tree-seq coll? seq hiccup)))

(defn- texts
  "The strings and numbers shown by `hiccup`, not those of its attributes."
  [hiccup]
  (cond
    (or (string? hiccup) (number? hiccup)) [hiccup]
    (vector? hiccup) (mapcat texts (if (map? (second hiccup)) (drop 2 hiccup) (rest hiccup)))
    (seq? hiccup) (mapcat texts hiccup)
    :else []))

(def ^:private columns
  [{:title "#"
    :value inc
    :total 5}
   {:title "square"
    :value #(* % %)
    :total "total"
    :label? true}])

(defn- rows-of
  "The texts of each row of the body of `table`."
  [table]
  (->> table
       (elements :tbody)
       first
       (elements :tr)
       (mapv #(vec (texts %)))))

(deftest draws-table-test
  (let [table (sut/draws-table {:n 5
                                :rows 3
                                :columns columns})]
    (is (= ["#" "square"] (texts (first (elements :thead table)))))
    (is (= [[5 16] [4 9] [3 4]] (rows-of table)) "The last rows, the newest first")
    (is (= [5 "total"] (texts (first (elements :tfoot table))))))
  (is (= [[2 1] [1 0] ["\u00a0"] ["\u00a0"]]
         (rows-of (sut/draws-table {:n 2
                                    :rows 4
                                    :columns columns})))
      "Empty rows keep the height")
  (is (empty? (elements :tfoot
                        (sut/draws-table {:n 5
                                          :rows 3
                                          :columns (mapv #(dissoc % :total) columns)})))
      "No totals")
  (let [table #(sut/draws-table {:n 5
                                 :rows 3
                                 :columns columns
                                 :hovered %
                                 :hovered-top 40
                                 :detail (fn [i] [:p (str "told " i)])})]
    (is (some #{"told 3"} (texts (table 3))) "The iteration hovered told")
    (is (not-any? #(re-find #"told" (str %)) (texts (table nil))) "Nothing told without hover"))
  (is (= [nil "20%"]
         (->> (sut/draws-table {:n 5
                                :rows 3
                                :columns (assoc-in columns [1 :width] "20%")})
              (elements :th)
              (map #(get-in % [1 :style :width]))))
      "The widths given"))

(deftest keyboard-test
  (let [calls (atom [])
        buttons (fn [options]
                  (->> (merge {:n 5
                               :rows 3
                               :columns columns}
                              options)
                       sut/draws-table
                       (elements :button)))
        shown {:detail (fn [i] [:p i])
               :detail-label "Details"
               :hovered 3
               :hovered-top 40
               :on-hover #(swap! calls conj [%1 %2])}]
    (is (empty? (buttons {})) "Nothing to tell, no button")
    (is (= [["Details" false 5] ["Details" true 4] ["Details" false 3]]
           (map (fn [[_ {:keys [title aria-expanded]} text]] [title aria-expanded text])
                (buttons shown)))
        "The first column reached by the keyboard, telling which iteration is told")
    ((:on-blur (second (first (buttons shown)))) nil)
    (is (= [[nil nil]] @calls) "Losing the focus closes it")))

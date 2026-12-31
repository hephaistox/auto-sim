(ns auto-sim.ui.estimate-card-test
  (:require
   [auto-sim.ui.estimate-card :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- texts "The strings of `hiccup`." [hiccup] (filter string? (tree-seq coll? seq hiccup)))

(defn- fmt [x digits] (str (/ (Math/round (* x (Math/pow 10 digits))) (Math/pow 10 digits))))

(def ^:private options
  {:estimate {:label "estimate"
              :value 3.25
              :digits 2}
   :target {:label "target"
            :value 3.1
            :digits 1
            :suffix "…"}
   :gap-label "gap"
   :explanation [:div "4 × 13 / 16"]
   :fmt fmt})

(deftest estimate-card-test
  (let [shown (set (texts (sut/estimate-card options)))]
    (is (every? shown ["estimate" "3.25" "target" "3.1…" "gap : 0.15"])
        "The estimation, the target with its suffix, the gap with the digits of the estimation")
    (is (not (shown "4 × 13 / 16")) "The explanation hidden"))
  (is ((set (texts (sut/estimate-card (assoc options :explained? true)))) "4 × 13 / 16")
      "shown when asked")
  (let [shown (set (texts (sut/estimate-card (-> options
                                                 (assoc :explained? true)
                                                 (assoc-in [:estimate :value] nil)))))]
    (is (every? shown ["—" "gap : —"]) "No value yet: dashes")
    (is (not (shown "4 × 13 / 16")) "and nothing to explain"))
  (is ((set (texts (sut/estimate-card (assoc options :ci [3.25 3.5] :ci-label "95%"))))
       "95% [3.25 ; 3.5]")
      "The confidence interval")
  (let [shown (set (texts (sut/estimate-card (dissoc options :target))))]
    (is (not-any? shown ["target" "gap : 0.15"]) "Without target, neither target nor gap")))

(defn- button
  "The attributes of the button of the estimation in `hiccup`, `nil` when there is none."
  [hiccup]
  (some #(when (and (vector? %) (= :button (first %))) (second %)) (tree-seq coll? seq hiccup)))

(deftest explain-test
  (is
   (= [false "How?"]
      ((juxt :aria-expanded :title)
       (button (sut/estimate-card (assoc options :explain-label "How?")))))
   "The estimation is a button, reached by the keyboard, telling whether the explanation is shown")
  (is (true? (:aria-expanded (button (sut/estimate-card (assoc options :explained? true))))))
  (is (false? (:aria-expanded (button (sut/estimate-card (-> options
                                                             (assoc :explained? true)
                                                             (assoc-in [:estimate :value] nil))))))
      "Nothing to explain without value")
  (is (nil? (button (sut/estimate-card (dissoc options :explanation))))
      "Without explanation, no button")
  (let [calls (atom [])]
    ((:on-blur (button (sut/estimate-card (assoc options :on-explain #(swap! calls conj %))))) nil)
    (is (= [false] @calls) "Losing the focus closes it")))

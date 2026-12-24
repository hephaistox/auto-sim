(ns auto-sim.ui.story-guide-test
  (:require
   [auto-sim.ui.story-guide :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- tr [k] (get-in sut/dic [k :en]))

(defn- expand
  "The hiccup `x` with its function components called."
  [x]
  (cond
    (and (vector? x) (fn? (first x))) (expand (apply (first x) (rest x)))
    (vector? x) (mapv expand x)
    (seq? x) (map expand x)
    :else x))

(defn- buttons
  [x]
  (filter #(and (vector? %) (= :button (first %))) (tree-seq coll? seq (expand x))))

(defn- called
  "The names of the actions called by a click on each button of the guide."
  [opts]
  (let [calls (atom [])
        action (fn [k] [k #(swap! calls conj k)])]
    (doseq [[_ {:keys [on-click]}]
            (buttons (sut/guide
                      (merge
                       {:tr tr}
                       (into
                        {}
                        (map action)
                        [:on-next :on-previous :on-restart :on-pause :on-resume :on-again :on-auto])
                       opts)))]
      (on-click nil))
    @calls))

(deftest guide-test
  (is (= [:on-next :on-previous :on-pause]
         (called {:next-title "The circle"
                  :status :playing})))
  (is (= [:on-next :on-previous :on-resume]
         (called {:next-title "The circle"
                  :status :paused})))
  (is (= [:on-restart :on-previous :on-again] (called {:status :done}))
      "At the last step, start again")
  (is (= [:on-previous :on-again :on-next]
         (called {:next-title "The circle"
                  :status :done
                  :compact? true}))))

(deftest steps-test
  (let [gone (atom nil)
        opts {:tr tr
              :titles ["The square" "The circle" "The idea"]
              :current 1}
        segments (buttons (sut/steps (assoc opts :on-go #(reset! gone %))))]
    (is (= [nil "step" nil] (map #(:aria-current (second %)) segments)))
    ((:on-click (second (last segments))) nil)
    (is (= 2 @gone))
    (is (some #{"Step 2 of 3"} (flatten (sut/steps opts))))
    (is (empty? (buttons (sut/steps opts))) "Too narrow to be touched")))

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
  "The names of the actions called by a click on each button of the `component` which is not disabled."
  [component opts]
  (let [calls (atom [])
        action (fn [k] [k #(swap! calls conj k)])]
    (doseq [[_ {:keys [on-click disabled]}]
            (buttons (component
                      (merge
                       {:tr tr}
                       (into
                        {}
                        (map action)
                        [:on-next :on-previous :on-restart :on-pause :on-resume :on-again :on-mode])
                       opts)))
            :when (not disabled)]
      (on-click nil))
    @calls))

(deftest controls-test
  (is (= [:on-previous :on-pause :on-restart :on-mode] (called sut/controls {:status :playing}))
      "Reading, the visitor moves")
  (is (= [:on-previous :on-resume :on-restart :on-mode] (called sut/controls {:status :paused})))
  (is (= [:on-previous :on-again :on-restart :on-mode] (called sut/controls {:status :done})))
  (is (= [:on-pause :on-restart :on-mode]
         (called sut/controls
                 {:status :playing
                  :first? true}))
      "Nothing before the first step")
  (is (= [:on-restart :on-mode]
         (called sut/controls
                 {:status :playing
                  :listening? true}))
      "Listening, the voice does")
  (is (= [:on-previous :on-pause :on-restart]
         (called sut/controls
                 {:status :playing
                  :on-mode nil}))
      "No voice, no other mode"))

(deftest main-button-test
  (let [main (fn [opts] (called sut/main-button (merge {:next-title "The circle"} opts)))]
    (is (= [:on-next] (main {:status :done})))
    (is (= [:on-restart]
           (main {:status :done
                  :next-title nil}))
        "At the last step, start again")
    (is (= [:on-pause]
           (main {:status :playing
                  :listening? true})))
    (is (= [:on-resume]
           (main {:status :paused
                  :listening? true})))
    (is (= [:on-pause]
           (main {:status :playing
                  :next-title nil
                  :listening? true}))
        "The last step is still read")
    (is (= [:on-restart]
           (main {:status :done
                  :next-title nil
                  :listening? true})))))

(deftest compact-test
  (let [opts {:next-title "The circle"
              :status :playing}]
    (is (= [:on-previous :on-pause :on-next] (called sut/compact opts)))
    (is (= [:on-pause] (called sut/compact (assoc opts :listening? true))))))

(deftest steps-test
  (let [gone (atom nil)
        opts {:tr tr
              :titles ["The square" "The circle" "The idea"]
              :current 1
              :on-home #(reset! gone :home)}
        [home & segments] (buttons (sut/steps (assoc opts :on-go #(reset! gone %))))]
    (is (= [nil "step" nil] (map #(:aria-current (second %)) segments)))
    ((:on-click (second (last segments))) nil)
    (is (= 2 @gone))
    ((:on-click (second home)) nil)
    (is (= :home @gone) "The page before the story is apart from its steps")
    (is (= 1 (count (buttons (sut/steps opts))))
        "Too narrow to be touched, but the way back home")))

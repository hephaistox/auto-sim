(ns auto-sim.ui.story-start-test
  (:require
   [auto-sim.ui.story-start :as sut]
   [auto-sim.ui.story-views :as sim-views]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- expand
  "The hiccup `x` with its function components called."
  [x]
  (cond
    (and (vector? x) (fn? (first x))) (expand (apply (first x) (rest x)))
    (vector? x) (mapv expand x)
    (seq? x) (map expand x)
    :else x))

(defn- page
  [opts]
  (expand (sut/start (merge {:tr #(get-in (merge sim-views/dic sut/dic) [% :en])
                             :levels [:discovery :school :expert]
                             :level :school}
                            opts))))

(defn- elements
  "The attributes of the elements `tag` of `page`."
  [page tag]
  (->> (tree-seq coll? seq page)
       (filter #(and (vector? %) (= tag (first %))))
       (map second)))

(defn- told? [page text] (boolean (some #{text} (tree-seq coll? seq page))))

(deftest start-test
  (let [calls (atom [])
        opts {:on-level #(swap! calls conj %)
              :on-listen #(swap! calls conj :listen)
              :on-read #(swap! calls conj :read)
              :on-restart #(swap! calls conj :restart)}
        clicked (fn [opts]
                  (reset! calls [])
                  (doseq [{:keys [on-click]} (elements (page opts) :button)] (on-click nil))
                  @calls)]
    (is (= [false true false] (map :checked (elements (page opts) :input))) "The level chosen")
    (doseq [{:keys [on-change]} (elements (page opts) :input)] (on-change nil))
    (is (= [:discovery :school :expert] @calls))
    (is (= [:listen :read] (clicked opts)) "One button per mode")
    (is (= [:read] (clicked (dissoc opts :on-listen))) "No voice, one mode")
    (is (= [:restart :listen :read] (clicked (assoc opts :resume-title "The circle")))
        "Back from the story, its place may be forgotten")))

(deftest told-test
  (let [opts {:on-listen (fn [])
              :voice-refused? true}
        listening (get-in sut/dic [:listening-help :en])]
    (is (told? (page (assoc opts :minutes 5)) (str listening ", about\u00a05\u00a0minutes")))
    (is (told? (page (assoc opts :minutes 1)) (str listening ", about\u00a01\u00a0minute")))
    (is (told? (page opts) (get-in sut/dic [:voice-refused :en])))))

(ns auto-sim.ui.story-views-test
  (:require
   [auto-sim.ui.story-views :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(deftest rich-text-test
  (let [[tag & parts] (sut/rich-text "Is **π** round ?")]
    (is (= :<> tag))
    (is (= [[:span "Is "] [:strong "π"] [:span " round\u00a0?"]] (mapv (juxt first last) parts))
        "The emphasis, and the punctuation kept with its word")))

(deftest layout-test
  (is (= [:narrow :medium :wide] (mapv #(sut/layout-of % false) [799 800 1300])))
  (is (= :narrow (sut/layout-of 1300 true)) "Printed")
  (let [columns {:wide [[:a :b] [:c]]
                 :medium [[:b] [:a :c]]
                 :narrow [[:a :b :c]]}
        order (fn [kind]
                (filterv #{:story :view-a :view-b :view-c}
                         (flatten (sut/layout kind
                                              columns
                                              {:a :view-a
                                               :b :view-b
                                               :c :view-c}
                                              :story
                                              true))))]
    (is (= [:story :view-a :view-b :view-c] (order :wide)) "The story first, on every screen")
    (is (= [:story :view-b :view-a :view-c] (order :medium)))
    (is (= [:story :view-a :view-b :view-c] (order :narrow)))))

(deftest panel-test
  (let [panel (fn [seen focus]
                (second (sut/panel {:seen seen
                                    :focus focus
                                    :k :chart}
                                   "content")))]
    (is (= [false "none"] ((juxt :inert (comp :filter :style)) (panel :shown #{:chart}))))
    (is (= "grayscale(1)" (get-in (panel :shown #{:table}) [:style :filter])) "Out of the focus")
    (is (= "none"
           (-> (sut/panel {:seen :shown
                           :focus #{:table}
                           :k :chart
                           :keeps-colors? true}
                          "content")
               (get-in [1 :style :filter])))
        "Out of the focus, with colors to keep")
    (is (= "none" (get-in (panel :shown #{}) [:style :filter])) "No focus: every view is in it")
    (is (= [true true] ((juxt :inert :aria-hidden) (panel :ghost #{})))
        "Not revealed: out of reach")
    (is (= "none" (get-in (panel :gone #{}) [:style :display])))))

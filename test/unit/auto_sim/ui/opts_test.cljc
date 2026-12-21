(ns auto-sim.ui.opts-test
  (:require
   [auto-sim.ui.opts :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(deftest merge-opts-test
  (is (= {:class "a b"
          :style {:color "red"
                  :height "2em"}
          :id "x"}
         (sut/merge-opts {:class "a"
                          :style {:color "blue"
                                  :height "2em"}
                          :id "y"}
                         {:class "b"
                          :style {:color "red"}
                          :id "x"}))
      "classes joined, styles merged, other keys of the second map win")
  (is (= {:class ""
          :style nil}
         (sut/merge-opts {} {}))))

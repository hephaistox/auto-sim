(ns montecarlo-release-test
  (:require
   [clojure.java.shell :as shell]
   [clojure.string     :as str]
   [clojure.test       :refer [deftest is]]))

(deftest loaded-test
  ;; By babashka, with the auto-build bb.edn pins: a function renamed there is seen here, not the day of a publication
  (let [{:keys [exit out err]} (shell/sh "bb" "montecarlo-prod")]
    (is (= 2 exit) err)
    (is (str/includes? out "Usage: bb montecarlo-prod <version>"))))

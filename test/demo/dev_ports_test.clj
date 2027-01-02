(ns dev-ports-test
  (:require
   [clojure.edn  :as edn]
   [clojure.test :refer [deftest is]]
   [dev-ports    :as sut]))

(deftest usual-ports-test
  (is (= [["AUTO_SIM_MONTECARLO_PORT" 3010] ["AUTO_SIM_PORTFOLIO_PORT" 3002]]
         (seq (sut/usual-ports ["montecarlo"]))
         (seq (sut/usual-ports ["montecarlo" "portfolio"])))
      "Every port shadow-cljs opens, whatever the builds")
  (is (= "AUTO_SIM_PORTFOLIO_PORT" (ffirst (sut/usual-ports ["portfolio"])))
      "The page asked for comes first"))

(deftest urls-test
  (is (= ["http://localhost:3011/index.html" "http://localhost:3002/"]
         (sut/urls ["montecarlo" "portfolio"]
                   {"AUTO_SIM_MONTECARLO_PORT" 3011
                    "AUTO_SIM_PORTFOLIO_PORT" 3002}))
      "On the ports given, not the usual ones"))

(deftest shadow-cljs-test
  (let [{:keys [dev-http nrepl]} (edn/read-string {:default (fn [_ [variable & options]]
                                                              [variable (last options)])}
                                                  (slurp "shadow-cljs.edn"))]
    (is (= (set (map (juxt :variable :port) (vals sut/pages))) (set (keys dev-http)))
        "shadow-cljs reads its ports in the same variables, with the same usual ones")
    (is (nil? (:port nrepl)) "nREPL takes a free port")))

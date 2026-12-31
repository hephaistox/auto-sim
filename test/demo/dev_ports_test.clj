(ns dev-ports-test
  (:require
   [clojure.string :as str]
   [clojure.test   :refer [deftest is]]
   [dev-ports      :as sut])
  (:import (java.net InetAddress ServerSocket)))

(deftest ports-test
  (is (= [3002 3010 7002]
         (sut/ports {:dev-http {3010 []
                                3002 []}
                     :nrepl {:port 7002}})))
  (is (= [3002] (sut/ports {:dev-http {3002 []}})) "Without nREPL")
  (is (seq (sut/ports (sut/config "shadow-cljs.edn"))) "Those of the project"))

(deftest used-test
  (let [socket (ServerSocket. 0 1 (InetAddress/getByName "localhost"))
        port (.getLocalPort socket)]
    (is (true? (sut/used? port)))
    (.close socket)
    (is (false? (sut/used? port)) "Free once closed")))

(deftest refusal-test
  (is (nil? (sut/refusal [3002 3010] (constantly false) (constantly "12"))) "All free")
  (let [told (sut/refusal [3002 3010 7002] #{3002 7002} {3002 "12"})]
    (is (str/includes? told "3002, by the process 12"))
    (is (str/includes? told "  7002\n") "Process unknown")
    (is (not (str/includes? told "3010")) "Only the ports used")
    (is (str/includes? told "bb local"))))

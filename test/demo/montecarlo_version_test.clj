(ns montecarlo-version-test
  (:require
   [clojure.test       :refer [deftest is]]
   [montecarlo-version :as sut]))

(def ^:private tags
  ["demo-montecarlo-v0.1.6"
   "demo-montecarlo-v0.2.0-rc.1"
   "demo-montecarlo-v0.2.0-rc.2"
   "demo-montecarlo-v0.2.0-rc.10"
   "0.2.0"
   "0.2.0-rc.11"])

(def ^:private final
  {:version "0.2.0"
   :tags tags
   :tags-at-head ["demo-montecarlo-v0.2.0-rc.2"]
   :landing {:served "0.2.0-rc.2"
             :validated? true}})

(defn- refused [facts] (count (sut/refusals facts)))

(deftest candidate-of-test
  (is (= "0.2.0-rc.10" (sut/candidate-of "0.2.0" tags)) "The last one, by its number")
  (is (nil? (sut/candidate-of "0.2.1" tags)))
  (is (nil? (sut/candidate-of "0a2.0" ["demo-montecarlo-v0.2.0-rc.1"]))))

(deftest out-of-chain-test
  (is (nil? (sut/out-of-chain "true")))
  (is (some? (sut/out-of-chain nil)) "On a computer")
  (is (some? (sut/out-of-chain "false"))))

(deftest inputs-test
  (is (= {:version "0.2.0-rc.11"} (sut/inputs "0.2.0-rc.11" tags)) "From the last commit of main")
  (is (= {:version "0.2.0"
          :commit "demo-montecarlo-v0.2.0-rc.10"}
         (sut/inputs "0.2.0" tags))
      "From the commit of its last candidate")
  (is (= {:version "0.2.1"} (sut/inputs "0.2.1" tags)) "No candidate: refused afterwards"))

(deftest served-version-test
  (is (= "0.1.6"
         (sut/served-version
          "| `js/**` | Démonstrateur Monte-Carlo d'auto-sim, version 0.1.6 : son code | AGPL |")))
  (is (= "0.2.0-rc.2"
         (sut/served-version
          "Démonstrateur Monte-Carlo d'auto-sim, version 0.2.0-rc.2 : son code")))
  (is (nil? (sut/served-version nil))))

(deftest candidate-test
  (is (= []
         (sut/refusals {:version "0.2.0-rc.3"
                        :tags tags})))
  (is (= ["an issue"]
         (sut/refusals {:version "0.2.0-rc.3"
                        :tags tags
                        :blocked ["an issue"]}))
      "Blocked in the repository")
  (is (= 1
         (refused {:version "0.2.0-rc.2"
                   :tags tags}))
      "A published version never changes"))

(deftest final-test
  (is (= [] (sut/refusals final)))
  (is (= 1 (refused (update final :tags conj "demo-montecarlo-v0.2.0"))) "Published once")
  (is (= 1 (refused (assoc final :tags-at-head ["0.2.0-rc.2"])))
      "Without a candidate on its commit")
  (is (= 1 (refused (assoc-in final [:landing :served] "0.1.6"))) "Not served by the landing")
  (is (= 1 (refused (assoc-in final [:landing :validated?] false))) "Not validated there")
  (is (= 2 (refused (dissoc final :landing))) "What can't be read is no proof"))

(deftest wrong-version-test
  (is (= [1 1 1 1 1]
         (map #(refused {:version %
                         :tags []})
              ["1.2" "v1.2.3" "1.2.3-rc.0" "1.2.3-SNAPSHOT" nil]))))

(deftest without-publication-test
  (let [validation {"workflowName" "Commit validation"}]
    (is (= {:runs [validation]}
           (sut/without-publication {:runs [validation {"workflowName"
                                                        "Publish demo-montecarlo"}]}))
        "The run asking does not block itself"))
  (is (= {:runs nil} (sut/without-publication {:runs nil})) "What can't be read stays so")
  (is (= (second (re-find #"(?m)^name: (.+)$" (slurp ".github/workflows/publish_montecarlo.yml")))
         sut/publication-workflow)))

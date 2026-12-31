(ns montecarlo-release
  "Starts on GitHub the workflow publishing a version of the Monte-Carlo demonstrator, and follows it until its end: run
  by `bb montecarlo-prod <version>`. What runs on main is waited for, and what the
  workflow would refuse is told before, nothing being started."
  (:require
   [auto-build.tasks.ship  :as ship]
   [montecarlo-publishable :as publishable]
   [montecarlo-version     :as version]))

(def workflow "The file of the workflow, on GitHub." "publish_montecarlo.yml")

(defn- git-lines
  [& args]
  (let [{:keys [ok? out err]} (apply ship/sh "." "git" args)]
    (when-not ok? (throw (ex-info (str "git " (first args) " failed: " err) {})))
    (version/lines out)))

(defn- start!
  [printers v]
  (git-lines "fetch" "-q" "--tags" "origin")
  (let [{:keys [commit]
         :as inputs}
        (version/inputs v (git-lines "tag"))
        ;; for a candidate only, as what blocks the repository
        _ (when (version/candidate? v) (publishable/wait! printers))
        refusals (publishable/refusals v (when commit (git-lines "tag" "--points-at" commit)))]
    (when (seq refusals)
      (throw (ex-info
              (apply str "Not published, nothing is started:" (map #(str "\n- " %) refusals))
              {})))
    (ship/dispatch! printers "." workflow "main" inputs)))

(defn run
  "Publishes the version named by the only one of `args`. Returns an exit code."
  [{:keys [title normalln errorln]
    :as printers}
   args]
  (if (not= 1 (count args))
    (do (normalln "Usage: bb montecarlo-prod <version>, 1.2.3-rc.1 for a candidate, then 1.2.3") 2)
    (do (title "Version" (first args) "of the Monte-Carlo demonstrator")
        (try (start! printers (first args))
             0
             (catch clojure.lang.ExceptionInfo e (errorln (ex-message e)) 1)))))

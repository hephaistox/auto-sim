(ns montecarlo-publishable
  "Reads on GitHub, and in the repository, what `montecarlo-version` decides on: run by `bb montecarlo-publishable
  <version>`, in `publish_montecarlo.yml`. What can't be read is no proof: the version is refused."
  (:require
   [auto-build.tasks.deploy     :as task-deploy]
   [auto-build.tasks.repo-state :as repo-state]
   [babashka.process            :as p]
   [clojure.string              :as str]
   [montecarlo-version          :as version]))

(defn- out
  "The output of a command, `nil` when it fails."
  [& args]
  (let [{:keys [exit out]} (apply p/shell
                                  {:out :string
                                   :err :string
                                   :continue true}
                                  args)]
    (when (zero? exit) out)))

(defn- blocked
  "What blocks a candidate in the repository."
  []
  (map #(str/join ": " %)
       (repo-state/candidate-findings (repo-state/remote-facts "." "main") ["main" "gh-pages"])))

(defn- landing
  "What the landing has in production, on its `main`."
  []
  {:served (version/served-version (out "gh"
                                        "api" "repos/hephaistox/landing/contents/ASSETS.md?ref=main"
                                        "-H" "Accept: application/vnd.github.raw"))
   :validated? (= :success (:validation (task-deploy/consumer-state "hephaistox/landing" 'none)))})

(defn run
  "Tells why `v` can't be published on the current commit, else, for a final version, `candidate=<its candidate>`.
  Returns an exit code."
  [v]
  (let [v (str v)
        candidate? (version/candidate? v)
        tags-at-head (version/lines (out "git" "tag" "--points-at" "HEAD"))
        refusals (version/refusals {:version v
                                    :tags (version/lines (out "git" "tag"))
                                    :tags-at-head tags-at-head
                                    :blocked (when candidate? (blocked))
                                    :landing (when-not candidate? (landing))})]
    (doseq [r refusals] (println "Not published:" r))
    (if (seq refusals)
      1
      (do (println "Version" v "can be published")
          (when-not candidate? (println (str "candidate=" (version/candidate-of v tags-at-head))))
          0))))

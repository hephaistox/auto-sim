(ns montecarlo-version
  "What allows a version of the Monte-Carlo demonstrator to be published: a candidate `<version>-rc.<n>` first, then the
  final version, on its commit and with its bundle, once the landing serves the candidate (socle:REQ-BIB-008,
  socle:REQ-BIB-009, socle:REQ-BIB-010). Pure functions: the facts are read by the task `montecarlo-publishable`."
  (:require
   [clojure.string :as str]))

(def tag-prefix
  "The one of the tags of the demonstrator, apart from the versions of auto-sim."
  "demo-montecarlo-v")

(defn tag-of "The tag of `version`." [version] (str tag-prefix version))

(defn candidate? "Is `version` a candidate?" [version] (some? (re-matches #".+-rc\.\d+" version)))

(defn candidate-of
  "The version of the last candidate of the final `version` among `tags`, `nil` when there is none."
  [version tags]
  (let [number #(some->> (re-matches (re-pattern (str (java.util.regex.Pattern/quote (tag-of
                                                                                      version))
                                                      "-rc\\.(\\d+)"))
                                     %)
                         second
                         parse-long)]
    (when-let [candidates (seq (keep number tags))] (str version "-rc." (reduce max candidates)))))

(defn inputs
  "What the publishing workflow is started with, for `version`, given all the `tags` of the repository: a candidate is
  published from the last commit of main, the workflow's default; a final version from the commit of its last candidate,
  `:commit`, absent when there is none."
  [version tags]
  (let [candidate (when-not (candidate? version) (candidate-of version tags))]
    (cond-> {:version version}
      candidate (assoc :commit (tag-of candidate)))))

(defn served-version
  "The version of the demonstrator that `assets`, the list of the resources of the landing, says it serves."
  [assets]
  (second (re-find #"Démonstrateur Monte-Carlo d'auto-sim, version ([^ :|]+)" (str assets))))

(def publication-workflow
  "The workflow publishing the demonstrator, by its name."
  "Publish demo-montecarlo")

(defn without-publication
  "The `facts` of the repository without the runs publishing the demonstrator: the one asking is in progress, and a failed
  one is run again."
  [facts]
  (cond-> facts
    (:runs facts) (update :runs (partial remove #(= publication-workflow (get % "workflowName"))))))

(defn refusals
  "Why `version` can't be published on the commit of the `tags-at-head`, given all the `tags` of the repository. For a
  candidate, `blocked` tells what blocks it in the repository. For a final version, `landing` is the `:served` version of
  the demonstrator on its production branch and whether this one is `:validated?`."
  [{:keys [version tags tags-at-head blocked landing]}]
  (cond
    (not (re-matches #"\d+\.\d+\.\d+(-rc\.[1-9]\d*)?" (str version)))
    [(str "« " version " » is no version: 1.2.3-rc.1 for a candidate, then 1.2.3")]
    (some #{(tag-of version)} tags)
    [(str (tag-of version)
          " exists already: a published version never changes, publish the fix under a new number")]
    (candidate? version) (vec blocked)
    :else
    (let [candidate (candidate-of version tags-at-head)]
      (cond-> []
        (nil? candidate)
        (conj (str "the commit is not the one of a candidate " version "-rc.<n>: publish it first"))
        (and candidate (not= candidate (:served landing)))
        (conj (str "the landing serves " (or (not-empty (:served landing)) "an unknown version")
                   " in production, not " candidate))
        (not (:validated? landing)) (conj "the production of the landing is not validated")))))

(defn out-of-chain
  "Why the demonstrator can't be published from here, `nil` in the chain, where GitHub sets GITHUB_ACTIONS to
  `github-actions` (socle:REQ-CHD-021)."
  [github-actions]
  (when-not (= "true" github-actions)
    "The demonstrator is published by the chain only: run `bb montecarlo-prod <version>`"))

(defn lines
  "The tags in the output of `git tag`."
  [out]
  (remove str/blank? (str/split-lines (str out))))

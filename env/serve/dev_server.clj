(ns dev-server
  "Compiles pages with one server of shadow-cljs, serves them and opens them in the browser: `bb local`, `bb montecarlo`
  and `bb portfolio`."
  (:require
   [auto-build.echo             :refer [level1-header]]
   [auto-build.project.chantier :as chantier]
   [auto-build.tasks.programs   :as programs]
   [babashka.fs                 :as fs]
   [babashka.process            :as p]
   [clojure.string              :as str]
   [dev-ports]))

(defn- open-once-compiled
  "Opens `urls` in the browser once all the `scripts` are compiled, without waiting for it."
  [scripts urls]
  (future (while (not-every? fs/exists? scripts) (Thread/sleep 200))
          (doseq [url urls]
            (p/shell {:continue true} (if (fs/which "open") "open" "xdg-open") url))))

(defn run
  "Serves the `builds`, until it is stopped: the exit code. Each page has its usual port, or a free one when it is taken."
  [builds]
  (let [scripts (map (comp :js dev-ports/pages) builds)]
    (programs/run! level1-header
                   "."
                   {:name "shadow-cljs"
                    :ports (dev-ports/usual-ports builds)
                    :address #(str/join " and " (dev-ports/urls builds %))
                    :cmd (fn [ports]
                           ;; There again once compiled
                           (run! fs/delete-if-exists scripts)
                           (open-once-compiled scripts (dev-ports/urls builds ports))
                           (chantier/shadow-cmd "."
                                                (into ["npx" "shadow-cljs" "watch"] builds)))})))

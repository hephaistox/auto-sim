(ns dev-server
  "Compiles pages with one server of shadow-cljs, serves them and opens them in the browser: `bb local`, `bb montecarlo`
  and `bb portfolio`."
  (:require
   [auto-build.echo             :refer [level1-header]]
   [auto-build.project.chantier :as chantier]
   [auto-build.tasks.programs   :as programs]
   [babashka.fs                 :as fs]
   [babashka.process            :as p]
   [dev-ports]))

(def pages
  "The pages served, by build of `shadow-cljs.edn`."
  {"montecarlo" {:js "target/webjar/public/demos/montecarlo/js/montecarlo.js"
                 :url "http://localhost:3010/index.html"}
   "portfolio" {:js "target/portfolio/js/portfolio.js"
                :url "http://localhost:3002/"}})

(defn- open-once-compiled
  "Opens the pages `served` in the browser once all are compiled, without waiting for it."
  [served]
  (future (while (not-every? (comp fs/exists? :js) served) (Thread/sleep 200))
          (doseq [{:keys [url]} served]
            (p/shell {:continue true} (if (fs/which "open") "open" "xdg-open") url))))

(defn run
  "Serves the `builds`, until it is stopped: the exit code. A server that a command killed left in this clone is stopped first.
  Nothing is started, nor deleted, when a port is used."
  [builds]
  (programs/stop-left! level1-header ".")
  (if-let [refusal (dev-ports/refusal (dev-ports/ports (dev-ports/config "shadow-cljs.edn"))
                                      dev-ports/used?
                                      dev-ports/holder)]
    (do (binding [*out* *err*] (println refusal)) 1)
    (let [served (map pages builds)]
      ;; There again once compiled
      (run! (comp fs/delete-if-exists :js) served)
      (programs/run! level1-header
                     "."
                     {:name "shadow-cljs"
                      :cmd (fn [_]
                             (open-once-compiled served)
                             (chantier/shadow-cmd "."
                                                  (into ["npx" "shadow-cljs" "watch"] builds)))}))))

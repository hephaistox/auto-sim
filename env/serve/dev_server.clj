(ns dev-server
  "Compiles pages with one server of shadow-cljs, serves them and opens them in the browser: `bb local`, `bb montecarlo`
  and `bb portfolio`."
  (:require
   [auto-build.project.chantier :as chantier]
   [babashka.fs                 :as fs]
   [babashka.process            :as p]
   [dev-ports]))

(def pages
  "The pages served, by build of `shadow-cljs.edn`."
  {"montecarlo" {:js "target/webjar/public/demos/montecarlo/js/montecarlo.js"
                 :url "http://localhost:3010/index.html"}
   "portfolio" {:js "target/portfolio/js/portfolio.js"
                :url "http://localhost:3002/"}})

(defn- wait-for
  "Waits until `done?`, or the end of the process `watch`: whether it is done."
  [watch done?]
  (loop []
    (cond
      (done?) true
      (not (p/alive? watch)) false
      :else (do (Thread/sleep 200) (recur)))))

(defn run
  "Serves the `builds`, until it is stopped: the exit code. Nothing is started, nor deleted, when a port is used."
  [builds]
  (if-let [refusal (dev-ports/refusal (dev-ports/ports (dev-ports/config "shadow-cljs.edn"))
                                      dev-ports/used?
                                      dev-ports/holder)]
    (do (binding [*out* *err*] (println refusal)) 1)
    (let [served (map pages builds)
          ;; There again once compiled
          _ (run! (comp fs/delete-if-exists :js) served)
          watch (apply p/process
                       {:inherit true
                        ;; A server left behind would keep the ports
                        :shutdown p/destroy-tree}
                       (chantier/shadow-cmd "." (into ["npx" "shadow-cljs" "watch"] builds)))]
      (when (wait-for watch #(every? (comp fs/exists? :js) served))
        (doseq [{:keys [url]} served]
          (p/shell {:continue true} (if (fs/which "open") "open" "xdg-open") url)))
      (:exit @watch))))

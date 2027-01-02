(ns dev-ports
  "The pages `bb local`, `bb montecarlo` and `bb portfolio` serve: where shadow-cljs writes them, and on which port. shadow-cljs
  opens the port of each page of `shadow-cljs.edn`, whatever the builds asked for, so a server is given them all.")

(def pages
  "By build of `shadow-cljs.edn`: the script compiled, the variable holding the port, the usual port and the path to open."
  {"montecarlo" {:js "target/webjar/public/demos/montecarlo/js/montecarlo.js"
                 :path "/index.html"
                 :port 3010
                 :variable "AUTO_SIM_MONTECARLO_PORT"}
   "portfolio" {:js "target/portfolio/js/portfolio.js"
                :path "/"
                :port 3002
                :variable "AUTO_SIM_PORTFOLIO_PORT"}})

(defn usual-ports
  "The usual port of every page, by variable, those of `builds` first: the first one is the address told."
  [builds]
  (->> (concat builds (remove (set builds) (sort (keys pages))))
       (map pages)
       (mapcat (juxt :variable :port))
       (apply array-map)))

(defn urls
  "The addresses of the pages of `builds`, on the `ports` given, by variable."
  [builds ports]
  (for [{:keys [path variable]} (map pages builds)]
    (str "http://localhost:" (get ports variable) path)))

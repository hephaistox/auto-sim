(ns dev-ports
  "The ports a server of shadow-cljs takes, and who holds them already. It opens every port of `shadow-cljs.edn`, whatever
  the builds asked for: a second server of the project can't start beside a first one."
  (:require
   [clojure.edn        :as edn]
   [clojure.java.shell :as shell]
   [clojure.string     :as str])
  (:import (java.net InetSocketAddress Socket)))

(defn ports
  "The ports of the `config` of shadow-cljs, sorted."
  [{:keys [dev-http nrepl]}]
  (sort (cond-> (keys dev-http)
          (:port nrepl) (conj (:port nrepl)))))

(defn used?
  "Whether something listens to `port` on this computer."
  [port]
  (try (with-open [socket (Socket.)]
         (.connect socket (InetSocketAddress. "localhost" (int port)) 500)
         true)
       (catch java.io.IOException _ false)))

(defn holder
  "The process number listening to `port`, `nil` when unknown, e.g. without `lsof`."
  [port]
  (try (-> (shell/sh "lsof" "-nP" (str "-iTCP:" port) "-sTCP:LISTEN" "-t")
           :out
           str/split-lines
           first
           not-empty)
       (catch java.io.IOException _ nil)))

(defn refusal
  "What to tell when some `ports` are used, as `used?` says, by the process `holder` gives; `nil` when all are free."
  [ports used? holder]
  (when-let [taken (seq (filter used? ports))]
    (str/join "\n"
              (concat
               ["Not started, a port of shadow-cljs.edn is already used:"]
               (for [port taken
                     :let [pid (holder port)]]
                 (str "  " port (when pid (str ", by the process " pid))))
               ["Stop the server already started, e.g. bb portfolio, bb montecarlo or bb local."
                "To have the demonstrator and the portfolio together: bb local."]))))

(defn config "The configuration of shadow-cljs in `file`." [file] (edn/read-string (slurp file)))

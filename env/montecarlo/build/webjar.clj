(ns webjar
  "Builds the webjar `com.github.hephaistox/demo-montecarlo` of the Monte-Carlo demonstrator (#47), the version
  drawing with auto-opti: the compiled bundle and the voice (`bb voice`) under the resource path
  `public/demos/montecarlo`, so a web app
  depending on the jar serves it from its classpath.

  Run with `bb webjar <version>`, which compiles the release bundle first. Published on GitHub Packages by the
  workflow `publish_montecarlo.yml`."
  (:require
   [clojure.tools.build.api :as b]
   [deps-deploy.deps-deploy :as deps-deploy]
   [montecarlo-version      :as version]))

(def lib 'com.github.hephaistox/demo-montecarlo)
(def bundle-dir
  "The release bundle, apart from the dev build of `bb montecarlo` (`target/webjar`), so a running watch cannot slip
  its development files in the jar."
  "target/demo-montecarlo")
(def class-dir "target/webjar-classes")

(defn- jar-file [version] (format "target/%s-%s.jar" (name lib) version))

(defn- copy-bundle
  "The bundle just compiled, and the voice."
  []
  (b/copy-dir {:src-dirs [bundle-dir]
               :target-dir class-dir
               :ignores [#"manifest\.edn" #".*\.map"]})
  (b/delete {:path (str class-dir "/public/demos/montecarlo/js/cljs-runtime")})
  (b/copy-dir {:src-dirs ["env/montecarlo/resources/demos"]
               :target-dir (str class-dir "/public/demos")
               :ignores [#"manifest\.edn"]}))

(defn jar
  "Packs the bundle into `target/demo-montecarlo-<version>.jar`: the one of the zip `from`, already published with a
  version candidate, so that the final version is what was tried, else the one just compiled."
  [{:keys [version from]
    :or {version "0.0.1-SNAPSHOT"}}]
  (let [version (str version)
        jar-file (jar-file version)]
    (b/delete {:path class-dir})
    (if from
      (b/unzip {:zip-file from
                :target-dir class-dir})
      (copy-bundle))
    (b/write-pom {:class-dir class-dir
                  :lib lib
                  :version version
                  ;; A jar of resources only: no dependency, not even Clojure.
                  :basis (b/create-basis {:root nil
                                          :project {:deps {}}})
                  :scm {:url "https://github.com/hephaistox/auto-sim"}
                  :pom-data [[:description "Monte-Carlo demonstrator of auto-sim, as a webjar"]]})
    (b/jar {:class-dir class-dir
            :jar-file jar-file})
    (println "Webjar:" jar-file)))

(defn deploy
  "Publishes the jar of `version` in the Maven repository `url`, with the credentials GITHUB_ACTOR and GITHUB_TOKEN of the
  environment. The repository refuses a version published already. Refused out of the chain, nothing being sent."
  [{:keys [version url]}]
  (when-let [refusal (version/out-of-chain (System/getenv "GITHUB_ACTIONS"))]
    (throw (ex-info refusal {})))
  (deps-deploy/deploy {:installer :remote
                       :artifact (jar-file (str version))
                       :pom-file (b/pom-path {:class-dir class-dir
                                              :lib lib})
                       :repository {"github" (cond-> {:url url}
                                               (System/getenv "GITHUB_TOKEN")
                                               (assoc :username (System/getenv "GITHUB_ACTOR")
                                                      :password (System/getenv "GITHUB_TOKEN")))}}))

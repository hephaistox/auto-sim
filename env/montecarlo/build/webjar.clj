(ns webjar
  "Builds the webjar `com.github.hephaistox/demo-montecarlo` of the Monte-Carlo demonstrator (#47), the version
  drawing with auto-opti: the compiled bundle and the voice (`bb voice`) under the resource path
  `public/demos/montecarlo`, so a web app
  depending on the jar serves it from its classpath.

  Run with `bb webjar <version>`, which compiles the release bundle first. Published on GitHub Packages by the
  workflow `publish_montecarlo.yml`."
  (:require
   [clojure.tools.build.api :as b]))

(def lib 'com.github.hephaistox/demo-montecarlo)
(def bundle-dir
  "The release bundle, apart from the dev build of `bb montecarlo` (`target/webjar`), so a running watch cannot slip
  its development files in the jar."
  "target/demo-montecarlo")
(def class-dir "target/webjar-classes")

(defn jar
  "Packs the release bundle into `target/demo-montecarlo-<version>.jar`."
  [{:keys [version]
    :or {version "0.0.1-SNAPSHOT"}}]
  (let [version (str version)
        jar-file (format "target/%s-%s.jar" (name lib) version)]
    (b/delete {:path class-dir})
    (b/copy-dir {:src-dirs [bundle-dir]
                 :target-dir class-dir
                 :ignores [#"manifest\.edn" #".*\.map"]})
    (b/delete {:path (str class-dir "/public/demos/montecarlo/js/cljs-runtime")})
    (b/copy-dir {:src-dirs ["env/montecarlo/resources/demos"]
                 :target-dir (str class-dir "/public/demos")
                 :ignores [#"manifest\.edn"]})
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

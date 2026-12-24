(ns auto-sim.story-screen.browser-prop-test
  "Property tests of what the browser keeps between two visits (REQ-UI-016)."
  (:require
   [auto-sim.story-screen.browser   :as sut]
   [clojure.test.check.clojure-test :refer [defspec]]
   [clojure.test.check.generators   :as gen]
   [clojure.test.check.properties   :as prop]))

(defn- with-storage
  "Calls `f` with a `localStorage` in memory: Node has none by default."
  [f]
  (let [descriptor (js/Object.getOwnPropertyDescriptor js/globalThis "localStorage")
        kept (js/Map.)]
    (js/Object.defineProperty js/globalThis
                              "localStorage"
                              #js {:configurable true
                                   :value #js {:setItem #(.set kept %1 (str %2))
                                               :getItem #(if (.has kept %) (.get kept %) nil)}})
    (try (f)
         (finally (if descriptor
                    (js/Object.defineProperty js/globalThis "localStorage" descriptor)
                    (js-delete js/globalThis "localStorage"))))))

(defspec
 a-value-is-read-as-it-was-kept-test
 (prop/for-all
  [value (gen/map gen/keyword (gen/one-of [gen/keyword gen/boolean gen/small-integer gen/string]))]
  (with-storage #(do (sut/keep! "key" value) (= value (sut/kept "key"))))))

(ns auto-sim.story-screen.browser
  "What the screen of a story reads from the browser: numbers in the format of a language, colors of the page, parameters of the
  address, and the state kept between visits."
  (:require
   [auto-sim.ui.palette :refer [color]]
   [cljs.reader         :as reader]
   [clojure.string      :as str]))

(defn fmt
  "`x` with `digits` decimals, in the number format of `lang`."
  [lang x digits]
  (.toLocaleString x
                   (if (= lang :fr) "fr-FR" "en-US")
                   #js {:minimumFractionDigits digits
                        :maximumFractionDigits digits}))

(defn css-color
  "The value of the color `k` of the palette, for a canvas, which does not read CSS variables."
  [k]
  (let [css (color k)
        style (js/getComputedStyle js/document.documentElement)
        set-value #(let [v (str/trim (.getPropertyValue style %))] (when (seq v) v))]
    (or (some set-value (re-seq #"--[\w-]+" css)) (re-find #"#\w+" css))))

(defn address-param
  "The parameter `k` of the address, a string, `nil` when it is not there."
  [k]
  (.get (js/URLSearchParams. js/window.location.search) (name k)))

;; In EDN, and not by `auto-web.local-storage`, whose JSON loses the keywords. The browser may refuse its storage
;; (private browsing, blocked cookies): nothing is kept then.

(defn keep!
  "Keeps `value` under `storage-key` for the next visits."
  [storage-key value]
  (try (.setItem js/localStorage storage-key (pr-str value)) (catch :default _ nil)))

(defn kept
  "The value kept under `storage-key`, `nil` when there is none."
  [storage-key]
  (try (some-> (.getItem js/localStorage storage-key)
               reader/read-string)
       (catch :default _ nil)))

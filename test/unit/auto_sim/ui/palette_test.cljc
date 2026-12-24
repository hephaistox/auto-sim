(ns auto-sim.ui.palette-test
  (:require
   [auto-sim.ui.palette :as sut]
   [clojure.string      :as str]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(defn- luminance
  "The one of WCAG 2.2, of a color `#rrggbb`."
  [hex]
  (let [digits "0123456789abcdef"
        channel (fn [i]
                  (let [digit #(str/index-of digits (str/lower-case (subs hex % (inc %))))
                        v (/ (+ (* 16 (digit i)) (digit (inc i))) 255.0)]
                    (if (<= v 0.04045)
                      (/ v 12.92)
                      #?(:clj (Math/pow (/ (+ v 0.055) 1.055) 2.4)
                         :cljs (js/Math.pow (/ (+ v 0.055) 1.055) 2.4)))))]
    (+ (* 0.2126 (channel 1)) (* 0.7152 (channel 3)) (* 0.0722 (channel 5)))))

(defn- contrast
  [a b]
  (let [[low high] (sort [(luminance a) (luminance b)])] (/ (+ high 0.05) (+ low 0.05))))

(defn- default-color
  "The color of the palette when the page changes none."
  [k]
  (re-find #"#[0-9a-fA-F]{6}" (sut/color k)))

(def ^:private dark "The card and the page of the landing in dark mode." ["#1b1d22" "#22252b"])

(deftest contrasts-test
  (is (every? #(<= 4.5 (contrast (default-color %) (default-color :card)))
              [:text :muted :accent :green :red])
      "Texts (WCAG 1.4.3)")
  (is (every? #(<= 3 (contrast (default-color :control-line) %))
              (concat dark (map default-color [:card :soft :accent-soft])))
      "The edge of a button, light and dark (WCAG 1.4.11)")
  (is (every? #(<= 3 (contrast (default-color :band-line) %)) (cons (default-color :card) dark))
      "The edge of the interval of the chart"))

(deftest forced-colors-test
  (is (= (set (map #(second (re-find #"var\((--sim-[a-z-]+)" (sut/color %))) (keys sut/colors)))
         (set (keys sut/forced-colors)))
      "Every color of the palette has its system one"))

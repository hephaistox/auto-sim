(ns auto-sim.ui.time-picker-test
  (:require
   [auto-sim.ui.time-picker :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; An event of the browser, read the same way on both platforms
(deftype Target [value])
(deftype Event [target])

(defn- buttons
  "The four buttons, from the fast backward to the fast forward."
  [hiccup]
  (mapv #(get hiccup %) [2 3 5 6]))

(defn- input "The attributes of the cursor." [hiccup] (get-in hiccup [4 3 1]))

(defn- range-of [hiccup] ((juxt :min :value :max :disabled) (input hiccup)))

(defn- clicks
  "The times given by each button, then by the cursor put at `cursor`, for the picker built by `(build change-value-fn)`."
  [build cursor]
  (let [calls (atom [])
        hiccup (build #(swap! calls conj %))]
    (doseq [[_ {:keys [on-click]}] (buttons hiccup)] (on-click nil))
    ((:on-change (input hiccup)) (Event. (Target. cursor)))
    @calls))

(def ^:private tp-data
  {:min 30
   :max 90
   :time 35
   :step 2
   :fast-step 11})

(defn- dynamic-max
  "The end is discovered at 200."
  [{:keys [time]}]
  (when (and time (>= time 200)) 200))

(deftest get-time-test
  (is (= 40 (sut/get-time tp-data {:time 40})) "The time chosen first")
  (is (= 35 (sut/get-time tp-data {}) (sut/get-time tp-data nil)) "Else the one of the data")
  (is (= 30 (sut/get-time (dissoc tp-data :time) nil)) "Else the minimum")
  (is (= 0 (sut/get-time {} nil)) "Else 0")
  (is (= [30 90] (mapv #(sut/get-time tp-data {:time %}) [12 120])) "Clamped"))

(deftest update-time-test
  (is (= {:a 1
          :time 1200}
         (sut/update-time {:a 1} 1200))
      "Set as is")
  (is (= 90 (sut/get-time tp-data (sut/update-time {} 1200))) "Clamped when read"))

(deftest fixed-max-test
  (is (= [30 35 90 false] (range-of (sut/time-picker {} tp-data nil identity))))
  (is (= [30 90 90 false] (range-of (sut/time-picker {} tp-data {:time 120} identity))))
  (is (= [39 48 52 61 70] (clicks #(sut/time-picker {} tp-data {:time 50} %) "70")))
  (is (= [30 30 33 42 30] (clicks #(sut/time-picker {} tp-data {:time 31} %) "2"))
      "Never under the minimum")
  (is (= [78 87 90 90 90] (clicks #(sut/time-picker {} tp-data {:time 89} %) "1000"))
      "Never over the maximum"))

(deftest dynamic-max-test
  (let [tp-data (dissoc tp-data :max)
        picker (fn [time f] (sut/time-picker {} tp-data {:time time} f dynamic-max))]
    (is (= [30 100 120 false] (update (range-of (picker 100 identity)) 2 int))
        "Not discovered: the range is extended")
    (is (= [30 200 200 false] (range-of (picker 220 identity))) "Discovered")
    (is (= [89 98 102 111 120] (clicks (partial picker 100) "120")))
    (is (= [188 197 200 200 200] (clicks (partial picker 199) "238"))
        "Discovered by the move asked: the time given is already clamped")
    (is (= []
           (let [calls (atom [])]
             (picker 220 #(swap! calls conj %))
             @calls))
        "Rendering changes nothing")))

(deftest disabled-test
  (let [tp-data (dissoc tp-data :max)]
    (is (true? (last (range-of (sut/time-picker {} tp-data {:time 50} identity)))))
    (is (= [] (clicks #(sut/time-picker {} tp-data {:time 50} %) "70")) "Nothing is called")
    (is (every? #(get-in % [1 :disabled]) (buttons (sut/time-picker {} tp-data nil identity)))))
  (is (= [nil nil nil nil nil]
         (let [hiccup (sut/time-picker {} tp-data nil nil)]
           (conj (mapv #((get-in % [1 :on-click]) nil) (buttons hiccup))
                 ((:on-change (input hiccup)) (Event. (Target. "70"))))))
      "Without function to call"))

(deftest names-test
  (let [names (fn [opts]
                (let [hiccup (sut/time-picker opts tp-data nil identity)]
                  (conj (mapv #(get-in % [1 :aria-label]) (buttons hiccup))
                        (get-in hiccup [4 2]))))]
    (is (= ["Fast backward" "One step back" "One step forward" "Fast forward" "Time"] (names {})))
    (is (= ["Reculer vite" "Un pas en arrière" "Un pas en avant" "Avancer vite" "Date"]
           (names {:lang :fr})))
    (is (= "Date of the order" (last (names {:label "Date of the order"}))))))

(deftest call-forms-test
  (let [dynamic-data (dissoc tp-data :max)]
    (is (= (range-of (sut/time-picker {} tp-data nil identity))
           (range-of (sut/time-picker tp-data nil identity))))
    (is (= (range-of (sut/time-picker {} dynamic-data {:time 220} identity dynamic-max))
           (range-of (sut/time-picker dynamic-data {:time 220} identity dynamic-max)))
        "The dynamic maximum is seen without the options")
    (is (= (clicks #(sut/time-picker {} dynamic-data {:time 199} % dynamic-max) "238")
           (clicks #(sut/time-picker dynamic-data {:time 199} % dynamic-max) "238")))))

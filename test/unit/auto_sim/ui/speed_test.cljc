(ns auto-sim.ui.speed-test
  (:require
   [auto-sim.ui.speed :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; An event of the browser, read the same way on both platforms
(deftype Target [value])
(deftype Event [target])

(defn- event [value] (Event. (Target. value)))

(defn- attrs [[_ opts]] opts)

(deftest shown-value-test
  (let [shown (fn [& args] (:value (attrs (apply sut/time-speed args))))]
    (is (= 1 (shown {} [0.5 1 4] 1 identity 4)) "The index of the value")
    (is (= 2 (shown {} [0.5 1 4] nil identity 4) (shown {} [0.5 1 4] 12 identity 4))
        "Else the one of the default value")
    (is (= 0 (shown {} [0.5 1 4] 12 identity 10) (shown {} [0.5 1 4] nil identity))
        "Else the first")
    (is (= [0 2] ((juxt :min :max) (attrs (sut/time-speed [0.5 1 4] 1 identity)))))))

(deftest call-forms-test
  (let [rendered (fn [& args] (update (apply sut/time-speed args) 1 dissoc :on-change))]
    (is (= (rendered [0.5 1 4] nil identity 4) (rendered {} [0.5 1 4] nil identity 4)))
    (is (= (rendered [0.5 1 4] 1 identity) (rendered {} [0.5 1 4] 1 identity))))
  (is (= "w3-card" (:class (attrs (sut/time-speed {:class "w3-card"} [1] 1 identity))))
      "Options are merged"))

(deftest name-test
  (let [told (fn [opts]
               ((juxt :aria-label :aria-valuetext :lang)
                (attrs (sut/time-speed opts [0.5 1 4] 4 identity))))]
    (is (= ["Speed" "4" "en"] (told {})) "The value is told, not its index")
    (is (= ["Vitesse" "4" "fr"] (told {:lang :fr})))
    (is (= ["Speed of the machines" "4" "en"] (told {:label "Speed of the machines"})))))

(deftest on-change-test
  (let [chosen (fn [value]
                 (let [calls (atom [])]
                   (doseq [hiccup [(sut/time-speed {} [0.5 1 4] 1 #(swap! calls conj %) 4)
                                   (sut/time-speed [0.5 1 4] 1 #(swap! calls conj %) 4)]]
                     ((:on-change (attrs hiccup)) (event value)))
                   @calls))]
    (is (= [4 4] (chosen "2")) "The value at the index chosen, whatever the form of the call")
    (is (= [0.5 0.5] (chosen "-1")) "Clamped to the first one")
    (is (= [4 4] (chosen "12")) "Clamped to the last one")
    (is (= [] (chosen "")) "Not a number")
    (is (nil? ((:on-change (attrs (sut/time-speed {} [0.5 1 4] 1 nil 4))) (event "2")))
        "Nothing is called without a function")))

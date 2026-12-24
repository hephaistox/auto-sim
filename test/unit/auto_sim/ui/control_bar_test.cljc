(ns auto-sim.ui.control-bar-test
  (:require
   [auto-sim                       :as-alias sim]
   [auto-sim.engine.event-ordering :as sim-ordering]
   [auto-sim.engine.pilot          :as sim-pilot]
   [auto-sim.engine.scheduler      :as sim-engine]
   [auto-sim.ui.control-bar        :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

;; An event of the browser, read the same way on both platforms
(deftype Target [value])
(deftype Event [target])

(defn- attrs
  "The attributes of the buttons of `hiccup`, by the key of their text."
  [hiccup]
  (into {}
        (comp (filter #(and (vector? %) (= :button (first %))))
              (map (fn [[_ opts]] [(:title opts) opts])))
        (tree-seq vector? seq hiccup)))

(def ^:private pilot
  "Five events, one per date."
  (sim-pilot/start (sim-engine/initial-snapshot
                    #::sim{:sorter (sim-ordering/sorter (sim-ordering/fields ::sim/bucket))
                           :event-registry {:a (fn [event-return _ _] event-return)}}
                    0
                    {}
                    (for [i (range 5)]
                      #::sim{:type :a
                             :bucket i}))))

(defn- iteration-of [pilot] (::sim/iteration (sim-pilot/current pilot)))

(deftest every-button-acts-test
  (let [clicked (atom [])
        actions (into {}
                      (for [k [:rewind :back :play :pause :step :fast-forward]]
                        [k #(swap! clicked conj k)]))
        click-all (fn [opts]
                    (reset! clicked [])
                    (doseq [[_ {:keys [on-click]}] (attrs (sut/buttons (merge {:tr identity
                                                                               :actions actions}
                                                                              opts)))]
                      (on-click :event))
                    (set @clicked))]
    (is (= #{:rewind :back :play :step :fast-forward} (click-all {})))
    (is (= #{:rewind :back :pause :step :fast-forward} (click-all {:playing? true})))))

(deftest disabled-test
  (let [disabled (fn [opts]
                   (into #{}
                         (keep (fn [[k v]] (when (:disabled v) k)))
                         (attrs (sut/buttons (assoc opts :tr identity)))))]
    (is (= #{} (disabled {})))
    (is (= #{:rewind :back} (disabled {:at-start? true})))
    (is (= #{:step :fast-forward} (disabled {:at-end? true})))
    (is (= #{:play} (disabled {:ended? true})))
    (is (= #{}
           (disabled {:ended? true
                      :playing? true}))
        "A play can always be paused")))

(deftest pilot-actions-test
  (let [state (atom pilot)
        {:keys [rewind back step fast-forward]} (sut/pilot-actions #(swap! state %) nil)
        after (fn [action] (action) (iteration-of @state))
        start (iteration-of pilot)]
    (is (= (+ start 1) (after step)))
    (is (= (+ start 2) (after step)))
    (is (= (+ start 1) (after back)))
    (is (= (+ start 5) (after fast-forward)))
    (is (= {:at-start? false
            :at-end? true
            :ended? true}
           (sut/pilot-limits @state nil)))
    (is (= start (after rewind)))
    (is (= {:at-start? true
            :at-end? false
            :ended? false}
           (sut/pilot-limits @state nil)))))

(deftest max-iteration-test
  (let [state (atom pilot)
        {:keys [fast-forward]} (sut/pilot-actions #(swap! state %) 3)]
    (fast-forward)
    (is (= 3 (iteration-of @state)))
    (is (:at-end? (sut/pilot-limits @state 3)))
    (is (not (:at-end? (sut/pilot-limits @state 4))))))

(defn- last-input
  [hiccup]
  (->> hiccup
       (tree-seq vector? seq)
       (filter #(and (vector? %) (= :input (first %))))
       last))

(deftest iteration-of-test
  (is (= [0 12 7] (mapv sut/iteration-of ["0" "12" " 7 "])))
  (is (every? nil? (map sut/iteration-of ["" nil "-1" "2.5" "1e3" "abc" "12a"]))))

(deftest iteration-refused-test
  (let [refused (atom [])
        chosen (atom [])
        opts {:tr identity
              :on-refused #(swap! refused conj %)}
        shown (fn [opts]
                (let [hiccup (sut/iteration-input opts 2 identity)]
                  [(:value (second (last-input hiccup)))
                   (:aria-invalid (second (last-input hiccup)))
                   (peek (peek hiccup))]))
        type! (fn [text]
                ((:on-change (second (last-input
                                      (sut/iteration-input opts 2 #(swap! chosen conj %)))))
                 (Event. (Target. text))))]
    (doseq [text ["4" "4x" ""]] (type! text))
    (is (= [4] @chosen))
    (is (= [nil "4x" ""] @refused) "Told until another one is accepted")
    (is (= ["2" false nil] (shown opts)))
    (is (= ["4x" true "« 4x » :iteration-refused"] (shown (assoc opts :refused "4x")))
        "The text stays, with what is expected")
    (is (= ["" true :iteration-missing] (shown (assoc opts :refused ""))))))

(deftest inputs-test
  (let [chosen (atom [])
        choose #(swap! chosen conj %)
        [_ _ _ [_ cursor]] (sut/cursor {:min 0
                                        :max 9
                                        :value 2}
                                       choose
                                       "left"
                                       "right")
        [_ input] (last-input (sut/iteration-input {:tr identity} 2 choose))]
    (is (= [0 9 2] ((juxt :min :max :value) cursor)))
    ((:on-change cursor) (Event. (Target. "7")))
    ((:on-change input) (Event. (Target. "4")))
    ((:on-change input) (Event. (Target. "")))
    (is (= [7 4] @chosen) "A field emptied is no iteration")))

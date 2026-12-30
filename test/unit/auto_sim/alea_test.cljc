(ns auto-sim.alea-test
  (:require
   [auto-sim.alea :as sut]
   #?(:clj [clojure.test :refer [deftest is]]
      :cljs [cljs.test :refer [deftest is] :include-macros true])))

(def seed #uuid "e85427c1-ed25-4ed4-9b11-52238d268265")

(deftest prng-test
  (is (= (let [p (sut/prng seed)] (vec (repeatedly 5 #(sut/as-double p 0 1))))
         (let [p (sut/prng seed)] (vec (repeatedly 5 #(sut/as-double p 0 1)))))
      "The same seed gives the same draws")
  (is (nil? (sut/prng "not a uuid")) "A wrong seed builds no generator (option C, #61)"))

(deftest copy-test
  (let [draws (fn [p] (vec (repeatedly 3 #(sut/as-double p 0 1))))
        p (sut/prng seed)]
    (is (= [0.5132671532867754 0.26767844163276944] (vec (take 2 (draws (sut/prng seed)))))
        "The same values on the JVM and in JavaScript (REQ-NFR-001)")
    (sut/as-double p 0 1)
    (let [c (sut/copy p)]
      (is (= (draws c) (draws p)) "The copy draws the same values, without advancing the other"))
    (is (= (draws (sut/prng seed :fastest)) (draws (sut/copy (sut/prng seed :fastest))))
        "The fastest one too")))

(deftest distribution-test
  (let [d (sut/distribution {:auto-opti/dstb-name :uniform
                             :auto-opti/a 10
                             :auto-opti/b 15}
                            (sut/prng seed))]
    (is (every? #(<= 10 % 15) (repeatedly 20 #(sut/draw d))) "Draws follow the distribution"))
  (is (= 3 (sut/resolve 3)) "A number resolves to itself"))

(deftest replication-seed-test
  (is (= (sut/replication-seed seed 4) (sut/replication-seed seed 4))
      "The same master seed and number give the same replication seed (#40)")
  (is (every? uuid? (map #(sut/replication-seed seed %) (range 5))) "Seeds are uuids")
  (is (= 5 (count (set (map #(sut/replication-seed seed %) (range 5)))))
      "Seeds differ from one replication to the other"))

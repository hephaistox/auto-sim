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
  (is (nil? (sut/prng "not a uuid")) "A wrong seed builds no generator (option C, D-48)"))

(deftest distribution-test
  (let [d (sut/distribution {:auto-opti/dstb-name :uniform
                             :auto-opti/a 10
                             :auto-opti/b 15}
                            (sut/prng seed))]
    (is (every? #(<= 10 % 15) (repeatedly 20 #(sut/draw d))) "Draws follow the distribution"))
  (is (= 3 (sut/resolve 3)) "A number resolves to itself"))

(deftest replication-seeds-test
  (is (= (take 5 (sut/replication-seeds seed)) (take 5 (sut/replication-seeds seed)))
      "The same master seed gives the same replication seeds (D-50)")
  (is (every? uuid? (take 5 (sut/replication-seeds seed))) "Seeds are uuids")
  (is (= 5 (count (set (take 5 (sut/replication-seeds seed)))))
      "Seeds differ from one replication to the other"))

(deftest replication-seeds-portable-test
  (is (= [#uuid "d1397c3c-7b23-ed33-5564-976622253a40"
          #uuid "d30542de-1ede-1353-c86d-b6495eb42474"
          #uuid "883fbf18-2c8b-f6bb-836b-545f0a8ae4a9"]
         (take 3 (sut/replication-seeds seed)))
      "Same seeds on the JVM and in JavaScript (values found on the JVM)"))

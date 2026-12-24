(ns auto-sim.doc-examples-test
  "Runs the examples of the guides of `docs/demos` (socle:REQ-LIV-009): the `clojure` blocks of a guide, one after the
  other in a namespace of their own; a form followed by `;; => value` must give this value. Reads files: JVM only."
  (:require
   [clojure.java.io :as io]
   [clojure.string  :as str]
   [clojure.test    :refer [deftest is testing]]))

(defn- blocks
  "The `clojure` blocks of the text of a guide."
  [text]
  (map second (re-seq #"(?ms)^```clojure\n(.*?)^```" text)))

(defn- read-all
  "The forms of `text`, read in the current namespace."
  [text]
  (let [reader (java.io.PushbackReader. (io/reader (char-array text)))]
    (doall (take-while #(not= ::end %) (repeatedly #(read {:eof ::end} reader))))))

(defn- run-example
  "Runs the forms of `text`; checks the last one against `expected`, when there is one."
  [text expected]
  (let [result (reduce (fn [_ form] (eval form)) nil (read-all text))]
    (when expected (is (= (first (read-all expected)) result) (str/trim text)))))

(defn- run-block
  "Runs a block, by parts, each one ended by its `;; => value`."
  [block]
  (loop [lines (str/split-lines block)
         part []]
    (if-let [[line & others] (seq lines)]
      (if-let [[_ expected] (re-matches #";; => (.*)" line)]
        (do (run-example (str/join "\n" part) expected) (recur others []))
        (recur others (conj part line)))
      (run-example (str/join "\n" part) nil))))

(deftest guides-test
  (doseq [guide (filter #(str/ends-with? (.getName %) ".md") (file-seq (io/file "docs/demos")))]
    (testing (.getName guide)
      (let [examples (blocks (slurp guide))
            guide-ns (gensym "guide")]
        (is (seq examples))
        (binding [*ns* (create-ns guide-ns)]
          (refer-clojure)
          (run! run-block examples))
        (remove-ns guide-ns)))))

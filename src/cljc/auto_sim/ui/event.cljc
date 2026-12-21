(ns auto-sim.ui.event "The events of the browser, read by the user interface components.")

(defn int-value
  "The value of the input which fired `e`, as an integer, the decimals being dropped; `nil` when it is not a number."
  [e]
  (some-> e
          .-target
          .-value
          str
          parse-double
          long))

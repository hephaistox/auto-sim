(ns auto-sim.ui.animation
  "Moves an element across the time of a simulation: where it is at a date, and a clock making the date advance.

  The clock is an atom of the client, a reagent one to be displayed, a map of the `:time` shown, of its `:speed`, in units of
  time per second, 10 by default, and of `:playing?`, read by the client and changed by [[start!]] and [[stop!]]."
  (:require
   [auto-sim.ui.story-screen.browser :as sim-browser]))

(defn trajectory
  "Where an element is at the date `t`, going from `src` to `dst`, two maps of `:x`, `:y` and `:t`, in a straight line:
  at its start before, at its end after."
  [t src dst]
  (let [{x-src :x
         y-src :y
         t-src :t}
        src
        {x-dst :x
         y-dst :y
         t-dst :t}
        dst]
    (cond
      (>= t t-dst) dst
      (<= t t-src) src
      :else (let [i (/ (- t t-src) (- t-dst t-src))]
              {:x (+ x-src (* i (- x-dst x-src)))
               :y (+ y-src (* i (- y-dst y-src)))}))))

(def still-interval-ms
  "The interval between two dates shown when the user asked for less motion: the elements then go from place to place
  rather than slide."
  1000)

(defn stop!
  "Stops the clock, where it is."
  [clock]
  (some-> (:timer @clock)
          js/clearInterval)
  (swap! clock assoc :timer nil :playing? false))

(defn start!
  "Makes the time of the `clock` advance from where it is, shown every `interval-ms`; a clock started again has one timer
  only."
  [clock interval-ms]
  (stop! clock)
  (let [last-ms (atom (js/Date.now))
        advance! (fn []
                   (let [now (js/Date.now)
                         elapsed (/ (- now @last-ms) 1000)]
                     (reset! last-ms now)
                     (swap! clock (fn [{:keys [speed]
                                        :or {speed 10}
                                        :as value}]
                                    (update value :time (fnil + 0) (* speed elapsed))))))]
    (swap! clock assoc
      :playing? true
      :timer (js/setInterval
              advance!
              (if (sim-browser/reduced-motion?) (max still-interval-ms interval-ms) interval-ms)))))

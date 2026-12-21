(ns auto-sim.ui.palette
  "The colors of the demonstrators: CSS variables the host page can set, with the palette of the landing as default.")

(def colors
  "The variables `--sim-*`, else `--mc-*`, the names of the first demonstrator, Monte-Carlo, which the landing sets."
  {:text "var(--sim-text, var(--mc-text, #2c3e50))"
   :muted "var(--sim-muted, var(--mc-muted, #5b6470))"
   ;; #a65200 and not the #b35900 of the landing: 5:1 on the soft accent, the 4.5:1 of WCAG AA (4.4 with #b35900)
   :accent "var(--sim-accent, var(--mc-accent, #a65200))"
   :accent-soft "var(--sim-accent-soft, var(--mc-accent-soft, #fff3e0))"
   ;; Text and icons drawn on the accent: white on the dark orange, dark on the light orange of a dark mode
   :on-accent "var(--sim-on-accent, var(--mc-on-accent, #ffffff))"
   :green "var(--sim-green, var(--mc-green, #2e7d32))"
   :red "var(--sim-red, var(--mc-red, #c62828))"
   :faded-green "var(--sim-faded-green, var(--mc-faded-green, #a5d6a7))"
   :faded-red "var(--sim-faded-red, var(--mc-faded-red, #ef9a9a))"
   :line "var(--sim-line, var(--mc-line, #e3e6ea))"
   :card "var(--sim-card, var(--mc-card, #ffffff))"
   :soft "var(--sim-soft, var(--mc-soft, #f7f8fa))"
   :band "var(--sim-band, var(--mc-band, #ffe0b2))"
   :curve "var(--sim-curve, var(--mc-curve, #2c3e50))"})

(defn color "The CSS value of the color `k` of the palette." [k] (get colors k))

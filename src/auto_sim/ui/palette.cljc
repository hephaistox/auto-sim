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
   ;; The edge of a button or a field: 3:1 on the card, the page and the soft accent, light and dark (WCAG 1.4.11)
   :control-line "var(--sim-control-line, var(--mc-control-line, #7d8894))"
   :card "var(--sim-card, var(--mc-card, #ffffff))"
   :soft "var(--sim-soft, var(--mc-soft, #f7f8fa))"
   :band "var(--sim-band, var(--mc-band, #ffe0b2))"
   ;; The edge of the band, too pale by itself: 3:1 on the card, light and dark
   :band-line "var(--sim-band-line, var(--mc-band-line, #c27a1c))"
   :curve "var(--sim-curve, var(--mc-curve, #2c3e50))"})

(defn color "The CSS value of the color `k` of the palette." [k] (get colors k))

(def forced-colors
  "The variables of the palette when the browser forces the colors of the user (`forced-colors: active`), to put in the
  style of the element around a drawing: the browser changes the colors of the texts and of the boxes, never those of
  an SVG drawing, which would stay dark on a dark background."
  {"--sim-text" "CanvasText"
   "--sim-muted" "CanvasText"
   "--sim-accent" "Highlight"
   "--sim-accent-soft" "Canvas"
   "--sim-on-accent" "HighlightText"
   "--sim-green" "CanvasText"
   "--sim-red" "LinkText"
   "--sim-faded-green" "GrayText"
   "--sim-faded-red" "LinkText"
   "--sim-line" "GrayText"
   "--sim-control-line" "ButtonBorder"
   "--sim-card" "Canvas"
   "--sim-soft" "Canvas"
   "--sim-band" "Canvas"
   "--sim-band-line" "Highlight"
   "--sim-curve" "CanvasText"})

(def visually-hidden
  "The style of a text for the assistive technologies only."
  {:position "absolute"
   :width "1px"
   :height "1px"
   :margin "-1px"
   :padding 0
   :overflow "hidden"
   :clip-path "inset(50%)"
   :white-space "nowrap"
   :border 0})

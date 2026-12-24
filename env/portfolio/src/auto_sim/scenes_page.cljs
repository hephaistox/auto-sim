(ns auto-sim.scenes-page
  "The scenes of the portfolio, each one alone in a page, `?scene=<namespace>/<name>`, to be checked by a browser without a
  user (`bb portfolio-check`): the interface of the portfolio, a tool of others, is not what is checked. Without a scene
  asked, the page lists them, in `window.simScenes` too."
  (:require
   [auto-sim.portfolio]
   [clojure.string    :as str]
   [portfolio.adapter :as adapter]
   [portfolio.data    :as data]))

(defn- scene-name [{:keys [id]}] (subs (str id) 1))

(defn init
  []
  (let [asked (.get (js/URLSearchParams. js/window.location.search) "scene")
        by-name (into (sorted-map) (map (juxt scene-name identity)) (vals @data/scenes))
        page (js/document.getElementById "scene")
        title (js/document.createElement "h1")]
    (set! (.-simScenes js/window) (clj->js (keys by-name)))
    (set! (.-textContent title) (if asked (:title (by-name asked)) "Scenes"))
    (.before page title)
    (if-let [scene (by-name asked)]
      (adapter/render-component (assoc scene :component ((:component-fn scene))) page)
      (set! (.-textContent page) (str/join ", " (keys by-name))))))

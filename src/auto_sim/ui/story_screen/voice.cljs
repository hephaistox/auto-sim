(ns auto-sim.ui.story-screen.voice
  "Reads a text aloud in the browser (#76): its recording, made by `bb voice`, else the speech synthesis of the browser
  when the file is missing. One text at a time: a new one silences the previous one.

  A browser may refuse to play a sound before the visitor has touched the page (autoplay policy): the caller is told.

  `playing` is an atom of the caller, holding the recording being played, `nil` when there is none."
  (:require
   [auto-sim.ui.story-screen.browser :as sim-browser]
   [clojure.string                   :as str]))

(defn available? "Whether the browser plays recordings." [] (exists? js/Audio))

(defn- synthesis? [] (exists? js/window.speechSynthesis))

(defn silence!
  "Stops the reading; its `on-end` is not called."
  [playing]
  (let [a @playing]
    (reset! playing nil)
    (some-> a
            .pause))
  (when (synthesis?) (.cancel js/window.speechSynthesis)))

(defn set-rate!
  "Changes the pace of the recording being played."
  [playing rate]
  (some-> @playing
          (set! -playbackRate rate)))

(defn- rank
  "The best voices of the systems first: natural (Edge), premium or enhanced (macOS), Google (Chrome)."
  [voice]
  (let [n (str/lower-case (.-name voice))]
    (cond
      (str/includes? n "natural") 0
      (str/includes? n "premium") 1
      (or (str/includes? n "enhanced") (str/includes? n "amélioré")) 2
      (str/includes? n "google") 3
      :else 4)))

(defn- best-voice
  [lang]
  (->> (.getVoices js/window.speechSynthesis)
       (filter #(str/starts-with? (.-lang %) (name lang)))
       (sort-by rank)
       first))

(defn- synthesize!
  "Reads `text` with the best voice of the browser at `rate`, then calls `on-end`; when there is none, calls `on-end` at
  once."
  [{:keys [text lang rate on-end]}]
  (if-not (synthesis?)
    (on-end)
    (let [u (js/SpeechSynthesisUtterance. text)]
      (set! (.-lang u) (sim-browser/locale lang))
      (set! (.-rate u) rate)
      (some->> (best-voice lang)
               (set! (.-voice u)))
      (set! (.-onend u) on-end)
      (.speak js/window.speechSynthesis u))))

(defn speak!
  "Reads the recording at `:url`, else `:text` in `:lang` with the voice of the browser, at the pace `:rate`, then calls
  `:on-end`. `:on-duration` is called with the seconds of the recording, at its normal pace, when they are known.
  `:on-refused` is called when the browser refuses to play it before the visitor has touched the page: its own voice
  would be refused as well, it is not tried."
  [playing
   {:keys [url rate on-duration on-end on-refused]
    :as reading}]
  (silence! playing)
  (let [a (js/Audio. url)
        ;; Nothing is called for a reading silenced since. A missing file is told twice, by the error of the audio and by
        ;; the refused promise of play: the browser's voice reads it once, not twice, its second reading cut by the next
        ;; text when the first one ends.
        fallback #(when (identical? a @playing) (reset! playing nil) (synthesize! reading))]
    (reset! playing a)
    (set! (.-playbackRate a) rate)
    (set! (.-onloadedmetadata a)
          #(when (and (identical? a @playing) (js/isFinite (.-duration a)))
             (on-duration (.-duration a))))
    (set! (.-onended a) #(when (identical? a @playing) (on-end)))
    (set! (.-onerror a) fallback)
    (some-> (.play a)
            (.catch (fn [e]
                      (if (= "NotAllowedError" (.-name e))
                        (when (identical? a @playing) (reset! playing nil) (on-refused))
                        (fallback)))))))

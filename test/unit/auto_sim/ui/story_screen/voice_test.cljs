(ns auto-sim.ui.story-screen.voice-test
  "The voice with a browser faked: an audio whose file is missing, and a speech synthesis counting what it reads."
  (:require
   [auto-sim.ui.story-screen.voice :as sut]
   [cljs.test                      :refer [async deftest is]]))

(defn- fake-browser!
  "An `Audio` whose file is missing, told as a browser does, by its error and by the refused promise of `play`; the
  texts given to the speech synthesis are pushed to `spoken`. Returns the function putting the browser back."
  [spoken]
  (let [window (.-window js/globalThis)
        audio (.-Audio js/globalThis)
        synthesis (.-speechSynthesis js/globalThis)
        utterance (.-SpeechSynthesisUtterance js/globalThis)]
    ;; Node has no window
    (set! (.-window js/globalThis) js/globalThis)
    (set! (.-Audio js/globalThis)
          (fn [_url]
            (this-as a
                     (set! (.-play a)
                           (fn []
                             (js/setTimeout #(some-> (.-onerror a)
                                                     (.call a))
                                            0)
                             (js/Promise.reject (doto (js/Error. "missing")
                                                  (set! -name "NotSupportedError")))))
                     (set! (.-pause a) (fn []))
                     a)))
    (set! (.-SpeechSynthesisUtterance js/globalThis)
          (fn [text] (this-as u (set! (.-text u) text) u)))
    (set! (.-speechSynthesis js/globalThis)
          #js {:speak #(swap! spoken conj (.-text %))
               :cancel (fn [])
               :getVoices (fn [] #js [])})
    #(do (set! (.-Audio js/globalThis) audio)
         (set! (.-speechSynthesis js/globalThis) synthesis)
         (set! (.-SpeechSynthesisUtterance js/globalThis) utterance)
         (set! (.-window js/globalThis) window))))

(deftest missing-recording-test
  (let [spoken (atom [])
        playing (atom nil)
        restore! (fake-browser! spoken)]
    (sut/speak! playing
                {:url "/missing.mp3"
                 :text "Bonjour."
                 :lang :fr
                 :rate 1
                 :on-duration (fn [_])
                 :on-end (fn [])
                 :on-refused (fn [])})
    (async done
           (js/setTimeout (fn []
                            (is (= ["Bonjour."] @spoken)
                                "The browser's voice reads it once, not once per error")
                            (restore!)
                            (sut/silence! playing)
                            (done))
                          50))))

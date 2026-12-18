(ns voice
  "Records the voice of the Monte-Carlo demonstrator (#47): one MP3 per paragraph of the story, per level of reading and per language, read
  by Piper (https://github.com/OHF-Voice/piper1-gpl), a text to speech running offline. The files are recorded once,
  here, and delivered with the demonstrator: the visitors only play them.

  Only the paragraphs whose text changed are recorded again; `manifest.edn` keeps the text of each file, the test
  `auto-sim.demo.montecarlo-voice-test` checks it matches the story.

  Needs Piper and its voices, by default in `~/.local/share/piper`:
  python3.13 -m venv ~/.local/share/piper/venv && ~/.local/share/piper/venv/bin/pip install piper-tts
  ~/.local/share/piper/venv/bin/python -m piper.download_voices --download-dir ~/.local/share/piper/voices \\
    fr_FR-siwis-medium en_US-ljspeech-high
  and lame (MP3 encoder). The environment variables `PIPER` and `PIPER_VOICES` change these paths."
  (:require
   [babashka.fs      :as fs]
   [babashka.process :as p]
   [clojure.edn      :as edn]
   [clojure.pprint   :as pprint]
   [clojure.string   :as str]))

(def dir
  "The voice, served at /demos/montecarlo/voice."
  "env/montecarlo/resources/demos/montecarlo/voice")

(def voices
  "Voice of each language; their licenses allow any use: SIWIS is CC BY 4.0 (credited on the screen), LJ Speech is
  in the public domain."
  {"fr" "fr_FR-siwis-medium"
   "en" "en_US-ljspeech-high"})

(defn- home [path] (str (fs/home) "/.local/share/piper/" path))

(defn- texts
  "The file and text of every paragraph, from the story itself."
  []
  (->
    (p/shell
     {:out :string}
     "clojure" "-M"
     "-e"
     "(require 'auto-sim.story 'auto-sim.demo.montecarlo-scene) (prn (auto-sim.story/voice-texts auto-sim.demo.montecarlo-scene/story))")
    :out
    edn/read-string))

(defn- record!
  [piper voices-dir file text]
  (let [wav (str (fs/create-temp-file {:suffix ".wav"}))
        mp3 (str dir "/" file)]
    (fs/create-dirs (fs/parent mp3))
    (p/shell {:in text
              :out :string
              :err :string}
             piper
             "-m" (str voices-dir "/" (voices (first (str/split file #"/"))) ".onnx")
             "--sentence-silence" "0.35"
             "-f" wav)
    (p/shell "lame" "--quiet" "-m" "m" "-b" "48" wav mp3)
    (fs/delete wav)
    (println "Recorded" mp3)))

(defn -main
  [& _]
  (let [piper (or (System/getenv "PIPER") (home "venv/bin/piper"))
        voices-dir (or (System/getenv "PIPER_VOICES") (home "voices"))
        manifest-file (str dir "/manifest.edn")
        manifest (if (fs/exists? manifest-file) (edn/read-string (slurp manifest-file)) {})
        texts (texts)]
    (doseq [[file text] texts
            :when (or (not= text (manifest file)) (not (fs/exists? (str dir "/" file))))]
      (record! piper voices-dir file text))
    (doseq [f (fs/glob dir "**.mp3")
            :let [file (str (fs/relativize dir f))]
            :when (not (contains? texts file))]
      (fs/delete f)
      (println "Removed" (str f)))
    (spit manifest-file (with-out-str (pprint/pprint (into (sorted-map) texts))))
    (println (count texts) "files in" dir)))

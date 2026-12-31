(ns auto-sim.story
  "A story told over a simulation, in scenes (#74, US-043): the functions reading it, the story given as argument.

  This namespace holds no scene: a demonstrator writes its own story and passes it. A story is a map:

  * `:scenes`, the vector of its scenes, played one after the other;
  * `:langs`, its languages, e.g. `[:fr :en]`;
  * `:levels`, its levels of reading, from the one needing nothing to know to the one of the expert;
  * `:default-level`, the level told when nothing else is chosen, one of `:levels`;
  * `:intro`, optional, the `:title` and the `:text`, by language, of the page before the story, shown and never read aloud;
  * `:say-as`, optional, how to read aloud some words of its texts, e.g. `{\"π\" \"pi\"}`.

  A scene is a map:

  * `:id`, its name, unique in the story, also the name of its voice files;
  * `:title` and `:text`, by language; `**…**` marks the words to emphasize;
  * `:say`, optional, by language, the text as read aloud when it differs;
  * `:levels`, optional, by level of reading: the `:text` and `:say` written for that level, else the scene's own;
  * `:reveal`, the parts of the screen it reveals, kept by the next scenes;
  * `:focus`, the views it puts the focus on, none for all of them;
  * `:draws`, `[from to]`, the number of draws at its start and at its end; a scene starts where the previous one ends;
  * `:tutorial?`, a scene telling how to use the screen, not the method: it draws nothing, the visitor may leave it
    out;
  * `:look`, `:draws-after`, `:draw-first?`, how the reader plays it (see the reader of the demonstrator).

  [[anomalies]] checks a story, without Malli (#59): the anomalies are data."
  (:require
   [clojure.string :as str]))

(defn scene "The scene `i` of `story`." [story i] (get-in story [:scenes i]))

(defn scene-count "The number of scenes of `story`." [story] (count (:scenes story)))

(defn revealed
  "The parts of the screen revealed at the scene `i` of `story`: the ones of that scene and of the previous ones."
  [story i]
  (into #{} (mapcat :reveal) (take (inc i) (:scenes story))))

(defn scene-of
  "The scene of `story` showing `n` draws: the first one ending at or after `n`, else the last one."
  [story n]
  (or (first (keep-indexed (fn [i {[_ to] :draws}]
                             (when (<= n to) i))
                           (:scenes story)))
      (dec (scene-count story))))

(defn text
  "The text of the scene `i` of `story` at the `level` of reading, in `lang`: the one written for this level under
  `:levels`, else the scene's own."
  [story i level lang]
  (let [{:keys [text]
         :as scene}
        (scene story i)]
    (or (get-in scene [:levels level :text lang]) (get text lang))))

(defn spoken
  "The text of the scene `i` of `story` at the `level` of reading as it is read aloud, in `lang`: the `:say` of that
  level if the level is written, else the scene's own `:say`; without one, its text without the marks of emphasis,
  the words of `:say-as` replaced by their reading."
  [story i level lang]
  (let [scene (scene story i)
        own (get-in scene [:levels level])
        say (if own (:say own) (:say scene))]
    (or (get say lang)
        (reduce-kv str/replace (str/replace (text story i level lang) "**" "") (:say-as story)))))

(def pause-seconds "The silence between the reading of a scene and the next one." 1.2)

(def ^:private seconds-by-word
  "Measured on the recorded voices: from 0.32 to 0.37, with the language and the level."
  0.35)

(defn duration
  "How long `story` lasts read aloud at the `level` of reading in `lang`, in seconds. It is estimated from the number of
  words: the recordings are not loaded yet when it is asked."
  [story level lang]
  (reduce (fn [seconds i]
            (let [{:keys [look draws-after]} (scene story i)
                  words (count (re-seq #"\S+" (spoken story i level lang)))]
              (+ seconds (* seconds-by-word words) (or look 0) (or draws-after 0) pause-seconds)))
          0
          (range (scene-count story))))

(defn voice-file
  "The audio file reading the scene `i` of `story` at the `level` of reading in `lang`, relative to the directory of
  the voice; named after the scene, so that a scene added does not change the files of the others."
  [story level lang i]
  (str (name lang) "/" (name level) "/" (name (:id (scene story i))) ".mp3"))

(defn voice-texts
  "Every audio file of `story`, with the text it reads: one per language, level of reading and scene."
  [story]
  (into (sorted-map)
        (for [lang (:langs story)
              level (:levels story)
              i (range (scene-count story))]
          [(voice-file story level lang i) (spoken story i level lang)])))

(defn anomalies
  "The anomalies of `story`, as data, empty when there is none: each one names its `:anomaly`, and `:scene`, the id of
  the scene, or its index when it has no id."
  [{:keys [scenes langs levels default-level intro]}]
  (let [ids (map-indexed (fn [i {:keys [id]}] (or id i)) scenes)]
    (vec
     (concat (when-not (seq scenes) [{:anomaly :no-scene}])
             (when-not (some #{default-level} levels)
               [{:anomaly :default-level-unknown
                 :level default-level}])
             (when intro
               (for [k [:title :text]
                     lang langs
                     :when (str/blank? (get-in intro [k lang]))]
                 {:anomaly :no-intro
                  :missing k
                  :lang lang}))
             (for [[id n] (frequencies ids)
                   :when (> n 1)]
               {:anomaly :duplicate-id
                :scene id})
             (for [[id
                    {:keys [title text draws tutorial?]
                     :as scene}]
                   (map vector ids scenes)
                   anomaly (concat (when-not (keyword? (:id scene)) [{:anomaly :no-id}])
                                   (for [lang langs
                                         :when (str/blank? (get title lang))]
                                     {:anomaly :no-title
                                      :lang lang})
                                   (for [lang langs
                                         :when (str/blank? (get text lang))]
                                     {:anomaly :no-text
                                      :lang lang})
                                   (let [[from to] draws]
                                     (cond
                                       (not (and (integer? from) (integer? to) (<= 0 from to)))
                                       [{:anomaly :bad-draws
                                         :draws draws}]
                                       (and tutorial? (not= from to)) [{:anomaly :tutorial-draws
                                                                        :draws draws}])))]
               (assoc anomaly :scene id))
             (for [[[id-a {[_ to] :draws}] [id-b {[from _] :draws}]]
                   (partition 2 1 (map vector ids scenes))
                   :when (not= to from)]
               {:anomaly :draws-gap
                :scene id-b
                :after id-a})))))

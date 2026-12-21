(ns auto-sim.engine.middleware
  "Middlewares around the event executions, the functions `(f event-return event bucket)` of the event registry (see
  `auto-sim.engine.discrete-event`).

  A middleware takes such a function, called here `handler`, and returns another one. The engine applies none by itself:
  [[wrap-event-registry]] applies them to every event of a model."
  (:require
   [auto-sim :as-alias sim]))

(defn wrap-tap-request
  "Wrap an handler to tap the request"
  [handler]
  (fn [event-return event bucket]
    (tap> {:event-return event-return
           :event event
           :bucket bucket})
    (handler event-return event bucket)))

(defn wrap-tap-response
  "Wrap an handler to tap the response"
  [handler]
  (fn [event-return event bucket]
    (let [response (handler event-return event bucket)]
      (tap> {:event-return event-return
             :event event
             :bucket bucket
             :response response})
      response)))

(defn wrap-rendering
  "Wrap the `handler` to apply the rendering function `rendering-fn` to the state it returns."
  [rendering-fn handler]
  (fn [event-return event bucket]
    (let [response (handler event-return event bucket)]
      (rendering-fn (::sim/state response))
      response)))

(defn wrap
  "Wrap the `handler` with the middlewares.

  Returns the handler value wrapped in all the middlewares, the last one is the outermost."
  [middlewares handler]
  (reduce (fn [handler middleware] (middleware handler)) handler middlewares))

(defn wrap-event-registry
  "The `model` with every event execution of its registry wrapped in the `middlewares`."
  [model middlewares]
  (update model ::sim/event-registry update-vals (partial wrap middlewares)))

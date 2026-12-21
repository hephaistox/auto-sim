(ns auto-sim.engine.entity-test
  (:require
   #?(:clj [clojure.test :refer [deftest is testing]]
      :cljs [cljs.test :refer [deftest is testing] :include-macros true])
   [auto-sim               :as-alias sim]
   [auto-sim.engine.entity :as sut]))

(deftest create-test
  (is (= #::sim{:entity {:uuid-1 #::sim{:created 3
                                        :living 3
                                        :entity-state {:foo :bar}}}}
         (sut/create {} 3 :foo-entity :uuid-1 {:foo :bar}))
      "Adding a new entity that was not existing before.")
  (is
   (= {::sim/entity {:uuid-1 #::sim{:created 4
                                    :entity-state {:foo :c
                                                   :a :b}
                                    :errors [#::sim{:why ::sim/already-created
                                                    :entity-name :foo-entity
                                                    :entity-id :uuid-1
                                                    :bucket 5
                                                    :entity-state {:foo :bar}}]}}
       ::sim/entities-in-error [:uuid-1]}
      (sut/create #::sim{:entity {:uuid-1 #::sim{:created 4
                                                 :entity-state {:a :b
                                                                :foo :c}}}}
                  5 :foo-entity
                  :uuid-1 {:foo :bar}))
   "Adding an already existing entity is merging the data map, but created lifecycle is not updated and an error is documented.
Note that `created` `bucket` is not modified on purpose as the real creation has happened before."))

(deftest entities-in-error-test
  (let [foo {::sim/entity-id :foo}
        bar {::sim/entity-id :bar}
        state (sut/create {} 1 :product :foo {})]
    (is (nil? (::sim/entities-in-error (sut/dispose (sut/update state foo 2 assoc :a 1) foo 3)))
        "Nothing is listed without error")
    (is (= [:foo :bar]
           (-> state
               (sut/create 2 :product :foo {})
               (sut/dispose bar 3)
               (sut/dispose foo 4)
               (sut/dispose foo 5)
               ::sim/entities-in-error))
        "Each faulty entity is listed once, in the order of their first error")))

(deftest create-entities-evt-test
  (is (some? (sut/create-entities-evt 0 3 0 :a)))
  (is (nil? (sut/create-entities-evt 0 -1 0 :a)) "A wrong configuration builds nothing (#61)")
  (is (nil? (sut/create-entities-evt nil 1 0 :a)))
  (is (nil? (sut/create-entities-evt 0 1 1.5 :a))))

(deftest errors-test
  (is (= {} (sut/errors {})) "No errors returns an empty map.")
  (is (= {:entity-with-error [:list-of-errors]}
         (-> #::sim{:entity {:entity-with-error #::sim{:errors [:list-of-errors]}
                             :entity-without-error {}}}
             sut/errors))
      "Errors of a specific `entity-name` are returned."))

(deftest entity-errors-test
  (is (nil? (sut/entity-errors {} :uuid-1)) "A non existing entity has no error")
  (is (= :list-of-errors
         (-> #::sim{:entity {:entity-with-error #::sim{:errors :list-of-errors}
                             :entity-without-error #::sim{}}}
             (sut/entity-errors {::sim/entity-id :entity-with-error})))
      "Returns the errors of entity `entity-with-error`"))

(deftest update-test
  (is (= #::sim{:entity {:foo-entity #::sim{:created 3
                                            :living 5
                                            :entity-state {:data :of
                                                           :and :another-data
                                                           :an :entity}}}}
         (-> #::sim{:entity {:foo-entity #::sim{:created 3
                                                :living 4
                                                :entity-state {:data :of
                                                               :an :entity}}}}
             (sut/update {::sim/entity-id :foo-entity} 5 assoc :and :another-data)))
      "When an existing and living entity is updated: `created` is non modified but `living` is.")
  (is
   (=
    #::sim{:entity {:foo-entity #::sim{:created 3
                                       :living 4
                                       :entity-state {:data :of
                                                      :an :entity}
                                       ::sim/errors [#::sim{:why ::sim/exception-during-update
                                                            :entity-id :foo-entity
                                                            :old-entity #::sim{:created 3
                                                                               :living 4
                                                                               :entity-state
                                                                               {:data :of
                                                                                :an :entity}}
                                                            :bucket 5
                                                            :args nil}]}}
           :entities-in-error [:foo-entity]}
    (->
      #::sim{:entity {:foo-entity #::sim{:created 3
                                         :living 4
                                         :entity-state {:data :of
                                                        :an :entity}}}}
      (sut/update {::sim/entity-id :foo-entity} 5 #(throw (ex-info "Hey no!" {:a %})))
      (update-in [::sim/entity :foo-entity ::sim/errors 0] dissoc ::sim/exception ::sim/function)))
   "If updating is raising an exception, the error is documented, the living date is not, as we consider the update skipped.")
  (is
   (= #::sim{:entity {:foo-entity #::sim{:created 3
                                         :living 12
                                         :entity-state {:data :of
                                                        :an :entity
                                                        :bar :foo}
                                         :disposed 5
                                         :errors [#::sim{:why ::sim/updating-a-disposed-entity
                                                         :bucket 12
                                                         :entity-id :foo-entity
                                                         :old-entity #::sim{:created 3
                                                                            :living 4
                                                                            :entity-state {:data :of
                                                                                           :an
                                                                                           :entity}
                                                                            :disposed 5}
                                                         :function assoc
                                                         :args [:bar :foo]}]}}
             :entities-in-error [:foo-entity]}
      (-> #::sim{:entity {:foo-entity #::sim{:created 3
                                             :living 4
                                             :entity-state {:data :of
                                                            :an :entity}
                                             :disposed 5}}}
          (sut/update {::sim/entity-id :foo-entity} 12 assoc :bar :foo)))
   "The update function documents an error if the entity is already disposed, the creation is marked in the lifecycle status.")
  (is (= [#::sim{:why ::sim/updating-a-not-created-entity
                 :entity-id :foo-entity
                 :old-entity nil
                 :bucket 12
                 :function assoc
                 :args [:bar :foo]}]
         (-> {}
             (sut/update {::sim/entity-id :foo-entity} 12 assoc :bar :foo)
             (sut/entity-errors {::sim/entity-id :foo-entity})))
      "Update can update a non existing entity, the creation is marked in the lifecycle status."))

(deftest state-test
  (is (= {:foo :bar}
         (-> #::sim{:entity {:foo-entity #::sim{:created 3
                                                :living 3
                                                :entity-state {:foo :bar}}}}
             (sut/state {::sim/entity-id :foo-entity})))
      "The state is returned.")
  (is (nil? (sut/state {} :non-existing-entity)) "No state returned for non existing."))

(deftest dispose-test
  (is (= #::sim{:entity {:foo-entity #::sim{:created 3
                                            :living 5
                                            :disposed 10}}}
         (-> #::sim{:entity {:foo-entity #::sim{:entity-state {:data :of
                                                               :an :entity}
                                                :created 3
                                                :living 5}}}
             (sut/dispose {::sim/entity-id :foo-entity} 10)))
      "Disposing an existing entity is updatng the lifecycle and remove its entity-state")
  (is (= {::sim/entity {:foo-entity #::sim{:created 10
                                           :disposed 10
                                           :errors [#::sim{:bucket 10
                                                           :entity-id :foo-entity
                                                           :old-entity nil
                                                           :why
                                                           ::sim/disposing-a-not-created-entity}]
                                           :living 10}}
          ::sim/entities-in-error [:foo-entity]}
         (-> #::sim{}
             (sut/dispose {::sim/entity-id :foo-entity} 10)))
      "Disposing a non existing entity creates it and its lifecycle data, and reports an error.")
  (is (= #::sim{:entity {:foo-entity #::sim{:disposed 10
                                            :created 3
                                            :errors [#::sim{:bucket 10
                                                            :entity-id :foo-entity
                                                            :old-entity #::sim{:disposed 7
                                                                               :created 3
                                                                               :living 5}
                                                            :why ::sim/already-disposed}]
                                            :living 5}}
                :entities-in-error [:foo-entity]}
         (-> #::sim{:entity {:foo-entity #::sim{:disposed 7
                                                :created 3
                                                :living 5}}}
             (sut/dispose {::sim/entity-id :foo-entity} 10)))
      "Disposing an already disposed entity reports an error."))

(deftest dispose-with-history-test
  (is (= #::sim{:entity {:foo-entity #::sim{:entity-state {:data :of
                                                           :an :entity}
                                            :created 3
                                            :living 5
                                            :disposed 10}}}
         (-> #::sim{:entity {:foo-entity #::sim{:entity-state {:data :of
                                                               :an :entity}
                                                :created 3
                                                :living 5}}}
             (sut/dispose-with-history {::sim/entity-id :foo-entity} 10)))
      "Disposing with history marks the entity disposed at the current bucket and keeps its data"))

(deftest lifecycle-status-test
  (is (-> {}
          (sut/lifecycle-status :an-non-created-entity)
          empty?)
      "Non existing entity has no lifecycle status.")
  (is
   (= #::sim{:created #::sim{:bucket 3}
             :living #::sim{:bucket 11}}
      (-> {::sim/entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                            :living #::sim{:bucket 11}
                                            :entity-state {:foo :bar}}}}
          (sut/lifecycle-status {::sim/entity-id :foo-entity})))
   "When the entity is created, its lifecycle-status has its created and living fields at the same date.")
  (is (= #::sim{:created #::sim{:bucket 3}
                :living #::sim{:bucket 11}}
         (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                :living #::sim{:bucket 11}
                                                :entity-state {:foo :bar}}}}
             (sut/lifecycle-status {::sim/entity-id :foo-entity})))
      "After update, the lifecycle has a new living date.")
  (is (= #::sim{:created #::sim{:bucket 3}
                :living #::sim{:bucket 11}
                :disposed #::sim{:bucket 15}}
         (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                :living #::sim{:bucket 11}
                                                :disposed #::sim{:bucket 15}
                                                :entity-state {:foo :bar}}}}
             (sut/lifecycle-status {::sim/entity-id :foo-entity})))
      "After disposed, the lifecycle has a disposed data."))

(deftest is-created?-test
  (is (not (some? (-> {}
                      (sut/is-created? :foo-entity))))
      "A non existing entity is not created.")
  (is (some? (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                    :living #::sim{:bucket 11}}}}
                 (sut/is-created? {::sim/entity-id :foo-entity})))
      "A living entity is created.")
  (is (some? (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                    :living #::sim{:bucket 11}
                                                    :disposed #::sim{:bucket 15}}}}
                 (sut/is-created? {::sim/entity-id :foo-entity})))
      "A disposed entity is created."))

(deftest is-living?-test
  (is (nil? (-> {}
                (sut/is-living? :foo-entity)))
      "A non existing entity is not living")
  (is (= #::sim{:bucket 11}
         (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                :living #::sim{:bucket 11}}}}
             (sut/is-living? {::sim/entity-id :foo-entity})))
      "A living entity is living")
  (is (nil? (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                   :living #::sim{:bucket 11}
                                                   :disposed #::sim{:bucket 15}}}}
                (sut/is-living? {::sim/entity-id :foo-entity})))
      "A disposed entity is not living."))

(deftest is-disposed?-test
  (is (nil? (-> {}
                (sut/is-disposed? {::sim/entity-id :foo-entity})))
      "A non existing entity is not disposed.")
  (is (nil? (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                   :living #::sim{:bucket 11}}}}
                (sut/is-disposed? {::sim/entity-id :foo-entity})))
      "A living entity is not disposed.")
  (is (= #::sim{:bucket 15}
         (-> #::sim{:entity {:foo-entity #::sim{:created #::sim{:bucket 3}
                                                :living #::sim{:bucket 11}
                                                :disposed #::sim{:bucket 15}}}}
             (sut/is-disposed? {::sim/entity-id :foo-entity})))
      "A disposed entity is disposed."))

;; ********************************************************************************
;;; Assembly tests
;; ********************************************************************************

(def empty-state {})

(def first-entity-created-state
  (-> empty-state
      (sut/create 3 :my-first-entity
                  :uuid-1 {:data :of
                           :an :entity})))

(def first-entity-updated-state
  (-> first-entity-created-state
      (sut/update {::sim/entity-id :uuid-1} 5 assoc :and :another-data)))

(def first-entity-disposed-state
  (-> first-entity-updated-state
      (sut/dispose {::sim/entity-id :uuid-1} 12)))

(deftest assembly-tests
  (testing "Non existing entity returns `nil` in any case"
    (is (nil? (sut/is-created? first-entity-created-state {::sim/entity-id :non-existing-uuid})))
    (is (nil? (sut/is-living? first-entity-created-state {::sim/entity-id :non-existing-uuid})))
    (is (nil? (sut/is-disposed? first-entity-created-state {::sim/entity-id :non-existing-uuid}))))
  (testing "An existing entity created"
    (is (= 3 (sut/is-created? first-entity-created-state {::sim/entity-id :uuid-1})))
    (is (= 3 (sut/is-living? first-entity-created-state {::sim/entity-id :uuid-1})))
    (is (nil? (sut/is-disposed? first-entity-created-state {::sim/entity-id :uuid-1}))))
  (is (= {:data :of
          :an :entity
          :and :another-data}
         (sut/state first-entity-updated-state {::sim/entity-id :uuid-1})))
  (is (= 5 (sut/is-living? first-entity-updated-state {::sim/entity-id :uuid-1}))
      "Update has changed the living attribute in entity's state.")
  (is (= {:data :of
          :an :entity
          :and :another-data}
         (-> first-entity-updated-state
             (sut/state {::sim/entity-id :uuid-1}))))
  (testing "Tests for a disposed entity"
    (is (= nil
           (-> first-entity-disposed-state
               (sut/state {::sim/entity-id :uuid-1}))))
    (is (= nil
           (-> first-entity-disposed-state
               (sut/is-living? {::sim/entity-id :uuid-1}))))
    (is (= 12
           (-> first-entity-disposed-state
               (sut/is-disposed? {::sim/entity-id :uuid-1}))))))

;; ********************************************************************************
;; Event API
;; ********************************************************************************

(deftest schedule-entity-every-test
  (is (= [{::sim/max-nb-entity 3
           ::sim/waiting-time 7
           ::sim/bucket 7
           ::sim/nb-entity 1}]
         (-> {}
             (sut/schedule-entity-every #::sim{:max-nb-entity 3
                                               :waiting-time 7}
                                        0
                                        :foo
                                        {})
             ::sim/future-events))
      "Future events contains the second entity creation.")
  (is (nil? (-> {}
                (sut/schedule-entity-every #::sim{:max-nb-entity 3
                                                  :nb-entity 4
                                                  :waiting-time 7}
                                           0
                                           :foo
                                           {})
                ::sim/future-events))
      "The number of entities has reached the maximum already.")
  (is
   (= [1 2 2]
      (let [er1 (sut/schedule-entity-every {}
                                           #::sim{:max-nb-entity 3
                                                  :waiting-time 7}
                                           0
                                           :foo
                                           {})
            er2 (sut/schedule-entity-every er1
                                           #::sim{:max-nb-entity 3
                                                  :waiting-time 7}
                                           7
                                           :foo
                                           {})]
        [(::sim/entity-id er1)
         (::sim/entity-id er2)
         (get-in er2 [::sim/state ::sim/last-entity-id])]))
   "Entity ids come from a counter kept in the state, the same on every execution and platform (#63)"))

(deftest schedule-new-entity-test
  (is (= [#::sim{:event :data
                 :entity-id :entity-uuid-1
                 :bucket 4}]
         (let [event-return {::sim/entity-id :entity-uuid-1}]
           (-> event-return
               (sut/schedule-new-entity nil 3 #::sim{:event :data} 4)
               ::sim/future-events)))
      "Use event-id from event-return")
  (is (= [#::sim{:why :no-entity-id-to-pick
                 :entity-id nil
                 :event-return {}}]
         (let [event-return {}]
           (-> event-return
               (sut/schedule-new-entity nil 3 #::sim{:event :data} 4)
               ::sim/errors)))
      "Raise an error when no event-id is found in event-return")
  (is (= [#::sim{:why :new-bucket-missing
                 :entity-id :uuid-1
                 :event-return {::sim/entity-id :uuid-1}}]
         (let [event-return {::sim/entity-id :uuid-1}]
           (-> event-return
               (sut/schedule-new-entity nil 3 #::sim{:event :data} nil)
               ::sim/errors)))
      "Raise an error when no event-id is found in event-return"))


(deftest schedule-test
  (is (= #::sim{:errors [#::sim{:why :no-entity-id-to-pick
                                :entity-id nil
                                :event-return {}}]}
         (-> {}
             (sut/schedule {} 1 {} 2)))
      "Raise an error when `entity-id` is found")
  (is (= #::sim{:entity-id :uuid-1
                :errors [#::sim{:why :new-bucket-missing
                                :entity-id nil
                                :event-return #::sim{:entity-id :uuid-1}}]}
         (-> {::sim/entity-id :uuid-1}
             (sut/schedule {} 1 {} nil)))
      "Raise an error when `entity-id` is found")
  (is (= #::sim{:future-events [{::sim/entity-id :uuid-1
                                 :some :data
                                 ::sim/bucket 3}]}
         (-> {}
             (sut/schedule {::sim/entity-id :uuid-1} 1 {:some :data} 3)))
      "Schedule new-event with same entity-id and at bucket 3"))

(deftest schedule-events-test
  (is (= #::sim{:entity-id :uuid-1
                :future-events [{:some :data-1
                                 ::sim/entity-id :uuid-1
                                 ::sim/bucket 2}
                                {:some :data-2
                                 ::sim/entity-id :uuid-1
                                 ::sim/bucket 2}]}
         (-> {::sim/entity-id :uuid-1}
             (sut/schedule-events {::sim/entity-id :uuid-1} 1 [{:some :data-1} {:some :data-2}] 2)))
      "Events are scheduled in the future-events list, with entity-id of event and bucket 2"))


;; Events
;; ********************************************************************************
(deftest evt-sink-test
  (is (= #::sim{:state #::sim{:entity {:uuid-1
                                       #::sim{:disposed 2
                                              :created 2
                                              :living 2
                                              :errors
                                              [#::sim{:bucket 2
                                                      :entity-id :uuid-1
                                                      :old-entity nil
                                                      :why ::sim/disposing-a-not-created-entity}]}}
                              :entities-in-error [:uuid-1]}}
         (sut/evt-sink {} {::sim/entity-id :uuid-1} 2)))
  (let [event {::sim/entity-id :uuid-1}
        event-return {::sim/state (sut/create {} 1 :product :uuid-1 {:a :b})}]
    (is (= #::sim{:created 1
                  :living 1
                  :disposed 2}
           (get-in (sut/evt-sink event-return event 2) [::sim/state ::sim/entity :uuid-1]))
        "The data of the entity are removed")
    (is (= #::sim{:created 1
                  :living 1
                  :disposed 2
                  :entity-state {:a :b}}
           (get-in (sut/evt-sink-with-history event-return event 2)
                   [::sim/state ::sim/entity :uuid-1]))
        "The data of the entity are kept with the history")))

(deftest create-after-a-failed-update-test
  (is (= [::sim/exception-during-update]
         (let [event {::sim/entity-id :uuid-1}]
           (-> {}
               (sut/update event 1 (fn [_] (throw (ex-info "Failing update" {}))))
               (sut/create 2 :product :uuid-1 {:a :b})
               (sut/entity-errors event)
               (->> (mapv ::sim/why)))))
      "The errors documented before the creation are kept"))

# Audit spec ↔ code d'auto-sim — 2026-12-15 (audit complet et approfondi)

Audit du code (`src/cljc/auto_sim/**`, `src/cljc/auto_opti/routings.cljc`, `test/cljc/**`,
`deps.edn`, `bb.edn`) contre la version **finale** du spécif, mergée sur `main` (PRD, .domain,
.sysreq, .arch). Remplace l'audit du 2026-12-14, fait sur la première version du spécif.

Méthode : lecture des `ns`, des registres par défaut, des interfaces publiques et des dépendances.
La conformité fine (exécution des tests) n'a pas pu être rejouée ici (auto-opti / auto-core non
résolus hors classpath complet — voir E-01) ; les points qui l'exigent sont en « À vérifier ».

## Conforme (structure et comportement alignés sur le spécif final)

- **Moteur de simulation (SIM).** `simulation_engine/**` présent et structuré comme le spécif :
  `impl/model.cljc` (build-model), `impl/scheduler.cljc`, `event.cljc`, `snapshot.cljc`,
  `ordering.cljc`/`orderings.cljc`, `impl/middleware/**`, `impl/built_in_sd/**`.
- **Sorties d'un événement (REQ-SIM-004).** `simulation_engine/event_return.cljc` modélise un
  « event-return » = `::state` + `::future-events`, appliqué au snapshot par `update-snapshot`
  (`snapshot/update`). Le contrat « l'exécution rend ses effets, l'ordonnanceur les applique » est
  donc réel (voir E-11 pour la portée exacte : report/annulation).
- **Cas limites documentés (REQ-SIM-006).** `impl/built_in_sd/{causality_broken, execution_not_found,
  failed_event_execution, no_future_events}.cljc` présents et enregistrés.
- **Middlewares (REQ-SIM-008).** `impl/middleware/{request_validation, response_validation,
  state_rendering, tapping}.cljc` présents, enregistrés par `impl/middleware/registry.cljc`.
- **Déblocage FIFO/LIFO (REQ-RC-002).** `rc/impl/unblocking_policy/registry.cljc` enregistre
  `:FIFO` et `:LIFO` par défaut.
- **Entités (ENT).** `entity.cljc` expose `create`, `update`, `state`, `dispose`,
  `lifecycle-status`, `is-living?`, `is-disposed?`, `lifecycle-corrupted`, la `stopping-definition`
  d'arrêt sur corruption, et `wrap-model` — toute la surface de FEAT-002 (aux réserves E-06 près).
- **Ressources (RC).** `rc.cljc` + `rc/impl/**` : `seize`, `dispose`, mise à jour de capacité
  (`resource-update`), `wrap-model`, file d'attente (`queue.cljc`), consommation (`consumption.cljc`).
- **Pilotage (CTL) — conforme intégralement.** `control.cljc` expose `play!`, `pause!`, `move-x!`,
  `fast-forward!`, `rewind!` et **aucun `next!`** : c'est exactement la palette du spécif. (L'ancien
  écart E-03 est donc **résolu**.) `fast-forward?` est un prédicat interne, pas une commande.
- **Computation (CTL).** `control/computation/impl/{direct,chunk}.cljc` + `registry.cljc` : les deux
  implémentations attendues.
- **Prédicats = langage de requête (PRE) — conforme.** `predicates.cljc` expose
  `predicate-lang->predicate-fn`, `apply-query`, `is-predicate?`, `predicate-validation` ; registre
  `{:pred-fn (requis), :validation-fn, :doc}` ; mots-clés d'égalité (`is?`, `one-of?`, `contains?`,
  `>`, `<`, …) et de composition (`not`/`and`/`or`, params récursifs) ; rend vrai/faux/nil. (L'ancien
  écart E-05 est **résolu**.)
- **Transformation (RND).** `transformation.cljc` : `keep-state`, `keep-events`,
  `keep-snapshot-state`, `keep-snapshot-past-events`, `keep-snapshot-future-events`,
  `keep-snapshot-events`, `keep-snapshot`, lecture sous chemin (`get-path`). `transformation/delta.cljc`
  calcule le delta avec **editscript** (`diff`/`show-diff`/`patch`) sur des maps d'état complètes.
- **Gammes (GAM).** `auto_opti/routings.cljc` : `machines`, `start`, `pick-route-id`, durées tirées
  via `auto-opti.proba-dist` (`:pt`). Description + tirage pondéré présents.
- **Espaces de noms source renommés.** 70 fichiers `src/cljc/auto_sim/**` déclarent `auto-sim.*`
  (plus `auto-opti.routings`). Le renommage côté source est fait (écart E-02 ramené au périmètre
  ci-dessous).
- **NFR.** Code `.cljc` (portabilité), registres ouverts partout (motif Automaton : events, stopping,
  middleware, ordering, computation, rc policies, predicates). **Aucun `src/cljs`** : le conteneur
  RenduWeb est bien « à construire », conforme au spécif.

## Écarts (le code diverge de ce que le spécif affirme)

- **E-01 — Dépendance auto-opti NON déclarée (aggravé).** `deps.edn` `:deps` ne liste **ni auto-opti
  ni auto-core**. auto-opti est référencé sous **deux noms**, aucun déclaré : les démos
  (`auto_sim/demo/{entity,rc,data}.cljc`) requièrent `automaton-optimization.*` (ancien nom), tandis
  que `auto_opti/routings.cljc` et son test requièrent `auto-opti.*` (nouveau nom). Le port
  (aléa/lois, tb-var, moteur d'exécution) n'est donc câblé par aucune dépendance de projet. → issues
  auto-sim #38 (câbler le port), #39 (exécution), #40 (graines). Sans auto-opti au classpath, démos et
  routings ne se résolvent pas.
- **E-02 — Renommage des namespaces PARTIEL.** (a) Les `require` du code pointent encore
  `automaton-core.*` (18 occurrences) ; (b) les démos pointent `automaton-optimization.*` ; (c) les
  **tests** sont renommés en `auto-sim.*` mais vivent toujours sous `test/cljc/automaton_simulation_de/`
  → **mismatch chemin↔ns** (ex. `automaton_simulation_de/entity_test.cljc` déclare
  `auto-sim.entity-test`). → issue #41, à compléter côté requires, démos et arbo de tests.
- **E-06 — Entités : 3 champs dans le code, 2 états au spécif (écart ASSUMÉ).** `entity.cljc`
  distingue `::created`, `::living`, `::disposed` (`create` pose `::created`, la 1ʳᵉ mise à jour passe
  à `::living`, `is-created?` existe). Le spécif retient **deux états** (vivant/détruit) : décidé le
  2026-12-15, pas de changement de code demandé.
- **E-07 — `preemptive-repeat` spécifiée mais absente.** `rc/impl/preemption_policy/registry.cljc`
  n'enregistre que `::no-preemption`. La politique `preemptive-repeat` (AC-007-02/03) reste à
  construire.
- **E-08 — `state-contains` hors de l'annuaire d'arrêt par défaut.** Le fichier
  `impl/stopping_definition/state_contains.cljc` existe, mais `registry.cljc` n'enregistre par défaut
  que `iteration-nth`, `bucket` et `now`. Le spécif (REQ-SIM-007) le cite parmi les critères livrés :
  soit l'enregistrer, soit le retirer du spécif. (Confirme l'ancien doute V-01.)
- **E-09 — `renewable?` stocké mais jamais appliqué ; docstring inversée.** `rc/impl/resource.cljc`
  construit une ressource avec `renewable?` (défaut `true`) mais **aucun code ne traite renouvelable
  vs non renouvelable** à la libération (hors construction, `renewable?` n'est utilisé nulle part). De
  plus la docstring l.10 dit « `renewable?` (default true) when true, the disposing is **not** giving
  back the values » — l'inverse de la sémantique du spécif (RC-004/AC-023-01 : renouvelable = rend ses
  items). Distinction spécifiée, **non implémentée**, et sens à corriger. (Confirme AC-023-02.)
- ~~**E-10 — « Snapshots distincts » absent.**~~ **FAUX — corrigé le 2026-12-15.** `transformation.cljc:100`
  définit bien `keep-snapshots-state` : sur une collection triée de snapshots, il ne garde que ceux dont
  l'état filtré par `pred-fn` diffère du précédent — exactement RND-003. L'audit initial avait manqué cette
  fonction. Le module de transformation est en réalité plus riche qu'annoncé (voir note ci-dessous).
- ~~**E-11 — `EffetsDEvenement` : report/annulation non first-class.**~~ **RÉSOLU le 2026-12-15 par
  resserrement du spécif.** `event_return.cljc` porte `::state` + `::future-events` : c'est le vrai
  contrat. Le spécif est aligné dessus — `EffetsDEvenement` = maj d'état + **liste des événements
  futurs** ; report = réinsertion à une autre date, annulation = retrait de la liste (pas des effets
  séparés). Édité dans `.domain`, `.arch` et `.sysreq` (REQ-SIM-004). Plus d'écart.

## À construire (spécifié « à construire », pas un écart — suivi ailleurs)

- Réplications : entrée = séquence paresseuse de graines, **arrêt libre**, exécution déléguée à
  auto-opti (REQ-CTL-004 ; issues #38/#39/#40). `control.cljc` pilote, mais le mécanisme de
  réplications lui-même reste à poser.
- Volet exécution des gammes `dureeDe` / `estDerniereOperation?` au-delà de `pick-route-id`
  (REQ-GAM-002).
- Statistiques en ligne sur tb-var d'auto-opti (REQ-STAT-001, bloc STAT) — rien dans le code.
- Couche `ValeurAleatoire` (constante ou loi) côté auto-opti — issue auto-opti #91.

## À vérifier (doute, à trancher au prochain passage)

- **V-A — Exécution réelle des tests.** Le mismatch chemin↔ns des tests (E-02c) et l'absence
  d'auto-opti/auto-core dans `:deps` (E-01) rendent incertaine la bonne exécution de `bb clj-test` /
  `bb cljs-node-test` sans l'environnement complet (auto-build apporte auto-core en dev, mais pas
  auto-opti). À rejouer dans l'environnement réel.
- **V-B — auto-core pour l'uberjar.** `automaton-core.*` (18 requires) n'est pas en `:deps` direct ;
  il n'arrive qu'en transitif d'auto-build (`:repl`, `bb.edn`). À confirmer que la construction de
  production le résout bien (sinon le pin manque).
- **V-C — Middlewares réels.** Outre les quatre du spécif, vérifier qu'aucun middleware par défaut
  supplémentaire n'est enregistré (`impl/middleware/registry.cljc`).
- ~~**V-D — Cibles filtrables RND-001.**~~ **RÉSOLU le 2026-12-15 : conforme.** `transformation.cljc`
  expose `keep-stopping-causes` (+ `-by-model-end`, `-by-stopping-definition`), `keep-state-resource`
  (+ variantes snapshot) et `keep-state-entity` (+ variantes). Le filtrage de l'état, des événements,
  des ressources, des entités ET des causes d'arrêt est donc bien présent (RND-001 couvert).

## Observation de conception — filtres de trace hors motif registre

Les filtres de `transformation.cljc` (`keep-*`) sont de **simples fonctions publiques**, PAS un annuaire
+ fabrique. C'est le seul domaine à ne pas suivre le motif registre d'Automaton (NFR-002), que suivent
les critères d'arrêt, middlewares, orderings, prédicats et politiques RC. **Tranché le 2026-12-15 :**
on les **exposera via un annuaire + fabrique** (motif registre, NFR-002), les fonctions actuelles
devenant les entrées par défaut. → issue #48 (réalisation + répercussion au spécif : module
`RepresentationEtTrace` et bloc RND). Non bloquant pour la démo.

## Lecture d'ensemble

La structure du code colle bien au spécif final, et deux anciens écarts (verbes de pilotage E-03,
prédicats E-05) sont désormais **résolus** par le code lui-même. Les écarts restants se concentrent sur
(1) la **dépendance auto-opti**, non déclarée et nommée de deux façons (E-01/E-02), (2) des
comportements **spécifiés mais non implémentés** (preemptive-repeat E-07, renewable? E-09), et (3) le
**nettoyage des namespaces** côté requires, démos et arborescence de tests (E-02). E-08 est tranché
(ajout à l'annuaire), E-11 est résolu par resserrement du spécif, et E-10 + V-D se sont révélés **déjà
conformes** à la relecture du 2026-12-15. Le reste est du « à construire » déjà tracé.

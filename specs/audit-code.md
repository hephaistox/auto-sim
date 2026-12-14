# Audit spec ↔ code d'auto-sim — 2026-12-14

Confrontation du spécif (PRD, .domain, .sysreq, .arch, première version) au code réel
(`src/cljc/auto_sim/**`, `test/**`, `deps.edn`). But : dire ce qui est **conforme**, ce qui **diverge**,
ce qui **manque ou est idéalisé**. Rien n'est corrigé ici ; les corrections viendront après relecture.

## Conforme (la structure spécifiée existe)

- **Moteur DES** : `build-model` + validation, ordonnanceur/snapshots, event/event-execution/event-return,
  orderings, middlewares, critères et définitions d'arrêt, built-in standard documents — tout est présent
  (`simulation_engine/**`). ✔
- **Entités à cycle de vie** : `entity/create`, erreurs par entité. ✔
- **Ressources** : `rc/seize`, file d'attente, `unblocking-policy-registry`, `preemption-policy-registry`
  (la préemption **existe**). ✔
- **Pilotage + computation** : `control`, protocole `Computation` (`scheduler-response`, `stopping-criterias`),
  deux implémentations `direct` et `chunk`. ✔ — c'est bien le mécanisme des répétitions.
- **Transformation/trace** : filtres d'état, `transformation/delta`, snapshots. ✔
- **Prédicats, bibliothèque d'événements, gammes** : présents. ✔
- **Registres ouverts (motif Automaton)** : events, stopping, middleware, ordering, computation, rc policies. ✔

## Écarts (le code ne dit pas ce que le spécif affirme)

- **E-01 — Dépendance auto-opti : idéalisée.** Le spécif pose une interface `AleaEtLois` / un port vers auto-opti
  (REQ-NFR-001, externalSystem AutoOpti). **`deps.edn` ne déclare pas auto-opti.** Seul le code de `demo/`
  tire l'aléa, via `automaton-optimization.distribution` / `.prng` (ancien nom d'auto-opti), et cette
  dépendance **n'est même pas dans `deps.edn`** (les démos ne compilent sans doute pas en l'état). Il n'y a
  **aucun port** d'abstraction dans le noyau : à reformuler (soit créer le port, soit décrire la réalité).
- **E-02 — Noms d'espaces de noms de l'écosystème.** Le code utilise les **anciens noms longs** :
  `automaton-core.*` (et non `auto-core`), `automaton-optimization.*` (et non `auto-opti`). Le spécif parle
  partout d'« auto-opti » et « auto-core ». À aligner (ou noter la correspondance ancien→nouveau nom).
- **E-03 — Verbes de pilotage.** Le `.arch`/`.domain` annoncent `play! / next! / move-x`. Le code expose en
  réalité `play!`, `pause!`, `move-x!` (avec `!`), `fast-forward!`, `rewind!` — **pas de `next!`**, et
  `move-x!` et non `move-x` (`control.cljc`). À corriger dans l'interface PiloterLaSimulation.
- **E-04 — Ressources : `dispose`, pas « libérer ».** Le code expose `seize` et **`dispose`** (plus
  `resource-update`, `wrap-model`). Mon interface disait saisir/libérer : garder les termes métier mais citer
  `seize`/`dispose`.
- **E-05 — Prédicats : c'est un langage de prédicats, pas égalité/composition.** Le code expose
  `predicate-lang->predicate-fn`, `apply-query`, `is-predicate?`, `predicate-validation` — un **langage de
  requête** interprété, pas les opérations `egalite`/`composer` que j'ai écrites. Interface Predicats à refaire.
  *(Résolu côté spécif le 2026-12-15 : module `Predicats` refondu en langage de requête, conforme au code.)*

- **E-06 — Entités : cycle de vie à 3 champs dans le code, 2 états dans le spécif (écart ASSUMÉ).** Le code
  (`entity.cljc`) distingue `::created`, `::living` et `::disposed` : `create` pose `::created`, la première
  mise à jour passe à `::living`, et `is-created?` / `is-living?` sont deux prédicats distincts. Le spécif
  retient volontairement **deux états** (vivant / détruit) : la distinction créé/vivant est sans valeur métier
  (« enregistré mais pas encore mis à jour » se modélise dans les données). Écart conservé tel quel, décidé le
  2026-12-15 — pas de changement de code demandé.

## À vérifier (doute, à trancher au prochain passage)

- **V-01 — `state-contains` dans l'annuaire d'arrêt.** Le fichier `stopping_definition/state_contains.cljc`
  existe, mais `stopping_definition/registry.cljc` ne semble requérir que `bucket`, `iteration-nth`, `now`
  (plus des validations de requête/réponse). À confirmer si `state-contains` est bien dans l'annuaire par
  défaut ; sinon retirer `stateContains` de l'enum DefinitionDArret.
- **V-02 — Chemins de test vs namespaces.** Les tests portent des ns `auto-sim.*` mais vivent sous
  `test/cljc/automaton_simulation_de/**` : incohérence chemin/namespace à confirmer (et un
  `auto-opti.routings-test` pour les gammes).
- **V-03 — Middlewares.** Outre validation requête/réponse, rendu d'état et tapping, il existe aussi
  `:state-printing` (non listé). À compléter.
- **V-04 — auto-core en dépendance.** `automaton-core.*` est utilisé mais n'apparaît pas en `:deps` direct :
  vient probablement de `auto-build` en transitif. À confirmer (et le `.arch` cite auto-core comme externe).

## Lecture d'ensemble

Le spécif est **juste sur l'ossature** (les modules, leurs responsabilités, les registres, la computation
chunk/direct, la préemption). Il est **idéalisé sur les bords** : la dépendance auto-opti (port inexistant,
démos non branchées), les noms d'écosystème (anciens noms longs dans le code), et quelques API nommées à la
louche (pilotage, prédicats). Ce sont précisément les points à reprendre — soit en corrigeant le spécif pour
coller au code, soit en décidant de faire évoluer le code (port auto-opti, renommage des namespaces) dans le
cadre de la soclisation.

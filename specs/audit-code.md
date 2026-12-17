# Écarts et questions — auto-sim, nouveau moteur — 2026-12-16

Liste des écarts entre le code du **nouveau moteur** (branche `nouveau-moteur`, PR #52, `6e4e6d9`) et
l'intention (PRD, décisions de `decisions.md`, issues), préparée pour la relecture (#27). Remplace l'audit du
2026-12-15, qui portait sur l'ancien moteur (`simulation_engine/**`) : ses écarts E-01 à E-11 sont soit résolus
par #52, soit caducs (mécanisme disparu), soit repris ci-dessous sous un nouveau numéro.

Sources croisées : `auto_sim.sysreq` (commentaires `// ÉCART`), `auto_sim.sysreq-gaps.report`,
`auto_sim.domain.refactoring.report`. Les écarts de gravité haute ont été relus dans le code pour ce document.
Chemins relatifs à `src/cljc/auto_sim/` sauf mention contraire. On décrit, on ne corrige pas.

Gravité : **haute** (résultat de simulation faux ou perdu), **moyenne** (contrat ou décision non tenus),
**basse** (documentation, cohérence).

## Ressources

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-01 | Une **baisse de capacité est perdue** : `rc/resource.cljc:update-capacity` rend seulement `{:preempts (politique resource)}`, sans `:resource` ; `rc.cljc:update-capacity` ne réécrit donc pas la ressource. De plus `:preempts` reçoit la map entière rendue par la politique (`{:preempts [] :resource r}`), et `rc.cljc` lit `_preempt` : les préemptions sont ignorées. | haute | `engine/rc/resource.cljc:update-capacity`, `engine/rc.cljc:update-capacity` | #13, #22 |
| N-02 | À la **hausse de capacité**, l'entité qui attendait dans la file reste bloquée. La file range des fiches `{::event ::priority ::consumption-quantity}` qui emballent l'événement en attente. `update-capacity` planifie la **fiche** au lieu de l'`::event` qu'elle contient, et lui donne l'entité de l'événement déclencheur (via `sim-entity/schedule-events`). La fiche n'a pas de `::type`, donc le moteur rend une erreur « type inconnu » ; or la consommation a déjà démarré à la sortie de file (DD-16) : la ressource reste prise. `dispose` fait bien la chose via `schedule-now`, qui ouvre la fiche. Déduit de la lecture, non couvert par un test. | haute | `engine/rc.cljc:update-capacity` (`sim-entity/schedule-events`) ; à comparer à `rc.cljc:dispose` (`schedule-now`) | #13, #22 |
| N-03 | `renewable?` est stocké (défaut `true`) mais jamais lu ; la docstring dit l'inverse du spécif. | moyenne | `engine/rc.cljc` (docstring), `engine/rc/resource.cljc:defaulting-values` | #43 |
| N-04 | `dispose` libère les consommations **par ordre de priorité**, pas celles de l'entité qui libère ; `dispose-consumption-uuid` (libération ciblée) n'est appelée que par son test. Choix voulu ou écart ? | moyenne | `engine/rc/resource.cljc:dispose`, `dispose-consumption-uuid` | #22 (D-47 : libération ciblée) |
| N-05 | La docstring de `queue/unqueue-event` décrit l'ancien fonctionnement (« la disponibilité peut changer avant l'exécution ») alors que la consommation démarre à la sortie de file (DD-16) ; celle de `queue-event` cite la clé `:auto-sim.engine.discrete-event/queue` alors que le code utilise `:auto-sim/queue`. | basse | `engine/rc/resource/queue.cljc` | corrigé (#28, 2026-12-16) ; #22 |

## Moteur et arrêt

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-06 | **Arrêt par date après dépassement** : `run-to b` exécute le premier événement de date ≥ b puis s'arrête, contre D-13 (s'arrêter avant). Le test `run-to-test` fige ce comportement (`run-to 5` exécute l'événement de date 20). | moyenne | `engine/stopping_criteria.cljc:stop-bucket-sd` ; `test/unit/…/discrete_event_test.cljc:run-to-test` | corrigé (#63, 2026-12-16) ; #24 |
| N-07 | Les **erreurs d'un événement sont perdues** quand il rend aussi une cause d'arrêt : la branche `new-stopping-criteria` appelle `(new-model-fn nil)` sans les erreurs. | moyenne | `engine/discrete_event.cljc:run-snapshot` | corrigé (#63, 2026-12-16) ; #20 |
| N-08 | La `stopping-definition` et les causes d'arrêt **persistent d'un `continue` à l'autre** : `run-to`/`run-iteration` ajoutent un critère qui n'est jamais retiré ; il faut appeler `clear-stopping-definition` / `clear-stopping-criteria`. Contrat à documenter ou à changer. | moyenne | `engine/discrete_event.cljc:run-to`, `run-iteration` | corrigé (#63, 2026-12-16) ; #24 |
| N-09 | La file est **retriée en entier** à chaque événement. | moyenne | `engine/discrete_event.cljc:run-snapshot` | #8 |
| N-10 | La docstring de `continue` décrit l'ancienne signature des événements `(f current-event state future-events)` ; le moteur appelle `(f event-return event bucket)`. La docstring de `stopping-criteria/eval` annonce une map `stop?`, la fonction rend un vecteur de causes. | basse | `engine/discrete_event.cljc:continue`, `engine/stopping_criteria.cljc:eval` | corrigé (#28, 2026-12-16) ; #20, #24 |
| N-11 | L'id de `stop-state-contains` est `:auto-sim.engine.stopping-criteria/state-contains`, pas `:auto-sim/…` comme les autres critères. | basse | `engine/stopping_criteria.cljc:stop-state-contains-sd` | #24 |
| N-12 | Les **middlewares** ont l'ancienne signature et lisent `(:state res)` ; ils ne sont branchés nulle part (seul leur test les appelle). | moyenne | `engine/middleware.cljc` | #14 |
| N-13 | **Aucune validation du modèle** : une map mal formée échoue à l'exécution (cause d'arrêt) ou passe silencieusement. | moyenne | `engine/**` | #59 (D-43) |

## Ordre et reproductibilité

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-14 | `fields` et `types` ne sont pas antisymétriques quand les deux valeurs sont `nil` (666 dans les deux sens). | moyenne | `engine/event_ordering.cljc` | #21 |
| N-15 | Un type absent de la liste de priorités passe **avant** les types connus (`.indexOf` → -1), contre D-15. | moyenne | `engine/event_ordering.cljc:types` | #21 |
| N-16 | Le départage par **hash** diffère entre clj et cljs, et les **uuid temporels** des entités et des consommations changent d'une exécution à l'autre : deux exécutions à graine égale peuvent diverger, contre D-07. | haute pour la reproductibilité | `engine/event_ordering.cljc:hashes`, `engine/entity.cljc:create-id`, `engine/rc/resource/consumption.cljc` | corrigé (#63, 2026-12-16) ; #21 (D-40) |
| N-17 | `auto-opti.routings/start` construit les lois des durées (`:pt`) **sans** le générateur passé en paramètre, alors que sa docstring dit le contraire : ces tirages échappent à la graine. | moyenne | `auto_opti/routings.cljc:start` | corrigé (#37, 2026-12-16) ; #37, #40 |
| N-18 | La démo `three_machines_infinite_stock` tire sa gamme par `rand-nth`, hors graine. | basse | `test/demo/cljc/auto_sim/three_machines_infinite_stock.cljc` | corrigé (#37, 2026-12-16) ; #37 (D-39) |

## Entités

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-19 | L'événement puits `evt-sink` **conserve** par défaut les données de l'entité détruite (`dissoc-state?` à `false`), comme `dispose-with-history`, alors que `dispose` les efface. Les démos l'utilisent avec ce défaut : l'état de toutes les entités sorties reste dans le snapshot. **Tranché le 2026-12-16 : non voulu (D-35)**, `evt-sink` doit effacer les données ; un événement `evt-sink-with-history` les garde. Aucune démo ni l'interface ne lit les données d'une entité sortie. | basse | `engine/entity.cljc:evt-sink` | #23 |

## Gammes et production

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-20 | Deux représentations des gammes, sans passerelle : `production.route` (séquence dans l'entité, `machines` sur ce format) et `auto-opti.routings` (données et lois, autre format de `machines`). Pas de port « opérations possibles ». | moyenne | `production/route.cljc`, `auto_opti/routings.cljc` | corrigé (#37, 2026-12-16) ; #37 (D-39), #16 |
| N-21 | `auto-opti.routings` : espace de noms d'auto-opti publié par auto-sim ; docstring « Jobshop data. ». | basse | `auto_opti/routings.cljc` | corrigé (#37, 2026-12-16) ; #37 |

## Interface et rendu

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-22 | `canvas2/render-elt-trajectory` : ratio inversé et division par zéro quand `t = t-src` ; `animation/trajectory` divise par zéro quand `t-src = t-dst`. `canvas2` n'est requis nulle part. | moyenne | `src/cljs/auto_sim/canvas2.cljs`, `animation.cljs` | #18 (D-44 : `canvas2` supprimé) |
| N-23 | Le build `:devcards` ne compile plus (bibliothèque absente). | basse | `shadow-cljs.edn` | #18 |
| N-24 | `ui/speed.cljc` (sur `:paths`) requiert `auto-web.page.builder`, déclaré seulement dans `:cljs-deps`. | moyenne | `ui/speed.cljc`, `deps.edn` | résolu par 0a31163 (`merge-opts` dans `auto-sim.ui.opts`) |
| N-25 | `time-picker` : `update-time` ne borne pas malgré sa docstring ; `max-not-defined` lit l'argument brut au lieu du recalé ; `change-value-fn` appelé pendant le rendu. | basse | `ui/time_picker.cljc` | #17 |
| N-26 | `animation.cljs:iterate` écrit le temps sous une clé fixe, quel que soit l'identifiant d'animation. Déduit. | basse | `src/cljs/auto_sim/animation.cljs` | #18 |
| N-30 | `canvas2.cljs` requiert `auto-web.local-storage` avec `:as-alias` et `:refer` à la fois : `:as-alias` ne charge pas le namespace, `get-ls` / `set-ls!` risquent de ne pas se résoudre. | basse | `src/cljs/auto_sim/canvas2.cljs` | #18 (D-44 : `canvas2` supprimé) |
| N-27 | Chart.js est utilisé en global (`js/Chart`) sans être déclaré (CDN dans la page des devcards). | basse | `src/cljs/auto_sim/charts.cljs` | #18 |

## Dépendances et métadonnées

| ID | Écart | Gravité | Source | Issue |
|----|-------|---------|--------|-------|
| N-28 | Requires directs de l'aléa d'auto-opti hors de la future façade `auto-sim.alea` (`auto-opti.maths` reste requis directement, D-52). | basse | `auto_opti/routings.cljc`, démos | corrigé (#38, 2026-12-17) ; #38 |
| N-29 | `package.json` déclare MIT ; le README pointe les badges et le wiki d'auto-core ; « Main features » vide. | basse | `package.json`, `README.org` | D-41 |

## Ancien audit (2026-12-15) : devenir

| Ancien | Devenir |
|--------|---------|
| E-01 auto-opti non déclaré, deux noms | résolu par #52 ; façade réalisée par #38 (N-28 corrigé) |
| E-02 renommage `automaton-*` | résolu par #52 (#41) |
| E-07 `preemptive-repeat` | toujours à construire (#13), reporté après la phase 1 |
| E-08 `state-contains` hors annuaire | caduc : plus d'annuaire, critère disponible (#42) |
| E-09 `renewable?` | repris en N-03 (#43) |
| E-10 filtres de snapshots / E-11 report-annulation | caducs : mécanismes absents ; filtres de trace → Q-10 (#48) |
| V-A tests / V-B auto-core | résolus par #52 (#46) |

## Écarts sans issue

Aucun depuis le 2026-12-16 : N-04 est rattaché à #22, N-13 à #59, N-16 à #21 ; N-07 à #20, N-08 à #24, N-02 à #13 et #22, N-17 et N-18 à #37.

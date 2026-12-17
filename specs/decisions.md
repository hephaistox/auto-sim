# Registre des décisions d'auto-sim — 2026-12-16 (nouveau moteur)

_Relu et validé par le mainteneur le 2026-12-16 (hephaistox/auto-sim#27)._

Livrable de l'issue #25 (Spec 1/4), refait sur le **nouveau moteur** (branche `nouveau-moteur`, PR #52), qui est
la cible depuis la décision du 2026-12-16. Il reprend le registre de la PR #50 (ancien moteur) : chaque décision
y est revue contre le nouveau code, gardée, mise à jour ou déclarée caduque, et les décisions implicites du
nouveau code sont ajoutées.

Statuts :

- **actée** : décision écrite et sourcée (issue, commit, décision du mainteneur) ;
- **actée, non réalisée** : décision prise, que le code ne suit pas encore (l'écart est suivi par une issue) ;
- **déduite** : lue dans le code, jamais écrite comme décision ; toutes confirmées le 2026-12-16 (#27) ;
- **caduque** : portait sur un mécanisme de l'ancien moteur absent du nouveau ; abandon confirmé le 2026-12-16 ;
- **ouverte** : question à trancher ; toutes tranchées le 2026-12-16.

Les chemins sont relatifs à `src/cljc/auto_sim/` sauf mention contraire. Les numéros d'issue sans préfixe
renvoient à `hephaistox/auto-sim`.

## Périmètre et dépendances

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-01 | auto-sim ne fait pas d'optimisation : critères, comparateurs, optimiseurs relèvent d'auto-opti ; auto-sim est consommé par une évaluation. | actée | PRD non-goals |
| D-02 | L'aléa et les lois viennent d'auto-opti par un port ; auto-sim ne recode pas l'aléa. Forme retenue : une façade de fonctions `auto-sim.alea`, seul point de `require` de l'aléa d'auto-opti (`prng`, `proba-dist`) ; les maths portables n'en font pas partie (D-52). | réalisée (#38, 2026-12-17) | #38 ; requires directs restants : `ui/time_picker.cljc`, `auto_opti/routings.cljc`, démos |
| D-03 | auto-sim dépend d'auto-opti, jamais l'inverse ; la mécanique d'exécution n'existe qu'à un endroit. | actée | REQ-NFR-006 |
| D-04 | auto-sim est une bibliothèque, pas un framework : le client assemble et contrôle. | actée | REQ-NFR-005 ; le nouveau moteur s'y tient (modèle = map de fonctions et de données fournie par le client) |
| D-05 | Noyau portable cljc agnostique du rendu, rendu web cljs posé sur le socle, dans un même projet. | actée | REQ-NFR-003 ; `engine/` ne requiert ni `ui/` ni `src/cljs` |
| D-06 | Les modèles métier génériques sont des projets à part (job shop → auto-js) ; auto-sim n'en garde que des démonstrateurs. | actée | PRD non-goals |
| D-07 | Mêmes résultats JVM/JS à graine fixée **possibles** avec un générateur portable, pas garantis pour tout générateur. | actée | REQ-NFR-001 ; voir Q-03 |
| D-08 | Pas d'aléa cryptographique ; la flexibilité du modèle prime sur la vitesse brute. | actée | PRD non-goals |
| D-09 | Licence double AGPL-3.0 + commerciale ; plus de publication Clojars, consommation par `:git/sha`. | actée | PR #36, PR #34 |
| D-10 | Vocabulaire : « réplication » (jamais « répétition »), « map » (jamais « carte »), « la LA » (jamais « recette »). | actée | en-têtes des specs |
| D-32 | **Le nouveau moteur (`wip` → `nouveau-moteur`, issu de `simplify`) est la cible**, l'ancien (`simulation_engine/**`) est abandonné. Tranche Q-01. | actée (2026-12-16) | #25, #27 ; PR #52 |
| D-33 | Dépendances Hephaistox déclarées dans `deps.edn` et épinglées sur le `main` publié : auto-core, auto-opti ; auto-web (cljc, cljs) dans l'alias `:cljs-deps`. | actée | PR #52 ; #49 |

## Moteur, événements, arrêt

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-11 | Un événement rend ses effets (`::state` + `::future-events`), le moteur les applique ; report = re-datation, annulation = retrait de la liste. | actée | REQ-SIM-004 ; `engine/discrete_event.cljc:run-snapshot` |
| D-12 | ~~`state-contains` entre dans l'annuaire d'arrêt par défaut.~~ Le nouveau moteur n'a plus d'annuaire ; `stop-state-contains` est offert au même titre que les autres critères. | caduque (besoin satisfait) ; abandon confirmé | #42 ; `engine/stopping_criteria.cljc` |
| D-13 | Arrêt par date : s'arrêter **avant** le premier événement dont la date dépasse la date demandée. | réalisée (#63, 2026-12-16) | #63 ; `stop-bucket-sd` regarde la date du prochain événement |
| D-14 | La file des événements futurs passe sur la priority-map immuable d'auto-core. | actée, non réalisée | #8 ; `auto-core.data.priority-map` disponible ; `run-snapshot` retrie tout à chaque itération |
| D-15 | Un type d'événement absent de la liste de priorités ne doit pas passer avant les types connus. | actée, non réalisée | #21 ; `engine/event_ordering.cljc:types` (`.indexOf` → -1) |
| D-16 | Événements fournis : ne packager que les blocs à vrai mécanisme (source temporisée, délai aléatoire). | actée, partiellement réalisée | `engine/entity.cljc:schedule-entity-every` (source temporisée) ; délai aléatoire absent |
| DD-01 | Les cas limites sont des causes d'arrêt documentées (maps `::id ::doc`), jamais des exceptions : `no-future-events`, `causality-broken`, `execution-not-found`, `failed-event-execution` (exception attrapée), `error-happens`, `missing-sorter`. | confirmée (2026-12-16) | `engine/discrete_event.cljc` |
| DD-02 | Les middlewares (`wrap-tap-request`, `wrap-tap-response`, `wrap-rendering`) gardent l'ancienne signature `(f current-event state future-events)` et ne sont branchés nulle part. | écart, à corriger dans #14 (2026-12-16) | `engine/middleware.cljc` ; #14 |
| DD-03 | Les dates de simulation sont des entiers (`::bucket`), donc directement des tranches de tb-var. | confirmée (2026-12-16) | `engine/discrete_event.cljc` ; REQ-STAT-001 |
| DD-04 | Comparateurs fournis : par champ, par type, par hash ; leur composition (le `sorter`) est choisie par le modèle. | confirmée (2026-12-16) ; le comparateur par hash est remplacé par le numéro de séquence (D-40) | `engine/event_ordering.cljc` ; voir Q-03 |
| DD-13 | **Le modèle est le snapshot** : une seule map porte les fonctions (`::event-registry`, `::sorter`, `::stopping-definition`) et l'état courant (`::bucket`, `::state`, `::future-events`, `::past-events`, `::iteration`, `::stopping-criteria`). Conséquence : un snapshot n'est pas une pure donnée (ni sérialisable, ni comparable par `=`). | confirmée (2026-12-16) | `engine/discrete_event.cljc:initial-snapshot`, `continue` ; voir D-36 |
| DD-14 | La trace est la liste complète des événements passés, conservée dans le modèle ; les snapshots intermédiaires ne sont pas stockés. | confirmée (2026-12-16) | `run-snapshot` (`conj past-events`) ; reprend D-26 |
| DD-15 | Les critères d'arrêt sont évalués avant chaque événement ; plusieurs critères se cumulent et toutes les causes atteintes sont rendues. | confirmée (2026-12-16) | `stopping_criteria.cljc:eval` ; `run-snapshot` |

## Entités et ressources

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-17 | Cycle de vie d'une entité à deux états métier (vivant, détruit) ; le `::created` du code est un écart assumé. | actée | audit E-06 ; `engine/entity.cljc` (`created`, `living`, `disposed`) |
| D-18 | Ressources renouvelables (défaut : rend ses items à la libération) ou non renouvelables (consommées). Docstring à corriger maintenant, comportement après la phase 1. | actée, non réalisée | #43 ; `engine/rc.cljc` (docstring inversée), `rc/resource.cljc:defaulting-values` |
| D-19 | Déblocage FIFO et LIFO ; préemption `no-preemption`, et `preemptive-repeat` après la phase 1 ; `preemptive-resume` hors périmètre : une activité interrompue recommence de zéro ou est abandonnée, jamais reprise avec son temps restant (confirmé le 2026-12-16). | actée | #13 ; `rc/unqueueing_policy.cljc`, `rc/preemption_policy.cljc` |
| D-23b | Mise à jour d'une entité détruite ou jamais créée : l'erreur est enregistrée **et** l'opération appliquée (création implicite). | actée | #23 ; `engine/entity.cljc:update`, `dispose*` |
| DD-05 | Une anomalie d'entité ou de ressource est enregistrée comme erreur (`::errors`) sans arrêter la simulation ; seules les erreurs rendues par l'événement lui-même arrêtent (`error-happens`). | confirmée (2026-12-16) | `engine/entity.cljc` ; `engine/rc.cljc` |
| DD-16 | Un événement sorti de la file démarre sa consommation au moment où il sort : les items lui sont réservés avant son exécution. | confirmée (2026-12-16) (introduite par #52) | `rc/resource.cljc:unqueue-attempts` |
| D-35 | L'événement puits `evt-sink` efface par défaut les données de l'entité détruite, comme `dispose` ; garder l'historique passe par un événement distinct `evt-sink-with-history` (sur le modèle de `dispose` / `dispose-with-history`). Remplace DD-17. | actée, non réalisée (2026-12-16) | #23 ; audit N-19 ; `engine/entity.cljc:evt-sink` |
| DD-17 | L'événement `evt-sink` conserve l'état de l'entité par défaut (`dissoc-state?` faux), à l'inverse de `dispose`. | caduque (D-35) ; abandon confirmé | `engine/entity.cljc:evt-sink` ; #23 |
| DD-18 | Consommations identifiées par uuid (auto-core), libérées par ordre de priorité. | confirmée (2026-12-16) ; identifiants par compteur (D-40), libération ciblée (D-47) | `rc/resource/consumption.cljc` |

## Pilotage, réplications, statistiques

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-20 | ~~Verbes de pilotage `play!`, `pause!`, `move-x!`, `fast-forward!`, `rewind!`.~~ La couche `control` n'existe plus ; le moteur offre `run`, `continue`, `run-to`, `run-iteration` ; l'interface a sa barre de contrôle et son time-picker. | caduque → D-37 ; abandon confirmé | `engine/discrete_event.cljc` ; `src/cljs/auto_sim/control_bar.cljs` |
| D-37 | **Couche de pilotage pure dans le noyau.** Des fonctions cljc « snapshot → snapshot » : pas (`step`), avancer jusqu'à une date ou une itération, historique des snapshots pour revenir en arrière ; elles gèrent les critères d'arrêt temporaires (N-08). Ni atom ni minuterie dans le noyau : « jouer », « pause », la vitesse et la boucle d'animation restent dans l'interface, qui appelle ces fonctions. Tranche Q-09. | réalisée (#54, 2026-12-17) | #54 ; #39, #47 |
| D-21 | auto-sim définit la réplication, auto-opti l'exécute (REQ-EXE-002) ; primitive = séquence paresseuse de résultats, `run-n` et pas-à-pas par-dessus ; graine(i) = mélange(graine maître, i).  **Précision du 2026-12-16** : le port d'exécution d'auto-opti n'est pas encore codé ; en R1, les réplications tournent par une boucle séquentielle locale dans auto-sim, derrière la même interface (séquence paresseuse de résultats), et passeront au port d'auto-opti quand il existera. | partiellement réalisée (boucle locale R1, #39, 2026-12-17) | #39, #40 |
| D-22 | Statistiques en ligne = tb-var d'auto-opti préconfigurées ; pas d'accumulateur maison. | actée, non réalisée | #14 ; `auto-opti.tb-var` disponible |
| D-23 | Vérification et validation restent transverses : des briques assemblées par le client. | actée | REQ-VV-001 |
| DD-06 | ~~Protocole `Computation` (direct, par blocs).~~ | caduque ; abandon confirmé | absent du nouveau moteur |
| DD-07 | ~~Lecture par boucle core.async.~~ | caduque ; abandon confirmé | absent du nouveau moteur ; l'animation passe par re-frame (`src/cljs/auto_sim/animation.cljs`) |

## Représentation, trace, prédicats

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-24 | ~~Prédicats = langage de requête `[:mot-clé params…]` traduit par un registre.~~ | caduque → D-42 ; abandon confirmé | absent du nouveau moteur |
| D-25 | ~~Le delta (editscript) est un outil de trace.~~ | caduque → D-42 ; abandon confirmé | absent du nouveau moteur |
| D-26 | Trace complète par défaut ; aucun filtrage implicite. | actée | DD-14 |
| D-27 | ~~Filtres de trace en annuaire + fabrique.~~ Plus de filtres de trace dans le nouveau moteur. | caduque → D-36, D-42 ; abandon confirmé | #48 |

## Rendu web et démonstrateurs

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-28 | Pas de contrainte CSP à gérer : le bundle est un JS externe servi de la même origine. | actée | commit 03d98d3 |
| D-29 | La vue d'une réplication network design reste dans le rendu web d'auto-sim. | actée | AC-017-01 |
| D-38 | Les démonstrateurs sont livrés à la landing par un **jar de ressources** (webjar, `public/demos/…`) publié sur GitHub Packages, que la landing déclare en dépendance et sert depuis le classpath ; pas de copie dans sa target au build. #47 l'emporte sur hephaistox#35. | partiellement réalisée (#47 : webjar construit par bb webjar ; publication sur GitHub Packages à faire, 2026-12-17) | #47 |
| D-34 | Démonstrateur Monte-Carlo (π) : phase 1, lancé par une commande dédiée sur un serveur de dev local ; la simulation tourne sans visuel, l'affichage la lit. | réalisée (#47, 2026-12-17) | #47 |
| DD-19 | Le rendu web est en re-frame + reagent ; les graphiques passent par Chart.js en global (`js/Chart`), non déclaré. | confirmée (2026-12-16) ; Chart.js à déclarer dans `package.json` (#18) | `src/cljs/auto_sim/*.cljs` ; `env/devcards/resources/index.html` |
| DD-20 | Les composants d'interface sans DOM (`ui/speed`, `ui/time_picker`, `ui/links`) sont en cljc et livrés dans le jar. | confirmée (2026-12-16) ; voir Q-13 résolue | `deps.edn :paths` ; voir Q-13 |

## Gammes

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-30 | Les gammes sont génériques, sans lien avec le job shop, avec un volet exécution à aléa encapsulé. | actée, non réalisée | #37 ; `auto_opti/routings.cljc` (« Jobshop data. ») |
| D-39 | **Gammes : une seule famille `auto-sim.production`.** Les deux représentations ne font pas double emploi : `routings` **décrit et tire** (catalogue des routes, probabilité de chaque route, durées constantes ou tirées d'une loi, toujours avec la graine du modèle) ; `route` **exécute** (fait avancer une entité dans sa suite d'opérations tirée). `auto-opti.routings` devient `auto-sim.production.routings`, sans mention du job shop ; une seule fonction `machines` ; les démos tirent leurs gammes par `routings`, plus par `rand-nth`. Tranche la représentation de Q-02 ; le port reste dans #16. | réalisée (#37, 2026-12-16) | #37 ; N-17, N-18, N-20 |
| D-31 | Les routes sortent du noyau, derrière un port « opérations possibles ». Premier pas fait : `production/` est hors de `engine/` et dépend de lui. | réalisée (#16, 2026-12-16) | #16 ; `production/route.cljc`, `production/machine.cljc` |

## Conventions transverses

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-36 | **Fonctions dans le moteur, annuaire seulement en bordure.** Les mécanismes du moteur (définitions d'arrêt, politiques de préemption et de déblocage, ordres des événements, et les filtres de trace s'ils reviennent) sont de simples fonctions. Un annuaire fin (map mot-clé → constructeur + `build`) n'est ajouté que là où un choix doit s'exprimer en données (interface, scénario sauvegardé, génération Automaton), et seulement quand le besoin se présente. L'annuaire des événements (`::event-registry`) reste. Tranche Q-08 ; NFR-002 reformulée. C'est la règle commune avec auto-opti : ses mécanismes sont assez petits pour que chacun se choisisse à la bordure, d'où ses annuaires (précision du 2026-12-16). | actée (2026-12-16) | #42, #48 ; `engine/stopping_criteria.cljc`, `rc/*_policy.cljc` |
| DD-08 | ~~Chaque famille est un registre par défaut (mot-clé → construction).~~ Seul l'annuaire des événements subsiste. | caduque → D-36 ; abandon confirmé | `engine/**` |
| DD-09 | Donnée mal configurée → nil + avertissement (« option C », convention d'auto-opti). Abandonnée par le nouveau moteur, **rétablie pour les erreurs de configuration** le 2026-12-16. | remplacée par D-48 | `engine/**` ; auto-opti REQ-PRN-005, REQ-PRN-006 |
| DD-10 | ~~Validation Malli avant exécution.~~ Aucun schéma ni validation dans le nouveau moteur. | caduque → D-43 ; abandon confirmé | `engine/**` |
| DD-11 | Code portable en cljc, rendu en cljs ; plus de `src/clj`. | confirmée (2026-12-16) | arborescence ; `deps.edn :paths` |
| DD-12 | Les démos sont des tests (`test/demo/cljc`, alias `:test-demo`, lancées en CI) et ne sont plus livrées dans le jar. | confirmée (2026-12-16) (résout l'ancien DD-12) | `deps.edn` ; `bb.edn:gha` |

## Décisions de la relecture du 2026-12-16 (#27)

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-40 | **Départage des simultanés par numéro de séquence.** Le snapshot tient un compteur ; chaque événement posé dans la file (événements initiaux, puis ceux rendus par une exécution, dans l'ordre de la liste) reçoit le numéro suivant. À date et priorité égales, le plus petit numéro passe en premier : premier posé, premier exécuté. Un événement reporté reçoit un nouveau numéro. Le numéro remplace le hash et sert d'identifiant de l'événement dans la file (annulation, #8, #12, #13). Les identifiants d'entités et de consommations viennent aussi d'un compteur dans l'état, plus d'uuid temporels. Tranche Q-03. | réalisée (#63, 2026-12-16) | #63 ; N-16 ; D-07 ; `discrete_event.cljc:number-events`, `event_ordering.cljc:sorter` |
| D-41 | Métadonnées : `package.json` déclare `"license": "SEE LICENSE IN LICENSE.md"` (double licence, D-09) ; le README a ses propres badges et une section « Main features » tirée du PRD. Tranche Q-05. | actée, réalisée le 2026-12-16 | N-29 ; `package.json`, `README.org` |
| D-42 | Prédicats, filtres de trace, delta : aucun n'est réécrit en R1. Les filtres de trace reviennent sous forme de fonctions quand le focus du démonstrateur en a besoin (#48, R2) ; prédicats et delta ne sont pas réécrits sans besoin concret (une condition reste une fonction ; pas de dépendance à editscript). Tranche Q-10. | actée | #48 ; FEAT-005, FEAT-006 |
| D-43 | Validation du modèle : pas de Malli dans le noyau ; une fonction optionnelle de vérification rend les anomalies en données (comme DD-01), sans exception, et le moteur ne l'appelle pas de lui-même. R2. Tranche Q-11.  **Précision (D-48)** : cette vérification est la « fonction de validation dédiée » de l'option C : elle rend à la demande le refus détaillé des erreurs de configuration. | actée, non réalisée | #59 ; N-13 |
| D-44 | On garde `canvas` (réparé, utilisé par les devcards) ; `canvas2` (requis nulle part, interpolation fausse, N-22, N-30) est supprimé. Tranche Q-12. | actée, non réalisée | #18 |
| D-45 | Le port vers l'aléa et les lois d'auto-opti est un module à part, la façade `auto-sim.alea`, et non le module du moteur, qui ne tire aucun aléa. Tranche Q-14. | réalisée (#38, 2026-12-17) | #38 |
| D-46 | Le port « opérations possibles » vit dans auto-sim, famille `production`, hors noyau (pas dans auto-js) ; construit en R2 avec le network design. Complète D-31 et D-39 ; tranche Q-02. | réalisée (#16, 2026-12-16) | #16 |
| D-47 | Une libération rend les consommations de l'entité qui libère (libération ciblée), et non les plus prioritaires. Tranche N-04. | actée, non réalisée | #22 ; N-04 |
| D-48 | **Erreurs de configuration : convention d'auto-opti (option C).** Une construction mal configurée (ressource, ordre, critère d'arrêt, gamme, loi via la façade) ne construit rien, rend `nil` sans exception et journalise un avertissement (`auto-core.log/warn-data`) ; la fonction de validation dédiée (D-43) rend le refus détaillé à la demande. Les résultats de simulation restent en données (DD-01, DD-05) ; les erreurs de configuration découvertes pendant l'exécution (ressource ou type d'événement inconnu) restent en données, avec un avertissement journalisé. Une seule convention d'erreur pour auto-sim et auto-opti. | actée, non réalisée (2026-12-16) | #61 ; auto-opti REQ-PRN-005, REQ-PRN-006 |
| D-49 | **Un événement exécuté avance toujours la date courante.** Quand une exécution rend une cause d'arrêt ou des erreurs, l'événement est compté comme exécuté et la date courante avance à la sienne, comme pour une exécution normale : un snapshot ne contient jamais d'événement passé postérieur à sa date. Corrige REQ-SIM-012 (validée « sans avancer la date ») et précise REQ-SIM-011. | réalisée (#63, 2026-12-16) | #63 ; `engine/discrete_event.cljc:run-snapshot` |
| D-50 | **Graines des réplications : par adresse dès R1** (révisée le 2026-12-17). La graine de la réplication *k* est dérivée de la graine maîtresse et de *k* par auto-opti (`graine-enfant`, auto-opti#31), au lieu d'être la *k*-ième tirée d'un générateur initialisé par la graine maîtresse. Raisons, apparues en passant le démonstrateur π à 500 000 tirages : la suite tirée coûtait 8 tirages et un uuid par graine, l'essentiel du temps d'une réplication ; elle obligeait à parcourir la suite (ou à la porter dans l'événement) pour atteindre la réplication *k* ; la dérivation est pure, en accès direct, et indépendante de l'ordre d'exécution, ce que demande l'exécution déléguée (#39). Les graines changent : la graine maîtresse du démonstrateur est à rechoisir. *Avant révision (2026-12-16)* : une graine par réplication tirée d'une graine maîtresse, graines par adresse reportées après R1. | réalisée (2026-12-17) : `auto-sim.alea/replication-seed`, graine maîtresse du démonstrateur rechoisie | #39, #40 ; auto-opti#31 |
| D-51 | **Démonstrateur Monte-Carlo : une version livrée, une version de référence.** Le webjar s'appelle `com.github.hephaistox/demo-montecarlo` (préfixe `demo-` commun aux démonstrateurs). Seule la version qui calcule avec auto-opti (façade `auto-sim.alea`, moteur et pilotage d'auto-sim, D-53) est livrée ; une version écrite from scratch, sans auto-sim ni auto-opti (générateur Park-Miller, estimation à la main), reste en test : elle sert de référence (mêmes estimations et intervalles sur les points livrés), de test et de documentation de la méthode. | réalisée (#47, 2026-12-17) | #47 ; `test/demo/cljc/auto_sim/demo/montecarlo_scratch_test.cljc` |
| D-52 | **Aucune différence de plateforme dans auto-sim.** auto-sim n'écrit pas de code propre à une plateforme (conditionnels de lecture `#?(:clj …)`, interop `Math/…`, `js/…`) : les fonctions numériques portables viennent d'`auto-opti.maths` (`ceil`, `sqrt`…), requis directement (ce n'est pas de l'aléa, la façade D-02 ne s'en mêle pas), ou d'auto-core. Ainsi, porter auto-sim sur une autre plateforme (par exemple .NET) ne touche pas son code. Les erreurs sont attrapées par `auto-core.error/try-all` (moteur et entités), les positions dans une liste par `auto-core.data.sequence/idx-of` (au lieu de `.indexOf`). Seuls restent les `require` des bibliothèques de test (`clojure.test` / `cljs.test`). | réalisée (2026-12-17) | `ui/time_picker.cljc`, `replications.cljc`, `demo/montecarlo.cljc`, `alea.cljc`, `engine/discrete_event.cljc`, `engine/entity.cljc`, `engine/event_ordering.cljc`, `engine/rc/resource/consumption.cljc` ; auto-core `error.cljc` |
| D-53 | **Une réplication relance le simulateur ; le temps simulé est à l'intérieur.** Les buckets (dates) d'une simulation vivent dans chaque réplication, jamais entre les réplications : celles-ci sont des relances indépendantes, numérotées, et ne sont pas les événements d'une simulation. `auto-sim.replications` garde la définition, le lancement et l'agrégation des réplications ; la simulation des réplications (`replications/model`, une réplication par itération du moteur, datée par son numéro) est retirée. Le démonstrateur π est lui-même une simulation à événements discrets : à chaque date entière, un événement lance une fléchette, tirée avec la graine enfant de la date (`auto-sim.alea/child-seed`) ; un indicateur, variable temporelle d'auto-opti (tb-var « dernière valeur », stockage contigu réservé pour toutes les dates), donne en ligne le nombre de vertes à chaque date, et l'interface le lit au lieu de tenir son propre cache ; l'estimation de π et son intervalle de confiance se lisent sur ce seul indicateur, sans les réplications. | réalisée (2026-12-17) | #47, #54 ; D-21, D-50 |

## Questions ouvertes

| ID   | Question | Source |
|------|----------|--------|
| Q-01 | ~~Quelle base fait foi ?~~ Tranchée : le nouveau moteur (D-32). | #25 |
| Q-02 | ~~Gammes : port et représentation.~~ Tranchée le 2026-12-16 : représentation D-39, place du port D-46. | #16, #37 |
| Q-03 | ~~Ordre des simultanés JVM/JS.~~ Tranchée le 2026-12-16 : numéro de séquence à la pose dans la file (D-40). | #21 |
| Q-04 | ~~Dépendances non déclarées.~~ Résolue par #52 ; le reste (auto-web requis par `ui/speed.cljc`) par 0a31163 (voir Q-13). | #49 |
| Q-05 | ~~Métadonnées à aligner.~~ Tranchée le 2026-12-16 : D-41. | `package.json`, `README.org` |
| Q-06 | ~~#45 encore ouverte.~~ Fermée. | #45 |
| Q-07 | ~~Java 22 contre 21.~~ Java 21 partout. | `.github/workflows/*.yml` |
| Q-08 | ~~Annuaire ou fonctions (NFR-002).~~ Tranchée le 2026-12-16 : fonctions dans le moteur, annuaire seulement en bordure (D-36). | #42, #48 |
| Q-09 | ~~Pilotage.~~ Tranchée le 2026-12-16 : couche pure dans le noyau, minuterie dans l'interface (D-37). | #54 |
| Q-10 | ~~Prédicats, filtres de trace, delta.~~ Tranchée le 2026-12-16 : D-42. | #48 |
| Q-11 | ~~Validation du modèle.~~ Tranchée le 2026-12-16 : vérification optionnelle, anomalies en données, sans Malli (D-43). | #59 |
| Q-12 | ~~`canvas` ou `canvas2` ?~~ Tranchée le 2026-12-16 : `canvas` (D-44). | #18 |
| Q-14 | ~~Où ranger le port `AleaEtLois` ?~~ Tranchée le 2026-12-16 : module à part, façade `auto-sim.alea` (D-45). | #38 |
| Q-15 | ~~Blocs du `.sysreq`.~~ Faite le 2026-12-16 : les blocs du `.sysreq` portent les noms des modules du `.domain`. | `auto_sim.sysreq` |
| Q-13 | ~~Interface dans le jar.~~ Résolue par 0a31163 (`merge-opts` rapatrié) : `ui/*.cljc` ne requiert plus auto-web ; les composants restent dans le jar jusqu'au jar de composants partagés (#47). | #17 |

Les éléments communs avec d'autres projets (vocabulaire D-10, documentation des anomalies en données DD-01/DD-05,
annuaire fin en bordure D-36) sont candidats au socle ou à une convention Automaton partagée avec auto-opti.

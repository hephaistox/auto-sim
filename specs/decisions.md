# Registre des décisions d'auto-sim — 2026-12-16 (nouveau moteur)

Livrable de l'issue #25 (Spec 1/4), refait sur le **nouveau moteur** (branche `nouveau-moteur`, PR #52), qui est
la cible depuis la décision du 2026-12-16. Il reprend le registre de la PR #50 (ancien moteur) : chaque décision
y est revue contre le nouveau code, gardée, mise à jour ou déclarée caduque, et les décisions implicites du
nouveau code sont ajoutées.

Statuts :

- **actée** : décision écrite et sourcée (issue, commit, décision du mainteneur) ;
- **actée, non réalisée** : décision prise, que le code ne suit pas encore (l'écart est suivi par une issue) ;
- **déduite** : lue dans le code, jamais écrite comme décision ; à confirmer à l'étape 3 (#27) ;
- **caduque** : portait sur un mécanisme de l'ancien moteur absent du nouveau ; à confirmer qu'on l'abandonne,
  ou à rouvrir comme question ;
- **ouverte** : question à trancher à l'étape 3.

Les chemins sont relatifs à `src/cljc/auto_sim/` sauf mention contraire. Les numéros d'issue sans préfixe
renvoient à `hephaistox/auto-sim`.

## Périmètre et dépendances

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-01 | auto-sim ne fait pas d'optimisation : critères, comparateurs, optimiseurs relèvent d'auto-opti ; auto-sim est consommé par une évaluation. | actée | PRD non-goals |
| D-02 | L'aléa et les lois viennent d'auto-opti par un port ; auto-sim ne recode pas l'aléa. Forme retenue : une façade de fonctions `auto-sim.alea`, seul point de `require` d'auto-opti. | actée, non réalisée | #38 ; requires directs restants : `ui/time_picker.cljc`, `auto_opti/routings.cljc`, démos |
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
| D-12 | ~~`state-contains` entre dans l'annuaire d'arrêt par défaut.~~ Le nouveau moteur n'a plus d'annuaire ; `stop-state-contains` est offert au même titre que les autres critères. | caduque (besoin satisfait) | #42 ; `engine/stopping_criteria.cljc` |
| D-13 | Arrêt par date : s'arrêter **avant** le premier événement dont la date dépasse la date demandée. | actée, non réalisée | #24 ; `stop-bucket-sd` évalue la date du dernier événement exécuté |
| D-14 | La file des événements futurs passe sur la priority-map immuable d'auto-core. | actée, non réalisée | #8 ; `auto-core.data.priority-map` disponible ; `run-snapshot` retrie tout à chaque itération |
| D-15 | Un type d'événement absent de la liste de priorités ne doit pas passer avant les types connus. | actée, non réalisée | #21 ; `engine/event_ordering.cljc:types` (`.indexOf` → -1) |
| D-16 | Événements fournis : ne packager que les blocs à vrai mécanisme (source temporisée, délai aléatoire). | actée, partiellement réalisée | `engine/entity.cljc:schedule-entity-every` (source temporisée) ; délai aléatoire absent |
| DD-01 | Les cas limites sont des causes d'arrêt documentées (maps `::id ::doc`), jamais des exceptions : `no-future-events`, `causality-broken`, `execution-not-found`, `failed-event-execution` (exception attrapée), `error-happens`, `missing-sorter`. | déduite | `engine/discrete_event.cljc` |
| DD-02 | Les middlewares (`wrap-tap-request`, `wrap-tap-response`, `wrap-rendering`) gardent l'ancienne signature `(f current-event state future-events)` et ne sont branchés nulle part. | déduite (écart) | `engine/middleware.cljc` ; #14 |
| DD-03 | Les dates de simulation sont des entiers (`::bucket`), donc directement des tranches de tb-var. | déduite | `engine/discrete_event.cljc` ; REQ-STAT-001 |
| DD-04 | Comparateurs fournis : par champ, par type, par hash ; leur composition (le `sorter`) est choisie par le modèle. | déduite | `engine/event_ordering.cljc` ; voir Q-03 |
| DD-13 | **Le modèle est le snapshot** : une seule map porte les fonctions (`::event-registry`, `::sorter`, `::stopping-definition`) et l'état courant (`::bucket`, `::state`, `::future-events`, `::past-events`, `::iteration`, `::stopping-criteria`). Conséquence : un snapshot n'est pas une pure donnée (ni sérialisable, ni comparable par `=`). | déduite | `engine/discrete_event.cljc:initial-snapshot`, `continue` ; voir D-36 |
| DD-14 | La trace est la liste complète des événements passés, conservée dans le modèle ; les snapshots intermédiaires ne sont pas stockés. | déduite | `run-snapshot` (`conj past-events`) ; reprend D-26 |
| DD-15 | Les critères d'arrêt sont évalués avant chaque événement ; plusieurs critères se cumulent et toutes les causes atteintes sont rendues. | déduite | `stopping_criteria.cljc:eval` ; `run-snapshot` |

## Entités et ressources

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-17 | Cycle de vie d'une entité à deux états métier (vivant, détruit) ; le `::created` du code est un écart assumé. | actée | audit E-06 ; `engine/entity.cljc` (`created`, `living`, `disposed`) |
| D-18 | Ressources renouvelables (défaut : rend ses items à la libération) ou non renouvelables (consommées). Docstring à corriger maintenant, comportement après la phase 1. | actée, non réalisée | #43 ; `engine/rc.cljc` (docstring inversée), `rc/resource.cljc:defaulting-values` |
| D-19 | Déblocage FIFO et LIFO ; préemption `no-preemption`, et `preemptive-repeat` après la phase 1 ; `preemptive-resume` hors périmètre : une activité interrompue recommence de zéro ou est abandonnée, jamais reprise avec son temps restant (confirmé le 2026-12-16). | actée | #13 ; `rc/unqueueing_policy.cljc`, `rc/preemption_policy.cljc` |
| D-23b | Mise à jour d'une entité détruite ou jamais créée : l'erreur est enregistrée **et** l'opération appliquée (création implicite). | actée | #23 ; `engine/entity.cljc:update`, `dispose*` |
| DD-05 | Une anomalie d'entité ou de ressource est enregistrée comme erreur (`::errors`) sans arrêter la simulation ; seules les erreurs rendues par l'événement lui-même arrêtent (`error-happens`). | déduite | `engine/entity.cljc` ; `engine/rc.cljc` |
| DD-16 | Un événement sorti de la file démarre sa consommation au moment où il sort : les items lui sont réservés avant son exécution. | déduite (introduite par #52) | `rc/resource.cljc:unqueue-attempts` |
| D-35 | L'événement puits `evt-sink` efface par défaut les données de l'entité détruite, comme `dispose` ; garder l'historique passe par un événement distinct `evt-sink-with-history` (sur le modèle de `dispose` / `dispose-with-history`). Remplace DD-17. | actée, non réalisée (2026-12-16) | #23 ; audit N-19 ; `engine/entity.cljc:evt-sink` |
| DD-17 | L'événement `evt-sink` conserve l'état de l'entité par défaut (`dissoc-state?` faux), à l'inverse de `dispose`. | caduque (D-35) | `engine/entity.cljc:evt-sink` ; #23 |
| DD-18 | Consommations identifiées par uuid (auto-core), libérées par ordre de priorité. | déduite | `rc/resource/consumption.cljc` |

## Pilotage, réplications, statistiques

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-20 | ~~Verbes de pilotage `play!`, `pause!`, `move-x!`, `fast-forward!`, `rewind!`.~~ La couche `control` n'existe plus ; le moteur offre `run`, `continue`, `run-to`, `run-iteration` ; l'interface a sa barre de contrôle et son time-picker. | caduque → D-37 | `engine/discrete_event.cljc` ; `src/cljs/auto_sim/control_bar.cljs` |
| D-37 | **Couche de pilotage pure dans le noyau.** Des fonctions cljc « snapshot → snapshot » : pas (`step`), avancer jusqu'à une date ou une itération, historique des snapshots pour revenir en arrière ; elles gèrent les critères d'arrêt temporaires (N-08). Ni atom ni minuterie dans le noyau : « jouer », « pause », la vitesse et la boucle d'animation restent dans l'interface, qui appelle ces fonctions. Tranche Q-09. | actée, non réalisée (2026-12-16) | #54 ; #39, #47 |
| D-21 | auto-sim définit la réplication, auto-opti l'exécute (REQ-EXE-002) ; primitive = séquence paresseuse de résultats, `run-n` et pas-à-pas par-dessus ; graine(i) = mélange(graine maître, i). | actée, non réalisée | #39, #40 |
| D-22 | Statistiques en ligne = tb-var d'auto-opti préconfigurées ; pas d'accumulateur maison. | actée, non réalisée | #14 ; `auto-opti.tb-var` disponible |
| D-23 | Vérification et validation restent transverses : des briques assemblées par le client. | actée | REQ-VV-001 |
| DD-06 | ~~Protocole `Computation` (direct, par blocs).~~ | caduque | absent du nouveau moteur |
| DD-07 | ~~Lecture par boucle core.async.~~ | caduque | absent du nouveau moteur ; l'animation passe par re-frame (`src/cljs/auto_sim/animation.cljs`) |

## Représentation, trace, prédicats

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-24 | ~~Prédicats = langage de requête `[:mot-clé params…]` traduit par un registre.~~ | caduque → Q-10 | absent du nouveau moteur |
| D-25 | ~~Le delta (editscript) est un outil de trace.~~ | caduque → Q-10 | absent du nouveau moteur |
| D-26 | Trace complète par défaut ; aucun filtrage implicite. | actée | DD-14 |
| D-27 | ~~Filtres de trace en annuaire + fabrique.~~ Plus de filtres de trace dans le nouveau moteur. | caduque → D-36, Q-10 | #48 |

## Rendu web et démonstrateurs

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-28 | Pas de contrainte CSP à gérer : le bundle est un JS externe servi de la même origine. | actée | commit 03d98d3 |
| D-29 | La vue d'une réplication network design reste dans le rendu web d'auto-sim. | actée | AC-017-01 |
| D-38 | Les démonstrateurs sont livrés à la landing par un **jar de ressources** (webjar, `public/demos/…`) publié sur GitHub Packages, que la landing déclare en dépendance et sert depuis le classpath ; pas de copie dans sa target au build. #47 l'emporte sur hephaistox#35. | actée, non réalisée (2026-12-16) | #47 |
| D-34 | Démonstrateur Monte-Carlo (π) : phase 1, lancé par une commande dédiée sur un serveur de dev local ; la simulation tourne sans visuel, l'affichage la lit. | actée, non réalisée | #47 |
| DD-19 | Le rendu web est en re-frame + reagent ; les graphiques passent par Chart.js en global (`js/Chart`), non déclaré. | déduite | `src/cljs/auto_sim/*.cljs` ; `env/devcards/resources/index.html` |
| DD-20 | Les composants d'interface sans DOM (`ui/speed`, `ui/time_picker`, `ui/links`) sont en cljc et livrés dans le jar. | déduite | `deps.edn :paths` ; voir Q-13 |

## Gammes

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-30 | Les gammes sont génériques, sans lien avec le job shop, avec un volet exécution à aléa encapsulé. | actée, non réalisée | #37 ; `auto_opti/routings.cljc` (« Jobshop data. ») |
| D-39 | **Gammes : une seule famille `auto-sim.production`.** Les deux représentations ne font pas double emploi : `routings` **décrit et tire** (catalogue des routes, probabilité de chaque route, durées constantes ou tirées d'une loi, toujours avec la graine du modèle) ; `route` **exécute** (fait avancer une entité dans sa suite d'opérations tirée). `auto-opti.routings` devient `auto-sim.production.routings`, sans mention du job shop ; une seule fonction `machines` ; les démos tirent leurs gammes par `routings`, plus par `rand-nth`. Tranche la représentation de Q-02 ; le port reste dans #16. | actée, non réalisée (2026-12-16) | #37 ; N-17, N-18, N-20 |
| D-31 | Les routes sortent du noyau, derrière un port « opérations possibles ». Premier pas fait : `production/` est hors de `engine/` et dépend de lui. | actée, partiellement réalisée | #16 ; `production/route.cljc`, `production/machine.cljc` |

## Conventions transverses

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-36 | **Fonctions dans le moteur, annuaire seulement en bordure.** Les mécanismes du moteur (définitions d'arrêt, politiques de préemption et de déblocage, ordres des événements, et les filtres de trace s'ils reviennent) sont de simples fonctions. Un annuaire fin (map mot-clé → constructeur + `build`) n'est ajouté que là où un choix doit s'exprimer en données (interface, scénario sauvegardé, génération Automaton), et seulement quand le besoin se présente. L'annuaire des événements (`::event-registry`) reste. Tranche Q-08 ; NFR-002 reformulée. | actée (2026-12-16) | #42, #48 ; `engine/stopping_criteria.cljc`, `rc/*_policy.cljc` |
| DD-08 | ~~Chaque famille est un registre par défaut (mot-clé → construction).~~ Seul l'annuaire des événements subsiste. | caduque → D-36 | `engine/**` |
| DD-09 | ~~Donnée mal configurée → nil + avertissement (« option C »).~~ Le nouveau moteur documente les anomalies en données (`::errors`, causes d'arrêt). | caduque, remplacée par DD-01 / DD-05 | `engine/**` |
| DD-10 | ~~Validation Malli avant exécution.~~ Aucun schéma ni validation dans le nouveau moteur. | caduque → Q-11 | `engine/**` |
| DD-11 | Code portable en cljc, rendu en cljs ; plus de `src/clj`. | déduite | arborescence ; `deps.edn :paths` |
| DD-12 | Les démos sont des tests (`test/demo/cljc`, alias `:test-demo`, lancées en CI) et ne sont plus livrées dans le jar. | déduite (résout l'ancien DD-12) | `deps.edn` ; `bb.edn:gha` |

## Questions ouvertes

| ID   | Question | Source |
|------|----------|--------|
| Q-01 | ~~Quelle base fait foi ?~~ Tranchée : le nouveau moteur (D-32). | #25 |
| Q-02 | **Gammes : port.** ~~Représentation~~ tranchée le 2026-12-16 (D-39). Reste le port « opérations possibles » (#16) : où vit-il (auto-sim hors noyau, auto-js) ? | #16 |
| Q-03 | **Ordre des simultanés JVM/JS.** Le départage par hash diffère entre clj et cljs, ce qui contredit D-07. Remplacer par un numéro de séquence (naturel avec la priority-map, #8) ? | #21 |
| Q-04 | ~~Dépendances non déclarées.~~ Résolue par #52, sauf auto-web-cljc, requis par `ui/speed.cljc` (sur `:paths`) et déclaré seulement dans `:cljs-deps` : voir Q-13. | #49 |
| Q-05 | Métadonnées à aligner : `package.json` déclare MIT ; le README pointe les badges et le wiki d'auto-core, et sa section « Main features » est vide. | `package.json`, `README.org` |
| Q-06 | ~~#45 encore ouverte.~~ Fermée. | #45 |
| Q-07 | ~~Java 22 contre 21.~~ Java 21 partout. | `.github/workflows/*.yml` |
| Q-08 | ~~Annuaire ou fonctions (NFR-002).~~ Tranchée le 2026-12-16 : fonctions dans le moteur, annuaire seulement en bordure (D-36). | #42, #48 |
| Q-09 | ~~Pilotage.~~ Tranchée le 2026-12-16 : couche pure dans le noyau, minuterie dans l'interface (D-37). | #54 |
| Q-10 | **Prédicats, filtres de trace, delta.** Absents du nouveau moteur. Lesquels reviennent, et quand ? (le focus et le filtrage déclaratif du démonstrateur sont le premier besoin cité) | D-24, D-25, D-27 ; #48 |
| Q-11 | **Validation du modèle.** Plus aucune validation (Malli) : un modèle mal formé échoue à l'exécution (cause d'arrêt) ou silencieusement. Faut-il la réintroduire, et sous quelle forme ? | DD-10 ; ancien REQ-SIM-002 |
| Q-12 | **`canvas` ou `canvas2` ?** `canvas` est réparé et utilisé par les devcards ; `canvas2` n'est requis nulle part et son interpolation de trajectoire est fausse. | #18 |
| Q-14 | **Où ranger le port `AleaEtLois` ?** Le `.domain` le place dans le module du moteur, qui ne tire aucun aléa ; seuls les gammes, `ui/time_picker` (maths) et les démos appellent auto-opti. Module à part (façade `auto-sim.alea`, #38) ou au niveau du contexte ? | `auto_sim.domain` ; `auto_sim.arch.notes.md` |
| Q-15 | **Blocs du `.sysreq`.** Leurs `scoped-to` (Simulation, Ressources, Representation, NFR…) ne reprennent pas les modules du `.domain` : les aligner à la relecture. | `auto_sim.sysreq-gaps.report` |
| Q-13 | **Interface dans le jar.** `ui/*.cljc` est livré dans le jar mais dépend d'auto-web, absent de `:deps`. Déclarer auto-web-cljc, ou sortir l'interface du jar du noyau ? | #17 |

Les éléments communs avec d'autres projets (vocabulaire D-10, documentation des anomalies en données DD-01/DD-05,
annuaire fin en bordure D-36) sont candidats au socle ou à une convention Automaton partagée avec auto-opti.

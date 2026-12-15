# Registre des décisions d'auto-sim — 2026-12-15

Livrable de l'issue #25 (Spec 1/4). Rassemble les décisions éparses dans le spécif (`auto_sim.prd`,
`.sysreq`, `.domain`, `.arch`), l'audit (`audit-code.md`), les messages de commit de la branche `specy`
et les issues, plus les décisions implicites lues dans le code.

Statuts :

- **actée** : décision écrite et sourcée (issue, commit, décision du mainteneur) ;
- **déduite** : lue dans le code, jamais écrite comme décision ; à confirmer à l'étape 3 (#27) ;
- **ouverte** : contradiction ou question à trancher à l'étape 3.

Les numéros d'issue sans préfixe renvoient à `hephaistox/auto-sim`.

## Périmètre et dépendances

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-01 | auto-sim ne fait pas d'optimisation : critères, comparateurs, optimiseurs relèvent d'auto-opti ; auto-sim est consommé par une évaluation. | actée | PRD non-goals ; PRD auto-opti non-goals |
| D-02 | L'aléa et les lois viennent d'auto-opti par un port ; auto-sim ne recode pas l'aléa. | actée | PRD non-goals ; REQ-NFR-001 ; #38 |
| D-03 | auto-sim dépend d'auto-opti, jamais l'inverse ; la mécanique d'exécution n'existe qu'à un endroit. | actée | REQ-NFR-006 ; AC-010-05 |
| D-04 | auto-sim est une bibliothèque, pas un framework : le client assemble et contrôle ; ce qui n'est pas spécifié (vue d'une réplication) reste au client, sans point d'extension rappelé par le moteur. | actée | REQ-NFR-005 ; commit 39b158f |
| D-05 | Deux couches dans un même projet : noyau portable cljc agnostique du rendu, rendu web cljs posé sur le socle. | actée | REQ-NFR-003 ; hephaistox#35 |
| D-06 | Les modèles métier génériques sont des projets à part (job shop → auto-js, network design → projet dédié le cas échéant) ; auto-sim n'en garde que des démonstrateurs particuliers. | actée | PRD non-goals ; commit bb299e5 |
| D-07 | Mêmes résultats JVM/JS à graine fixée **possibles** avec un générateur portable, pas garantis pour tout générateur. | actée | commits 5b8e759, 0e36b0a ; REQ-NFR-001 |
| D-08 | Pas d'aléa cryptographique ; la flexibilité du modèle et des registres prime sur la vitesse brute. | actée | PRD non-goals |
| D-09 | Licence double AGPL-3.0 + commerciale ; plus de publication Clojars, consommation par `:git/sha`. | actée | PR #36, PR #34 |
| D-10 | Vocabulaire : « réplication » (jamais « répétition »), « map » (jamais « carte »), « la LA » (jamais « recette »). | actée | commit 0a8642f ; en-têtes des specs |

## Moteur, événements, arrêt

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-11 | L'exécution d'un événement rend ses effets (`::state` + `::future-events`), l'ordonnanceur les applique au snapshot ; report = re-datation, annulation = retrait de la liste, pas d'effets séparés. | actée (2026-12-15) | REQ-SIM-004 ; commit f0c6b3c ; `event_return.cljc` |
| D-12 | `state-contains` entre dans l'annuaire d'arrêt par défaut (plutôt que de le retirer du spécif). | actée (2026-12-15) | audit, lecture d'ensemble ; #42 |
| D-13 | Arrêt par date : s'arrêter **avant** le premier événement dont la date dépasse la date demandée. | actée | #24 |
| D-14 | La file des événements futurs passe sur la priority-map immuable d'auto-core (plus de tri complet à chaque itération). | actée | #8 ; auto-core#25 |
| D-15 | Un type d'événement absent de la liste de priorités ne doit pas passer avant les types connus (comportement actuel non voulu). | actée | #21 |
| D-16 | Événements fournis : ne packager que les blocs à vrai mécanisme (source temporisée, délai aléatoire) ; aiguillage et affectation restent écrits dans le modèle. | actée | commit cf27bc9 ; PRD FEAT-007 |
| DD-01 | Les cas limites (causalité rompue, exécution introuvable, échec d'exécution, plus d'événements futurs) sont des documents standards enregistrés, pas des exceptions. | déduite | `simulation_engine/impl/built_in_sd/**` |
| DD-02 | Middlewares autour de l'exécution d'un événement : validation de requête, validation de réponse, rendu d'état, tapping. | déduite | `impl/middleware/registry.cljc` |
| DD-03 | Les dates de simulation sont des entiers (`long`), ce qui en fait directement des tranches de tb-var. | déduite | `.arch` (`typedef Date = long`) ; REQ-STAT-001 |
| DD-04 | Les événements simultanés sont départagés par champs, puis type, puis hash. | déduite | `simulation_engine/ordering.cljc` ; #21 |

## Entités et ressources

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-17 | Cycle de vie d'une entité à deux états métier (vivant, détruit) ; le `::created` du code est un écart assumé, sans changement de code demandé. | actée (2026-12-15) | commit 387b70e ; audit E-06 |
| D-18 | Ressources renouvelables (défaut : rend ses items à la libération) ou non renouvelables (consommées). | actée | commit a56c362 ; REQ-RC ; #43 (non implémenté, docstring inversée) |
| D-19 | Déblocage : FIFO et LIFO par défaut. Préemption : `no-preemption` par défaut et `preemptive-repeat` spécifiée ; `preemptive-resume` hors périmètre. | actée | commit 215c0e3 ; AC-007-02 ; audit E-07 |
| DD-05 | Une anomalie d'entité (double création, mise à jour après destruction…) est enregistrée comme erreur sans arrêter la simulation ; l'arrêt sur corruption est un critère d'arrêt optionnel. | déduite | `entity.cljc` ; #23 |

## Pilotage, réplications, statistiques

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-20 | Verbes de pilotage : `play!`, `pause!`, `move-x!`, `fast-forward!`, `rewind!` ; pas de `next!`. | actée | commit 28ecb94 ; `control.cljc` |
| D-21 | auto-sim définit la réplication, auto-opti l'exécute (port d'exécution REQ-EXE-002) ; entrée = séquence paresseuse de graines ; arrêt libre décidé par le client. | actée | commits 48f4e0b, 2020831, 06c249f, bc3df4c ; #39, #40 |
| D-22 | Statistiques en ligne = tb-var d'auto-opti préconfigurées ; auto-sim n'ajoute que le branchement des événements, pas d'accumulateur maison. | actée | commit 01e355e ; REQ-STAT-001 |
| D-23 | Vérification et validation restent transverses : pas d'interface générique, des briques assemblées par le client. | actée | commit 7d9ccfe ; REQ-VV-001 |
| DD-06 | Deux stratégies d'exécution et de stockage derrière le protocole `Computation` : directe et par blocs. | déduite | `control/computation/impl/{direct,chunk}.cljc` |
| DD-07 | La lecture (`play!`) est une boucle asynchrone core.async (`go-loop` + `timeout`), en clj comme en cljs. | déduite | `control.cljc:41` |

## Représentation, trace, prédicats

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-24 | Prédicats = langage de requête `[:mot-clé params…]`, traduit par un registre extensible, rend vrai/faux/nil. | actée | commit a5e6c98 ; REQ-PRE-001 |
| D-25 | Le delta (editscript) est un outil de trace sur états complets, pas un mécanisme de rendu ; le rendu se recalcule depuis l'état complet. | actée | commit bc7f69b ; REQ-RND-002 |
| D-26 | Trace complète par défaut ; aucun filtrage implicite. | actée | REQ-RND-004 ; commit 8f26822 |
| D-27 | Les filtres de trace passent d'une bibliothèque de fonctions à un annuaire + fabrique (motif registre). | actée (oral, 2026-12-15) | #48 ; audit |

## Rendu web et démonstrateurs

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-28 | Pas de contrainte CSP à gérer : le bundle est un JS externe servi de la même origine. | actée | commit 03d98d3 |
| D-29 | La vue d'une réplication network design est une charge comparable à une application, mais reste dans le rendu web d'auto-sim. | actée | commit 8421409 ; AC-017-01 |

## Gammes

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| D-30 | Les gammes (routings) sont rapatriées d'auto-opti dans auto-sim, génériques, sans lien avec le job shop ; volet exécution (gamme, prochaine opération, dernière, durée) à aléa encapsulé. | actée | commits 512ae6c, 8ad12dd ; #37 ; REQ-GAM-001/002 |
| D-31 | Les routes sortent du noyau, derrière un port « opérations possibles » ; la séquence fixe devient une implémentation rangée avec le job shop (auto-js). | actée | #16 |

## Conventions transverses (motif Automaton)

| ID   | Décision | Statut | Source |
|------|----------|--------|--------|
| DD-08 | Chaque famille est un registre par défaut (mot-clé → fonction de construction) ; un nom absent rend nil, sans erreur. | déduite | REQ-NFR-002 ; registres listés dans `stack-binding.yaml` |
| DD-09 | Paramètres en maps à clés qualifiées ; donnée mal configurée → rien construit, nil + avertissement (« option C »). | déduite | `coherence-auto-opti.md` ; `simulation_engine.cljc` |
| DD-10 | Validation par Malli, via `auto-core.schema` (aujourd'hui `automaton-core.adapters.schema`), avant exécution. | déduite | 14 fichiers de `src/cljc` ; REQ-SIM-002 |
| DD-11 | Tout le code est en cljc ; aucun `src/clj` (pourtant listé dans `:paths`). | déduite | arborescence ; #49 |
| DD-12 | Les démos vivent dans `src/cljc/auto_sim/demo/**`, donc sont livrées dans le jar. | déduite | `deps.edn :paths` ; #49 |

## Questions ouvertes

| ID   | Question | Source |
|------|----------|--------|
| Q-01 | **Quelle base fait foi ?** #25 demandait d'analyser `simplify`, pas `main`. Les specs décrivent la lignée `main` (`specy`, 70 fichiers `simulation_engine/**`). `simplify` (2c2d656) est un moteur réduit (22 fichiers cljc, `auto-sim.engine`, `route`, `machine`) avec 6 fichiers cljs, et c'est lui que décrivent #8, #16, #21, #23 et #24. Il faut soit acter `specy`/`main` comme base, soit relire `simplify` contre les specs. | #25 ; branches |
| Q-02 | **D-30 contre D-31.** #16 sort les routes du noyau derrière un port, alors que FEAT-008 / REQ-GAM rapatrient les gammes dans auto-sim. Elles peuvent se concilier (gammes dans auto-sim, hors noyau, comme implémentation du port), mais rien ne l'écrit. | #16 ; REQ-GAM-001 |
| Q-03 | **DD-04 contre D-07.** Le départage des simultanés par hash n'est pas le même en clj et en cljs : l'ordre peut différer d'une plateforme à l'autre, ce qui contredit la reproductibilité JVM/JS. | #21 |
| Q-04 | Dépendances : auto-core, auto-opti (sous deux noms), editscript et core.async sont requis sans être déclarés ; 11 bibliothèques déclarées ne sont requises nulle part (liste dans `stack-binding.yaml`). | #49 ; #41 |
| Q-05 | Métadonnées à aligner : `package.json` déclare MIT (licence AGPL + commerciale), le README pointe les badges d'auto-core, la description codox parle de « core technical functionalities ». | `package.json`, `README.org`, `deps.edn` |
| Q-06 | #45 (report/annulation) est encore ouverte alors que l'écart E-11 est résolu par resserrement du spécif (D-11) : à fermer ou à requalifier. | #45 ; audit E-11 |
| Q-07 | Java 22 en validation, 21 dans le workflow des dépendances. | `.github/workflows/*.yml` |

Les éléments communs avec d'autres projets (motif registre DD-08, option C DD-09, validation Malli DD-10,
vocabulaire D-10) sont candidats au socle ou à une convention Automaton partagée avec auto-opti.

# Cohérence du spécif auto-sim ↔ auto-opti — 2026-12-14

> **Note du 2026-12-16** : comparaison faite sur les specs de l'ancien moteur. Les points de frontière (réplications, graines, tb-var, port d'exécution) restent valables pour le nouveau moteur ; les mentions de `simulation_engine/**`, d'annuaires ou de `control` ne le sont plus (voir `decisions.md`).

Comparaison du spécif d'auto-sim (branche `specy`) avec celui d'auto-opti (branche `specy`), demandée pour
vérifier que les deux se tiennent. Globalement très cohérents ; quelques points à réconcilier.

## Alignements (cohérent)

- **Frontière des périmètres.** auto-opti pose en non-goal : « Fournir un moteur de simulation (ordonnanceur
  d'événements, ressources, sémaphores) — cela relève d'auto-sim. » C'est exactement ce que couvre auto-sim
  (FEAT-001/003). Symétriquement, auto-opti ne garde qu'« un exemple qui illustre le contrat », comme auto-sim ne
  garde que des **démonstrateurs** (cas particuliers de job shop / network design). Même philosophie.
- **Réplications — vocabulaire et mécanisme.** auto-opti dit déjà « réplication » (REQ-CRI-011, AC-010-04), pas
  « répétition » : le vocabulaire est donc déjà commun. Surtout, auto-opti porte **le mécanisme générique de
  réplication** : « le même mécanisme réplique une simulation comme une optimisation, en variant la graine et le cas
  échéant les données d'entrée ». C'est précisément ce sur quoi auto-sim s'appuie (US-010 : auto-sim définit la
  réplication, auto-opti l'exécute). Parfaitement aligné.
- **Moteur d'exécution.** auto-opti spécifie un **port d'exécution hexagonal à quatre verbes** (lancer une instance
  avec ses données, interroger son état, l'arrêter, récupérer son résultat ; REQ-EXE-002, issue #33), avec deux
  adaptateurs (local sur pool de threads, distant par REST) et un **parallélisme par degré** (REQ-EXE-001). C'est le
  moteur auquel auto-sim confie l'exécution de ses réplications.
- **Graines par adresse.** auto-opti (REQ-GRA) fournit la même graine de réplication aux solutions comparées à une
  même adresse (expérience, scénario, run, réplication), avec des numéros indépendants de l'ordre des threads. C'est
  le socle de la répétabilité que vise auto-sim (US-010, US-028 « graines gérées pour une réplication répétable »).
- **Port des lois.** auto-opti pose la contrainte « Lois injectées dans la simulation par un port » (issue #12,
  AC-004-02). Même concept que la dépendance aléa/lois d'auto-sim (FEAT-009).
- **Conventions communes.** Registre par défaut + fabrique ; map de paramètres à clés qualifiées ; **convention
  d'erreur option C** (entrée mal configurée → rien construit, nil + avertissement) ; cljc + reader conditionals ;
  validation via auto-core/Malli. Identiques des deux côtés.
- **Deux couches** (Noyau portable + Rendu web) : présentes dans les deux spécifs.

## À réconcilier

- **R-1 — Le port n'est pas « à créer » côté auto-opti, il est spécifié.** auto-sim (FEAT-009, écart E-01) présente le
  port vers auto-opti comme à créer. En réalité auto-opti le **spécifie déjà** (lois : issue #12 ; exécution : port à
  quatre verbes, REQ-EXE-002). À reformuler côté auto-sim : le port est spécifié côté auto-opti ; ce qui manque, c'est
  son **câblage dans le code** d'auto-sim (le noyau ne le consomme pas encore ; seules les démos tirent l'aléa).
- **R-2 — Ancrer la délégation d'exécution.** auto-sim US-010 devrait citer explicitement le mécanisme de réplication
  et le **port d'exécution à quatre verbes** (REQ-EXE-002) d'auto-opti, pour que « auto-sim confie l'exécution à
  auto-opti » renvoie à une exigence précise plutôt qu'à une intention.
- **R-3 — Graines.** auto-sim US-010 / US-028 (répétabilité) devraient s'appuyer sur **REQ-GRA** (graines par adresse)
  d'auto-opti, au lieu de redéfinir la gestion des graines.
- **R-4 — Gammes résiduelles côté auto-opti.** Le PRD, le domain et le sysreq d'auto-opti donnent bien les gammes
  comme « déplacées vers auto-sim » (REQ-GAM retirés). Mais `auto_opti.domain.meta.json` et `stack-binding.yaml`
  (`GammesGeneriques: auto-opti.routings`) y font encore référence. À finir de retirer côté auto-opti, le code
  `routings` vivant désormais dans auto-sim (FEAT-008).
- **R-5 — Noms d'écosystème (écart E-02).** Les specs disent « auto-opti » / « auto-core » ; le **code** d'auto-sim
  importe encore `automaton-optimization` / `automaton-core` (anciens noms longs). Divergence transverse à trancher
  (renommer le code, ou acter la correspondance ancien→nouveau nom).

## Vocabulaire — commun aux deux

map (jamais « carte »), réplication (jamais « répétition »), option C, registre + fabrique, clés qualifiées, « la LA ».

# Notes de réécriture — `auto_sim.prd` (nouveau moteur), 2026-12-16

Pourquoi une réécriture : l'ancien PRD décrivait l'ancien moteur (`simulation_engine/**`), remplacé sur `main` par
le nouveau (D-32). Le nouveau fichier passe `specy validate` (l'ancien avait 20 erreurs de syntaxe) ; les 153
renvois internes ont été vérifiés par script.

Chaque ligne ci-dessous dit : ce que promettait l'ancien PRD, ce que dit le nouveau, et pourquoi.

## 1. Retiré

Ce que l'ancien moteur savait faire et que le nouveau ne fait plus. Les identifiants sont gardés en en-tête du PRD
comme « retirés, à ne pas réutiliser » ; le sysreq n'en cite aucun.

| Ancien contenu | Pourquoi retiré | Ce qui le remplace |
|---|---|---|
| **Piloter avec `play!`** (US-008) : jouer, pause, avancer de x pas, aller au bout, revenir au début, sur un pointeur géré par le moteur. | La couche `control` a disparu. | US-038 « pilotage pur » : pas, aller à, historique ; la minuterie reste dans l'interface (D-37, #54). |
| **Choisir le mode de calcul** (US-009) : `direct` (simple) ou `chunk` (calcule un bloc de pas d'avance). | Le protocole `Computation` a disparu ; pas de projet de le refaire. | Rien. |
| **Installer ressources et entités par `wrap-model`** (US-022, AC-020-03) : envelopper le modèle pour lui ajouter le comportement d'un coup. | Le nouveau moteur n'a rien à installer : les événements appellent directement les fonctions d'entité et de ressource. | Rien. |
| **Prédicats en annuaire** (AC-011-02, AC-011-03) : annuaire extensible de conditions en données (« égal », « et / ou »), avec validation. | Les prédicats ont disparu. | La fonctionnalité FEAT-005 reste, en `wont`, en attendant Q-10. |
| **Filtres de trace ciblés** (AC-012-02) : ne garder que certaines ressources, entités ou causes d'arrêt. | Les filtres `keep-*` ont disparu. | Ils reviendront éventuellement sous forme de fonctions (D-36, #48). |
| **Mentions transverses** : modèle construit par registres et fabriques, validé par Malli ; deltas avec editscript ; événements tout faits `init-events` et `delay-event`. | Rien de cela n'existe dans le nouveau moteur. | Fonctions plutôt qu'annuaires (D-36) ; validation et delta en questions (Q-11, Q-10) ; seul le puits reste dans la bibliothèque d'événements. |

## 2. Requalifié

Même besoin, mais énoncé, statut ou périmètre changé.

| Élément                                                           | Avant                                                              | Maintenant                                                                                                                                                     | Pourquoi                                                                                                 |
|-------------------------------------------------------------------|--------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------|
| **Modèle** (FEAT-001, US-001, AC-001-01)                          | Construit à partir de données et d'un registre, validé par Malli.  | Une simple map de fonctions et de données, fournie par le client.                                                                                              | C'est ce que fait le nouveau moteur (DD-13).                                                             |
| **Ordre, arrêt, middlewares** (US-002, US-003, US-004, AC-004-01) | Choisis dans des registres ; un middleware de validation.          | De simples fonctions ; plus de validation.                                                                                                                     | D-36.                                                                                                    |
| **Politiques FIFO / LIFO et préemption** (US-006, US-007)         | Registre + fabrique.                                               | Une fonction qu'on passe.                                                                                                                                      | D-36.                                                                                                    |
| **Changement de capacité** (US-021, AC-021-01)                    | « Changer la capacité ».                                           | Hausse et baisse, avec les défauts connus signalés (N-01, N-02).                                                                                               | Audit.                                                                                                   |
| **Pilotage et réplications** (FEAT-004)                           | « Contrôle, exécution et réplications », **livré**.                | « Pilotage et réplications », **accepté, à construire**.                                                                                                       | Le contrôle a disparu ; pilotage pur (D-37, #54) et réplications déléguées à auto-opti (D-21, #39, #40). |
| **Prédicats** (FEAT-005)                                          | Livré.                                                             | `wont`, différé.                                                                                                                                               | Absents du nouveau moteur, Q-10.                                                                         |
| **Trace** (FEAT-006)                                              | « Transformation et rendu d'état », livré.                         | « Trace et filtres de trace » : trace complète livrée, filtres à construire. Le delta entre états (US-024) est différé.                                        | D-26, #48, Q-10.                                                                                         |
| **Événements prêts à l'emploi** (FEAT-007, US-013, AC-013-01)     | Puits sans effet, événements initiaux, délai fixe.                 | Puits qui détruit l'entité et efface ses données, variante avec historique.                                                                                    | D-35.                                                                                                    |
| **Source et délai** (US-025, AC-025-01)                           | À construire.                                                      | Source temporisée livrée ; délai aléatoire à construire.                                                                                                       | Code du nouveau moteur.                                                                                  |
| **Indicateurs** (FEAT-012)                                        | « Statistiques en ligne (compteurs) ».                             | « Indicateurs en ligne », avec les tb-var d'auto-opti.                                                                                                         | D-22, #14.                                                                                               |
| **Gammes** (FEAT-008, US-014)                                     | « Rapatriées d'auto-opti », description à construire.              | « Gammes » : description livrée (`production/`) ; exécution et port « opérations possibles » à construire.                                                     | D-30, D-31, #16, #37.                                                                                    |
| **Rendu web** (FEAT-010)                                          | Une seule fonctionnalité pour le rendu et les démonstrateurs.      | Coupée en trois : rendu web générique (FEAT-010), démonstrateur π (FEAT-014, reçoit US-016), démonstrateur network design (FEAT-015, reçoit US-017 et US-030). | Les démonstrateurs ont leur propre calendrier (hephaistox#35, #47).                                      |
| **Démonstrateur π** (US-016, AC-016-01/02)                        | Bundle copié dans la landing, page interactive, question CSP.      | Commande dédiée et serveur de dev local ; la landing plus tard ; vues de #47.                                                                                  | D-34.                                                                                                    |
| **Persona « Projet extérieur »**                                  | Secondaire.                                                        | Exclu tant que l'API bouge **(proposé)**.                                                                                                                      | Aucun utilisateur extérieur ; l'API change encore.                                                       |
| **Vision, problème, non-objectifs**                               | Registres, Malli.                                                  | Map de fonctions, fonctions plutôt qu'annuaires ; le problème cite les défauts graves de l'audit.                                                              | DD-13, D-36, audit.                                                                                      |
| **Jalons**                                                        | R1 spécif et conformité ; R2 π sur la landing ; R3 network design. | R0 nouveau moteur sur `main` (livré) ; R1 démonstrateur π ; R2 conformité et network design ; R3 mécanismes étendus.                                           | Ordre de hephaistox#35 et D-34 ; dates **(proposé)**.                                                    |

## 3. Ajouté

| Ajout                                                             | Contenu                                                                                                                                                                                                              | Source                                                     |
|-------------------------------------------------------------------|----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------|------------------------------------------------------------|
| **Personas**                                                      | « Développeur d'une évaluation par simulation » (Automaton) ; « Visiteur d'un démonstrateur ».                                                                                                                       | #14, #47                                                   |
| **Jobs**                                                          | Modéliser la contention sur des moyens limités ; évaluer une solution par simulation ; comprendre une estimation par Monte-Carlo.                                                                                    | #10 à #14, #47                                             |
| **Objectifs et métriques**                                        | Reproductibilité ; conformité du nouveau moteur ; démonstrateur π montrable ; première appli network design ; évaluation par simulation pour Automaton.                                                              | Audit, hephaistox#35, #47 ; cibles en partie **(proposé)** |
| **Preuves, hypothèses, risques, contraintes, questions ouvertes** | Absents de l'ancien fichier.                                                                                                                                                                                         | Audit, décisions, issues                                   |
| **FEAT-013**                                                      | Stocks discret et continu, attente du premier ou de tous, interruption et reprise.                                                                                                                                   | #10 à #13                                                  |
| **Histoires nouvelles**                                           | US-033 planifier pour l'entité qui agit ; US-034 à US-037 (stocks, conditions, interruptions) ; US-038 pilotage ; US-039 indicateurs agrégés ; US-040 port « opérations possibles » ; US-041 composants d'interface. | #10 à #14, #16, #54                                        |
| **Parcours**                                                      | Le récit en quatre temps du démonstrateur π.                                                                                                                                                                         | #47                                                        |

Des critères ont aussi été ajoutés dans des histoires existantes (AC-002-04/05, AC-003-03/04, AC-010-07,
AC-012-04, AC-015-05, AC-016-04 à 06, AC-019-02, AC-021-02).

## 4. Lien avec le sysreq

Les 51 critères cités par `auto_sim.sysreq` sont tous présents, avec le même identifiant. Quatre ont changé de sens
(AC-001-01, AC-004-01, AC-013-01, AC-016-01/02, voir le tableau 2) ; le nouvel énoncé correspond déjà au sysreq.

**Aligné le 2026-12-16** : les indicateurs en ligne sont `must`, dans le PRD (FEAT-012) comme dans le sysreq (REQ-STAT-001).

## 5. Points proposés — validés le 2026-12-16

Validés avec le PRD ; la mention « (proposé) » est retirée du PRD, et la question ouverte sur le persona
« Projet extérieur » est résolue (exclu). Les deux contradictions ont été tranchées le même jour : pas de reprise avec le temps restant (D-19, #13 mise à
jour) ; livraison à la landing par un jar sur GitHub Packages, comme le prévoit #47 (D-38).

1. **Dates des jalons** : R1 au 2026-12-31, R2 en janvier 2027, R3 en 2027. R1 se limite au pilotage, à la
   reproductibilité et au démonstrateur π, avec la correction de N-06, N-07 et N-08 en critère de sortie (le pilotage
   en a besoin).
2. **Ressources corrigées en R2 seulement** : on suppose que le démonstrateur π n'utilise ni ressource ni gamme, ce qui
   permet de repousser N-01 et N-02.
3. **Persona « Projet extérieur » exclu**.
4. **Deux cibles sans source** : 100 % des démos rejouables à l'identique entre clj et cljs ; aucune logique de
   pilotage dans l'écran du π.
5. **Hypothèse « un générateur portable et un ordre total suffisent à la reproductibilité »** : auto-opti cite d'autres
   sources de divergence (fonctions mathématiques, ordre des collections).
6. **Critère de R2 « au moins un consommateur déclare auto-sim »** : aujourd'hui, ni auto-js ni la landing.
7. **Échéances et responsable des questions ouvertes** : 2026-12-31 pour Q-03 (elle bloque R1), janvier 2027 pour
   les autres ; responsable unique, toi.

## 6. Faiblesses connues du PRD

- **Preuves faibles** : toutes viennent de l'expertise (audit, planning, cadrage oral) ; aucune donnée d'usage,
  puisqu'il n'y a pas d'utilisateur.
- **Bases de référence absentes** : aucun test ne mesure aujourd'hui des trajectoires identiques clj/cljs.
- **Contradictions tranchées le 2026-12-16** : pas de reprise avec le temps restant (D-19) ; livraison par jar
  sur GitHub Packages (#47, D-38).
- **Un seul parcours** (celui du visiteur du π) : aucun pour le développeur ni pour l'assembleur.
- **Gravité** : N-06 et N-07 sont en gravité « moyenne » dans l'audit ; le PRD les regroupe avec N-01, N-02 et N-16
  sous « écarts qui faussent, dépassent ou perdent un résultat », sans les dire graves.
- Q-14 (place du port d'aléa) et Q-15 (blocs du sysreq) relèvent de l'architecture et du sysreq : pas reprises ici.

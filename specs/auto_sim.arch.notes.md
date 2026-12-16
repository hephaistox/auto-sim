# Notes d'extraction de l'architecture d'auto-sim (nouveau moteur) — 2026-12-16

Produit par `specy:architecture-extract-from-code` sur la branche `nouveau-moteur` (6e4e6d9, PR #52), mode
création : l'ancien `auto_sim.arch` décrivait l'ancien moteur et ne passait plus la validation (4 erreurs de
grammaire). Il est remplacé, pas fusionné. On décrit sans corriger.
Validation : `specy validate specs/auto_sim.arch` donne « architecture (dsl) OK » (CLI 1.7.0). Le CLI ne vérifie pas
les références vers le `.domain` et le `.sysreq` (un module, un import ou un REQ inventé passent aussi) : la
cohérence croisée a été vérifiée à part par un script (voir « Traçabilité »).

## Confiance

| Aspect | Confiance | Base |
|---|---|---|
| Conteneurs | haute | `deps.edn :paths` et alias `:cljs-deps`, `:test-clj`, `:test-demo` ; builds de `shadow-cljs.edn` |
| Découpage en composants | haute (noyau), moyenne (rendu) | un composant par module du domaine ; dans le rendu, regroupement par fichier cljs (déduit) |
| Contrats d'interface | haute | fonctions publiques et listes d'arguments lues dans le code ; types = values du domaine |
| Canaux | sans objet | ni broker, ni topic ; les événements re-frame sont modélisés comme opérations `oneway` |
| Connecteurs | haute | `:require` des namespaces ; appel par l'annuaire `::sim/event-registry` |
| Déploiement | moyenne | environnements jvm / nodeJs / navigateur déduits des alias et builds ; aucune IaC, donc ni nœud ni ressource |

## Conteneurs, composants, interfaces

- **NoyauPortable** (cljc, dans le jar) : MoteurAEvenementsDiscrets, OrdreDesEvenements, CriteresDArret,
  Middlewares, Entites, RessourcesEtConsommateurs, Production, Gammes ; à construire : FacadeAlea (#38),
  Replications (#39, #40), StatistiquesEnLigne (#14).
- **ComposantsDInterface** (cljc hiccup, dans le jar) : ComposantsHiccup (module RenduWeb).
- **RenduWeb** (cljs, alias `:cljs-deps`) : PilotageEtAnimation, Canevas, Graphiques (module RenduWeb) ; à
  construire : DemonstrateurMonteCarlo (#47).
- **DemosEtTests**, **Devcards** : conteneurs de développement, hors jar.
- 27 interfaces : 11 api/spi du domaine réalisées sous leur nom (FaireTournerLaSimulation, OrdonnerLesEvenements,
  DefinirLArret, EnroberLesExecutions, FaireVivreLesEntites, PartagerLesRessources, FaireSuivreUneGamme,
  TirerLesGammes, MontrerLaSimulation, AleaEtLois, OperationsPossibles) ; 16 propres à l'architecture : interfaces
  vers l'extérieur, contrat d'annuaire ExecutionDUnEvenement, rendu, et éléments à construire.
- Systèmes externes : CodeDAssemblage (fournit les exécutions d'événements), AutoCore, AutoOpti, AutoWeb, ChartJs,
  Landing (futur).

## Ports non câblés et fournisseurs manquants

Aucun : chaque `requires` est câblé par un seul connecteur (vérifié par script). Les ports des éléments à construire
sont câblés, avec la mention « à construire » sur leur connecteur. Interfaces sans contrat lisible, déclarées vides
avec `// UNCLEAR` : FileDePriorite, VariablesTemporelles, MoteurDExecution, GrainesParAdresse, IndicateursEnLigne,
LancerLeDemonstrateur.

## Traçabilité domaine et exigences

- Composants avec `realizes module` : 16 sur 18. Les deux composants de test n'en ont pas. Les 11 modules du domaine
  sont tous réalisés. FacadeAlea réalise MoteurAEvenementsDiscrets, le module qui porte la spi AleaEtLois.
- `realizes interface` : 11 sur 11 résolus ; `import value type` : 25 sur 25 résolus dans `auto_sim.domain`.
- `satisfies` : 88 identifiants sur 96, tous présents dans `auto_sim.sysreq`. Non rattachés, faute d'élément qui les
  réalise : REQ-SIM-002 (validation, Q-11), REQ-ENT-006 (arrêt sur cycle de vie corrompu), REQ-RC-015/016/017/018
  (préemption avec reprise, stocks, saisie multiple : à construire dans RessourcesEtConsommateurs), REQ-RND-003
  (filtres de trace, #48), REQ-NFR-004 (règle d'audit, sans élément d'architecture).

## Table de correspondance avec stack-binding.yaml

`stack-binding.yaml` a été écrit avec d'autres noms que ceux du `.domain`. Ici, les composants suivent les modules
(consigne) et les interfaces suivent les api/spi du domaine :

| stack-binding.yaml | auto_sim.arch |
|---|---|
| composant MoteurDeSimulation (discrete-event, event-ordering, stopping-criteria, middleware) | 4 composants : MoteurAEvenementsDiscrets, OrdreDesEvenements, CriteresDArret, Middlewares |
| composant Ressources | RessourcesEtConsommateurs |
| composant ComposantsDInterface | conteneur ComposantsDInterface, composant ComposantsHiccup |
| composant RenduWeb | conteneur RenduWeb : PilotageEtAnimation, Canevas, Graphiques |
| composant AleaEtLois | composant FacadeAlea (à construire) + interface AleaEtLois |
| composant Demonstrateurs | DemonstrateurMonteCarlo (à construire) |
| interface OrdreDesEvenements / CriteresDArret / Middlewares | OrdonnerLesEvenements / DefinirLArret / EnroberLesExecutions (nom pris par le composant) |
| interface GestionDesEntites | FaireVivreLesEntites |
| interface GestionDesRessources + PolitiquesDeRessources | PartagerLesRessources (le domaine y range les politiques) |
| interface ExecuterLesGammes (route + routings) | FaireSuivreUneGamme (Production) + TirerLesGammes (Gammes) |
| interface AleaEtLois, qui inclut auto-opti.maths | AleaEtLois (proba-dist, prng) + MathsAutoOpti (ceil) |

## Contradictions relevées (aucun fichier source modifié)

1. **stack-binding.yaml ↔ domaine** : noms de composants et d'interfaces différents (voir la table). Il faut
   renommer les clés de `conventions.namespaces` et `conventions.interfaces`.
2. **Domaine ↔ code, dépendances** : `MoteurAEvenementsDiscrets depends on OrdreDesEvenements`, mais
   `discrete_event.cljc` ne requiert pas `event-ordering` : le trieur arrive par `::sim/sorter`, rangé par le client.
   De même, `Gammes depends on MoteurAEvenementsDiscrets (port aléa)`, mais `routings.cljc` ne requiert aucun
   namespace du moteur. Enfin, la spi `AleaEtLois` est rangée dans le module du moteur alors que le moteur ne tire
   aucun aléa : seuls Gammes, `ui/time_picker` (maths) et les démos appellent auto-opti.
3. **sysreq ↔ decisions** : REQ-UI-014 place le démonstrateur π « sur la landing, depuis un bundle externe », alors
   que D-34 le lance en phase 1 « par une commande dédiée sur un serveur de dev local ». L'architecture montre la
   cible landing, marquée à construire.
4. **sysreq ↔ domaine** : les `scoped-to` du `.sysreq` (Simulation, Ressources, Representation, NFR) ne
   correspondent ni au contexte `AutoSim` ni aux modules du domaine. Le point est déjà signalé dans
   `auto_sim.sysreq-gaps.report`.
5. **sysreq ↔ decisions** : REQ-NFR-002 est écrit comme une exigence, alors que Q-08 la donne pour une
   recommandation ouverte. Le `.sysreq` l'annonce comme « statut proposé ».
6. **Nouveau constat** : `canvas2.cljs` requiert `auto-web.local-storage` avec `:as-alias` et `:refer` à la fois.
   `:as-alias` ne charge pas le namespace : il faut vérifier que `get-ls` et `set-ls!` se résolvent (canvas2 n'est
   requis nulle part, Q-12).

> **Suite donnée (2026-12-16)** : 1 corrigé (`stack-binding.yaml` reprend les noms du `.domain` et de l'`.arch`) ; 2 corrigé pour les dépendances (`depends on` du moteur et des gammes), la place du port `AleaEtLois` est renvoyée à `decisions.md` Q-14 ; 3 corrigé (REQ-UI-014 suit D-34) ; 4 → Q-15 ; 5 laissé « proposé » jusqu'à l'arbitrage de Q-08 ; 6 → `audit-code.md` N-30.

## Observations d'architecture (non contraignantes)

- Le rendu web n'a aucun connecteur vers le noyau : il lit la base re-frame que l'application remplit. Le lien
  simulation → affichage reste à écrire, et le démonstrateur π (#47) en sera le premier cas.
- ComposantsDInterface est livré dans le jar mais dépend d'auto-web, déclaré seulement dans `:cljs-deps` : sur la
  JVM sans cet alias, `ui/speed.cljc` ne se charge pas (déduit, Q-13).
- Deux représentations des gammes (Production, Gammes) sans passerelle (S-12, Q-02) ; le port
  OperationsPossibles (#16) est la passerelle prévue.
- Les uuid temporels (auto-core) rendent les identifiants d'entités et de consommations non reproductibles :
  écart à REQ-NFR-001 et REQ-NFR-007 (déduit).
- Les Middlewares ne sont branchés nulle part (DD-02, S-07).
- Devcards, seul hôte du rendu, ne compile plus (#18). Chart.js est chargé depuis un CDN par sa page, sans version.

## Marqueurs UNCLEAR restants (8)

- Contrat absent ou non relu (6) : FileDePriorite, VariablesTemporelles, MoteurDExecution, GrainesParAdresse,
  IndicateursEnLigne, LancerLeDemonstrateur.
- Signature des middlewares (1) : S-07.
- Chargement d'auto-web.local-storage dans canvas2 (1) : contradiction 6.

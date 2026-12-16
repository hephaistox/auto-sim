# Gammes — extrait d'auto-opti (à reprendre côté simulation)

> **Note du 2026-12-16** : dans le nouveau moteur, le test est sous `test/unit/cljc/auto_opti/routings_test.cljc`. Les gammes y coexistent avec `auto-sim.production.route` : voir `decisions.md` (Q-02) et `audit-code.md` (N-17, N-20, N-21).

Les gammes (concept industriel : suites ordonnées d'opérations sur des machines, avec durées
constantes ou aléatoires) ont été **sorties d'auto-opti** le 2026-12-11 : elles relèvent du même
niveau que les factories de scénarios, hors du périmètre générique d'auto-opti. Elles sont déposées
ici, côté simulation (auto-sim), pour y être reprises.

Origine : auto-opti, branche `specy` (FEAT-009, module domaine Gammes, exigences REQ-GAM).
Le code est déposé ici avec les specs : `src/cljc/auto_opti/routings.cljc` et son test
`test/cljc/auto_opti/routings_test.cljc` (namespace `auto-opti.routings` conservé tel quel ; il dépend
encore de `auto-opti.proba-dist` — à réintégrer/renommer lors de l'intégration dans auto-sim).

---

## Modèle de domaine (extrait du .domain d'auto-opti)

```
    module Gammes :: "Gammes génériques : suites ordonnées d'opérations sur des machines [auto-opti.routings]" {
      depends on { Alea }

      // source: src/cljc/auto_opti/routings.cljc
      value OperationDeGamme :: "Une étape d'une gamme : une machine et une durée opératoire" {
        fields {
          machine : string required :: "[:m]"
          dureeOperatoire : ValeurAleatoire required :: "Entier ou paramètres d'une loi [:pt]"
        }
      }

      // source: src/cljc/auto_opti/routings.cljc
      value Gamme :: "Suite ordonnée d'opérations, tirée avec une probabilité [route]" {
        fields {
          identifiant : string required :: "[route-id]"
          probabilite : decimal default("1") :: "Poids de la gamme dans le tirage [:probability]"
          operations : list<OperationDeGamme> required ordered
        }
      }

      // source: src/cljc/auto_opti/routings.cljc
      value ModeleDeGammes :: "Les gammes d'un modèle, par identifiant [::opti/routes]" {
        fields {
          gammes : map<string, Gamme> required
          loiDesGammes : LoiDeProbabilite optional :: "Loi catégorielle des gammes, posée au démarrage [::opti/route-dstb]"
        }
        operations {
          machines() : list<string> :: "Machines distinctes de toutes les gammes, triées" {
            safe
          }
          demarrer(generateur: GenerateurPseudoAleatoire) : ModeleDeGammes :: "Transforme les durées en lois et pose la loi catégorielle des gammes, toutes sur le générateur [start]" {
            safe
            // NOTE: les lois sont construites par AnnuaireDesLois (module Alea).
          }
          tirerGamme() : string :: "Identifiant d'une gamme tirée selon les probabilités [pick-route-id]" {
            unsafe
            precondition demarre :: "Le modèle a été démarré" {
              loiDesGammes is defined
            } rejects "Tirage impossible : le modèle de gammes n'a pas été démarré"
          }
        }
      }

    } // module Gammes
```

## Fonctionnalité produit (extrait du .prd d'auto-opti — FEAT-009)

```
  feature FEAT-009 "Gammes" {
    summary "Décrire des gammes génériques (suites d'opérations sur des machines, durées constantes ou aléatoires), les
             démarrer avec un générateur et tirer la gamme d'un nouveau produit"
    persona "Développeur d'une bibliothèque Automaton"
    value-proposition "Un modèle de flux prêt pour la simulation comme pour l'optimisation, sans lien avec une famille de problèmes"
    priority should
    status delivered
    addresses "Modéliser l'aléa et le temps d'une simulation"
    advances "Chaîne d'optimisation de bout en bout"
    stories {
      US-021 "En tant que développeur, je veux décrire et démarrer un modèle de gammes,
              afin de faire circuler des produits dans une simulation." {
        acceptance-criteria {
          AC-021-01 "Un modèle de gammes associe des identifiants de gamme à des suites d'opérations (machine, durée), sans référence à une famille de problèmes"
          AC-021-02 "Les machines d'un modèle se listent, triées et sans doublon"
          AC-021-03 "Démarrer un modèle construit, pour chaque durée, une loi (constante ou aléatoire) et une loi de choix de gamme selon la probabilité de chaque gamme — sans générateur"
          AC-021-04 "La gamme d'un nouveau produit et l'évaluation d'un temps de process (tirage d'une durée) prennent un générateur fourni au moment du tirage ; un modèle entièrement déterministe (durées constantes, choix déterministe) se tire sans générateur ni graine"
        }
      }
      US-022 "À construire (#25) — En tant que développeur, je veux que la forme d'une gamme soit documentée et vérifiée." {
        acceptance-criteria {
          AC-022-01 "Gamme, opération et probabilité d'une gamme sont décrites par un schéma Malli documenté et testé"
        }
      }
    }
  }
```

## Exigences système (extrait du .sysreq d'auto-opti — REQ-GAM)

```
requirements "Gammes" scoped-to Gammes {
  prd-source "auto_opti.prd"

  REQ-GAM-001 "Gammes génériques" : ubiquitous
    source "Constraint: Gammes génériques ; AC-021-01 ; src/cljc/auto_opti/routings.cljc ; issue #25 ; décision du mainteneur"
    :: "Les gammes servent en simulation comme en optimisation, quelle que soit la famille de problèmes"
    "auto-opti doit décrire un modèle de gammes comme une map d'identifiants de gamme vers une suite ordonnée
     d'opérations, chacune avec une machine et une durée constante ou aléatoire, sans lien avec une famille de
     problèmes particulière."
    priority must

  REQ-GAM-002 "Machines d'un modèle" : event-driven
    source "AC-021-02 ; src/cljc/auto_opti/routings.cljc:machines ; test: test/cljc/auto_opti/routings_test.cljc:machines-test"
    :: "Connaître les ressources d'un modèle"
    "Quand un utilisateur demande les machines d'un modèle de gammes, auto-opti doit rendre la liste triée et sans
     doublon des machines de toutes ses opérations, vide si le modèle n'a pas de gamme."
    priority must

  REQ-GAM-003 "Durées tirées" : event-driven
    depends-on REQ-LOI-004
    source "AC-021-03 ; src/cljc/auto_opti/routings.cljc:start ; test: test/cljc/auto_opti/routings_test.cljc:start-test"
    :: "Une durée est constante ou suit une loi, au choix du modèle"
    "Quand un modèle de gammes est démarré avec un générateur, auto-opti doit transformer la durée de chaque opération
     en loi, une durée numérique restant constante, et ajouter à chaque gamme son identifiant."
    priority must

  REQ-GAM-004 "Loi de choix d'une gamme" : event-driven
    depends-on REQ-LOI-017
    source "AC-021-03 ; src/cljc/auto_opti/routings.cljc:start ; test: test/cljc/auto_opti/routings_test.cljc:start-test"
    :: "Les produits suivent leurs gammes dans des proportions données"
    "Quand un modèle de gammes est démarré avec un générateur, auto-opti doit lui ajouter une loi catégorielle de choix
     de gamme, tirée avec ce générateur, de poids la probabilité de chaque gamme, 1 par défaut."
    priority must

  REQ-GAM-005 "Tirage d'une gamme" : event-driven
    depends-on REQ-GAM-004
    source "AC-021-04 ; src/cljc/auto_opti/routings.cljc:pick-route-id ; test: test/cljc/auto_opti/routings_test.cljc"
    :: "Choisir la gamme d'un nouveau produit"
    "Quand un utilisateur tire une gamme d'un modèle démarré, auto-opti doit rendre l'identifiant d'une gamme selon la
     loi de choix du modèle."
    priority must

  REQ-GAM-006 "Schéma des gammes" : ubiquitous
    depends-on REQ-GAM-001
    source "AC-022-01 ; issue #25"
    :: "À construire (issue #25) : documenter et vérifier la forme des gammes"
    "auto-opti doit décrire par un schéma Malli documenté et testé la gamme, l'opération et la probabilité d'une gamme."
    priority should
}
```

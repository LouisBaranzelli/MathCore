# MathCore

Bibliothèque Java de mathématiques et statistiques, construite au fil de la lecture d'*All of Statistics* (Wasserman), destinée à servir de socle à des algorithmes de finance quantitative.

## Modules Maven (Java 21, groupId `org.quant`)

| Module | Package | Rôle |
|---|---|---|
| `quant-math` | `org.math` | Cœur mathématique : vecteurs, matrices, fonctions, optimiseurs, aléatoire, graphes |
| `quant-series` | `org.series` | Séries temporelles, grilles temporelles, imputation (dépend de `quant-math`) |
| `quant-statistics` | `org.statistics` | Distributions, inférence fréquentiste et bayésienne, multivarié (dépend de `quant-math`, `quant-series`) |
| `quant-fin` | `org.fin` | Applications finance : instruments, bougies, indicateurs (dépend de `quant-statistics`) |
| `quant-data` | `org.data` | Chargement et sauvegarde des données (Yahoo Finance, CSV) |
| `common` | `org.common` | Utilitaires transverses (CSV, URL, fichiers) |
| `quant-app` | | Point d'entrée applicatif |

Règle d'architecture : la théorie (`quant-math`, `quant-statistics`) ne dépend jamais de la finance (`quant-fin`, `quant-data`).

## Commandes

- Build complet : `mvn clean install`
- Tests d'un module : `mvn test -pl quant-statistics -am`
- Une classe de test : `mvn test -pl quant-statistics -am -Dtest=WaldTestTest -Dsurefire.failIfNoSpecifiedTests=false`

## Conventions

- Dépendances communes (JUnit 5, Lombok, SLF4J, Log4j2) déclarées dans le `pom.xml` parent.
- Documentation et Javadoc en français, frugales. Messages de log en anglais.
- Injection de dépendances (IoC) seulement quand elle apporte quelque chose (stratégies interchangeables, tests).
- Messages de commit : `[SUJET] type(portée) : description` en français, par exemple `[HISTOGRAM] feat(implémentation)`.
- Tâches à venir : `quant-fin/toImplement`.

## Règles de travail

- Ne jamais faire `git commit` ni `git push`. Proposer les changements sous forme de diff, c'est Louis qui valide et commit.
- Si une formule, une convention mathématique ou une spécification est ambiguë, poser la question avant de coder.
- Ne proposer d'implémenter que les concepts du livre qui servent de fondation universelle ou qui ont une application directe en finance.

## Détails

@docs/claude/context.md
@docs/claude/logging.md
@docs/claude/testing.md
    
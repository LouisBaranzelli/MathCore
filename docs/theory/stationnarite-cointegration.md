# Stationnarité, test ADF et cointégration

Notes de référence pour le pairs trading. Code : `quant-statistics`, package `org.statistics.frequentist.hypothesis.unitroot`.

## 1. Pourquoi

Le pairs trading parie que l'écart entre deux actifs revient vers un niveau d'équilibre. Il faut donc prouver que cet écart est **stationnaire**. La corrélation ne suffit pas :

- **Corrélation ≠ cointégration.** La corrélation porte sur les *rendements* au jour le jour. Deux actifs corrélés à 0,93 peuvent voir leur spread dériver sans jamais revenir.
- **Un σ glissant stable ne prouve rien.** Sur une fenêtre fixe, la variance d'une marche aléatoire est en moyenne constante : une paire non tradable aurait l'air « stable ». Ce contrôle reste utile en complément, pour vérifier que le z-score garde la même échelle, mais pas pour valider la paire.

La corrélation peut servir de préfiltre peu coûteux. C'est le test ADF qui valide.

## 2. AR(1) et stationnarité

    s(t) = φ·s(t−1) + ε(t)

| φ | Comportement |
|---|---|
| φ = 1 | marche aléatoire : les chocs s'accumulent, la série ne revient pas |
| 0 < φ < 1 | stationnaire : retour progressif vers la moyenne |
| φ < 0 | stationnaire mais oscillante, suspecte pour un spread |
| φ > 1 | explosive (bulle) |

Demi-vie : `HL = ln(0,5) / ln(φ)`, en nombre de pas. Par exemple, φ = 0,95 donne HL ≈ 13,5.

## 3. Le test ADF

En soustrayant s(t−1) des deux côtés, avec γ = φ − 1 :

    Δs(t) = [c] + [δ·t] + γ·s(t−1) + Σ θi·Δs(t−i) + ε(t)

- **H0** : γ = 0 (racine unitaire). **H1** : γ < 0 (stationnaire). Le test est unilatéral à gauche.
- **Intuition** : on régresse la variation sur le niveau. Une pente négative traduit une force de rappel.
- **Statistique** : `τ = γ̂ / se(γ̂)`, issue d'une simple OLS (`MultipleLinearLeastSquaresEstimator`). On ne teste pas φ̂ / se(φ̂), qui répond à « φ = 0 ? ».
- **« Augmenté »** : les retards Δs(t−i) absorbent l'autocorrélation (l'inertie). Sans eux, se(γ̂) est faux.
- **Dimensions** : k = (0, 1 ou 2 colonnes déterministes) + 1 + p colonnes, et n = T − 1 − p lignes.
- **L'ADF généralise l'AR(1)** : avec p = 0 et sans constante, c'est exactement l'AR(1). Avec p retards, c'est un AR(p+1) réécrit.

### Termes déterministes

On les choisit selon ce vers quoi la série **doit** revenir pour que le résultat soit utile, pas d'après l'allure des données :

| Retour vers | Terme | Équilibre (Δs = 0) | Seuil à 5 % (N = 1) |
|---|---|---|---|
| 0 | `NONE` | s* = 0 | −1,94 |
| un niveau fixe | `CONSTANT` | s* = −c/γ | −2,86 |
| une droite | `CONSTANT_AND_TREND` | s* = −(c + δ·t)/γ | −3,41 |

Pour le pairs trading : `CONSTANT`. Un spread qui suit une tendance signifie que les deux actifs divergent.

### Distribution sous H0

Sous H0, τ ne suit ni une Student ni une loi normale. Sa loi (Dickey-Fuller) est décalée vers la gauche et n'a pas de forme fermée. `MacKinnonDistribution` fournit :

- la p-value (MacKinnon 1994, asymptotique) : `Φ(γ0 + γ1·τ + γ2·τ² [+ γ3·τ³])` ;
- les valeurs critiques (MacKinnon 2010) : `β∞ + β1/T + β2/T² + β3/T³`.

Les coefficients viennent de statsmodels (`tsa/adfvalues.py`).

### Hypothèses et limites

- Dynamique linéaire, bruit blanc après les retards, pas de rupture structurelle dans la fenêtre.
- **Puissance faible** : avec φ = 0,98 sur 250 points, le test échoue souvent à rejeter H0. Ne pas rejeter ne prouve pas la racine unitaire.
- Une rupture de niveau fait passer une série stationnaire pour une marche aléatoire.
- Stationnaire ne veut pas dire tradable : il faut aussi une demi-vie courte et un σ qui couvre les coûts.

## 4. Cointégration (Engle-Granger)

x et y sont des marches aléatoires. Ils sont **cointégrés** s'il existe β tel que `y − α − β·x` soit stationnaire. Image : un maître et son chien en laisse, chacun erre mais leur distance reste bornée.

La formule du spread se calcule pour **n'importe quelle** paire. La cointégration est une **propriété** du résultat, que le test vérifie.

1. OLS de y sur x, qui donne α et β (β = Cov(x, y) / Var(x), α = ȳ − β·x̄).
2. Spread = résidus `y − α − β·x`, de moyenne nulle par construction (`HedgeSpread`).
3. ADF sur les résidus **sans constante** (ils sont déjà centrés), mais avec la loi `MacKinnonDistribution(CONSTANT, 2)` : la constante est celle de la régression de cointégration, et β est estimé pour rendre le résidu le plus stationnaire possible, d'où un seuil plus sévère (−3,34 au lieu de −2,86). Les termes de la régression ADF et ceux de la loi sont donc différents : `AugmentedDickeyFullerTest` accepte une `MacKinnonDistribution` séparée pour ce cas.
4. Demi-vie via γ̂, à comparer à l'horizon de détention.

Points d'attention :

- Le sens de la régression compte : y sur x ne donne pas le même β que x sur y.
- Pour un spread **déjà calibré** (α et β figés), β n'est plus estimé sur les données testées : on prend N = 1.
- Le spread est en **prix bruts** : sa variation est exactement le P&L de la position « long 1 y / short β x ».

## 5. Choisir le nombre de retards : AIC et BIC

Ajouter une colonne ne fait jamais monter la SSR (somme des carrés des résidus). Choisir le plus petit SSR reviendrait donc à prendre toujours le maximum de retards. On pénalise la complexité (Wasserman, ch. 13) :

    critère = −2·ln L + pénalité·k

- ln L : log-vraisemblance maximale. Pour une régression gaussienne, −2·ln L = n·ln(SSR/n) + constante.
- k : nombre de paramètres estimés ; n : nombre de lignes.
- **AIC** : pénalité 2 par paramètre. Vise la meilleure prédiction et prend un peu plus de retards.
- **BIC** : pénalité ln(n) par paramètre. Plus parcimonieux, il retrouve le vrai p quand n grandit.

On garde le modèle de critère minimal. Seules les différences comptent, et uniquement à n égal. La procédure (identique à statsmodels `adfuller(autolag=...)`) :

1. `p_max = ⌈12·(T/100)^¼⌉` (règle de Schwert, arrondi supérieur), réduit si besoin pour garder au moins un degré de liberté.
2. Régressions p = 0..p_max sur les **mêmes** n = T − 1 − p_max dernières lignes.
3. p retenu = critère minimal (le plus petit en cas d'égalité).
4. Ré-estimation avec ce p sur tout l'échantillon disponible (T − 1 − p lignes) : c'est ce τ qui est testé.

En Engle-Granger, T est la longueur des résidus.

Le critère n'est pas un détail. Sur une série de test (T = 80, vrais retards 2), l'AIC garde 2 retards (p-value 0,26) et le BIC 1 (p-value 0,013) : la conclusion à 5 % s'inverse. D'où un critère toujours explicite dans l'API.

Limite : les p-values de MacKinnon supposent p fixé à l'avance. Choisir p sur les données ajoute un léger biais de pré-test, admis en pratique.

Exemple simulé (vrai p = 1, T = 250) : le BIC choisit p = 1 et l'AIC p = 4. Avec p = 0, τ = −2,91 rejetterait à tort une marche aléatoire.

## 6. Correspondance avec le code

| Concept | Classe |
|---|---|
| Termes déterministes | `DeterministicTerms` |
| Loi de τ sous H0 | `MacKinnonDistribution(terms, seriesCount)` |
| Test ADF à p fixé | `AugmentedDickeyFullerTest.test(series, terms, lags, seriesCount)` |
| Test ADF à p choisi | `AugmentedDickeyFullerTest.test(series, terms, criterion, seriesCount)`, borne `maxLag(T, terms)` |
| Résultat (τ, p-value, γ̂, demi-vie) | `AdfResult` |
| Cointégration d'une paire | `EngleGrangerTest.test(y, x, lags)` ou `test(y, x, criterion)` |
| α, β, σ, spread, ADF des résidus | `EngleGrangerResult` |
| AIC, BIC | `InformationCriterion` (`org.statistics.frequentist.modelselection`) |
| SSR et ln L d'une régression | `MultipleLinearRegressionResult.sumOfSquaredResiduals()`, `logLikelihood()` |
| Formule du spread | `HedgeSpread` (`quant-fin`) |

Le package s'appelle `unitroot` (« racine unitaire ») : φ = 1 annule le polynôme caractéristique 1 − φ·z en z = 1. Tous ces tests ont pour H0 « il y a une racine unitaire ».

À venir : `PairTradingCalibrator` (qui renvoie un `Optional` vide quand la paire n'est pas cointégrée, sans exception).

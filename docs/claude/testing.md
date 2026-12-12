# Tests

JUnit 5. Tests unitaires propres, lisibles, déterministes et rapides.

## Règles

1. **`@DisplayName` en français** sur chaque `@Test` et `@ParameterizedTest`, et sur la classe si pertinent, résumant le comportement vérifié.
2. **Commentaires en français**, courts, sur la classe et les méthodes : intention, comportement vérifié, cas limites.
3. **Structure** : `@BeforeEach` pour l'initialisation, Arrange / Act / Assert, un seul comportement principal par méthode.
4. **Couverture** : cas nominaux, cas limites (bornes, null, chaînes vides ou blanches, valeurs négatives ou nulles), exceptions attendues avec `assertThrows`.
5. **Paramétrage** : `@ParameterizedTest` (`@CsvSource`, `@ValueSource`, `@NullSource`) quand plusieurs entrées testent la même règle.
6. **Doutes** : signaler en commentaire les zones mal couvertes, ambiguës ou non spécifiées (arrondi, précision, overflow, concurrence, état interne, effets de bord).
7. **Tests exploratoires** : ne pas hésiter à ajouter un test qui expose un bug potentiel ou une ambiguïté, même s'il risque d'échouer, annoté `@Disabled("À vérifier : ...")` avec la raison.
8. **Fiabilité** : pas de mocks sur des objets simples ou des calculs purs, aucune logique conditionnelle (`if`, boucles) dans les tests.

## Assertions

- `assertTrue` est la convention du projet pour les conditions booléennes ; `assertEquals(expected, actual, delta)` pour comparer des doubles avec une tolérance explicite.

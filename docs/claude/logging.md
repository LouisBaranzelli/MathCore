# Logs

API SLF4J (backend Log4j2, configuré dans `log4j2.xml`). Ajouter des logs selon le besoin réel.

## Déclaration

```java
private static final Logger log = LoggerFactory.getLogger(MyClass.class);
private static final String LOG_TAG = "[MY CLASS]";
```

`LOG_TAG` : mots en majuscules entre crochets, un tag par classe pour regrouper ses logs.

## Format des messages

- En anglais, sur une seule ligne. Exception : un bilan de fin de run peut tenir en un seul message de plusieurs lignes, une par thème.
- Toujours `"{} camelCaseEvent key={} key={}"` avec `LOG_TAG` en premier argument.
- Pas de `if (log.isDebugEnabled())` autour d'arguments simples.

```java
log.trace("{} computeStart size={} alpha={}", LOG_TAG, sample.size(), alpha);
log.debug("{} computeCompleted result={}", LOG_TAG, result);
```

## Niveaux

| Niveau | Usage |
|---|---|
| `trace` | Entrée de méthode, avec ses arguments |
| `debug` | Sortie de méthode, validation d'arguments, état intermédiaire de diagnostic |
| `info` | Étape métier ou calcul clé terminé |
| `warn` | Situation anormale mais récupérable (approximation, convergence lente, donnée imputée) |
| `error` | Rejet d'un argument invalide ou nul, levée d'exception |

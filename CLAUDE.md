# Projet : Le dîner des philosophes en microservices

Projet de Master Informatique. Le sujet complet est dans `docs/sujet.pdf`.
L'étudiant doit pouvoir **comprendre, expliquer et défendre** chaque ligne (section 8.2 du sujet).

## Règles de travail pour l'agent

- Avant de coder une étape, propose un **plan court** et attends la validation.
- Petites modifications, une fonctionnalité à la fois. Explique brièvement chaque choix non évident.
- Toute fonctionnalité arrive **avec ses tests** (JUnit 5 + Mockito ; Spring Boot Test pour l'intégration).
- Lance `mvn -q test` après chaque modification et corrige jusqu'à ce que tout passe.
- Ne pas implémenter une partie du sujet qui n'a pas été demandée (on suit l'ordre : 1 → 2 → 3.1 → 3.2 → 3.3 → 3.4 → 4 → 5 → 6).
- Commentaires et noms de domaine en français (Philosophe, Fourchette, Moniteur) acceptés ; code technique en anglais.
- Toujours travailler sur une branche dédiée, jamais sur main.

## Stack

- Java 17, Maven multi-modules, **Spring Boot 4.1.1** (Spring Framework 7), même version que les TP.
  Attention aux différences avec Spring Boot 3 : starters `spring-boot-starter-webmvc` /
  `spring-boot-starter-webmvc-test`, Jackson 3 (package `tools.jackson`), `@MockitoBean` au lieu de `@MockBean`.
- Le squelette multi-modules est écrit à la main (pom parent avec `spring-boot-starter-parent`
  + un `pom.xml` par module), pas généré par Spring Initializr.
- Communication HTTP via `RestClient` (ou `RestTemplate`, vu en TP).
- Résilience : à partir de la partie 3.3 seulement. Vérifier alors la compatibilité de Resilience4j
  avec Spring Boot 4 ; sinon utiliser la résilience intégrée de Spring Framework 7 (`@Retryable`, `@ConcurrencyLimit`).
- Docker + docker-compose dès la partie 1 ; Kafka, Kubernetes, CI seulement en partie 6.

## Structure

```
philosophes/
├── pom.xml                  # parent
├── common/                  # DTO partagés (Event, EventType), LamportClock
├── philosopher-service/     # un philosophe = une instance (id passé en config)
├── monitor-service/         # reçoit les événements, tableau de bord
├── supervisor-service/      # partie 2 et 3.1/3.2 uniquement
├── docker-compose.yml       # N philosophes + moniteur
└── docs/                    # sujet, spécifications par partie, notes pour le rapport
```

## Principes d'architecture

- La boucle du philosophe (Penser → Faim → Manger → Penser) est écrite **une seule fois**.
  L'acquisition/libération des fourchettes passe par une interface `ForkStrategy`
  (`acquire()`, `release()`), avec une implémentation par partie du sujet,
  sélectionnée par **profil Spring** (`spoiled`, `naive-supervisor`, `lock-supervisor`, `token`, `zookeeper`).
- Chaque événement envoyé au moniteur porte : `philosopherId`, `type` (HUNGRY, EATING, DONE…),
  `lamport` (horloge logique locale), `wallClock`.
- Horloge de Lamport : incrément à chaque événement local ; à la réception d'un message,
  `clock = max(clock, recu) + 1`. Classe thread-safe dans `common`.
- Configuration par variables d'environnement : `PHILOSOPHER_ID`, `PHILOSOPHER_COUNT`, `MONITOR_URL`,
  durées min/max de réflexion et de repas.

## Commandes

- Build + tests : `mvn -q verify`
- Lancer : `docker compose up --build`
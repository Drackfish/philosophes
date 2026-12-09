# Philosophes

Le dîner des philosophes en microservices Spring Boot. Chaque philosophe tourne dans son propre service. La gestion des fourchettes change selon la partie du sujet (`docs/sujet.pdf`).

## Modules

| Module | Port | Rôle |
|---|---|---|
| `common` | - | Classes partagées : `Event`, `EventType`, `LamportClock` |
| `monitor-service` | 8080 | Reçoit les événements des philosophes, les trie par horloge de Lamport, affiche le tableau de bord |
| `supervisor-service` | 8082 | Superviseur des fourchettes (parties 2, 3.1 et 3.2) |
| `philosopher-service` | 8081 | Boucle du philosophe et stratégies d'accès aux fourchettes |

## Prérequis

- Java 17
- Docker et Docker Compose

Maven n'a pas besoin d'être installé, le projet contient le wrapper `mvnw`.

## Lancer le projet

```bash
docker compose up --build
```

Cette commande démarre le moniteur, le superviseur et 5 philosophes, avec la partie 3.3 par défaut.

Tableau de bord : http://localhost:8080

### Choisir la partie

La partie se choisit avec la variable `PHILOSOPHER_PROFILE` (profil Spring). Pour les parties 2 et 3.1, `FORKS_LOCKING=false` désactive les verrous du superviseur.

| Partie | Fourchettes | Commande |
|---|---|---|
| 1 | Philosophes "gâtés" | `PHILOSOPHER_PROFILE=spoiled docker compose up --build` |
| 2 | Superviseur, une fourchette à la fois | `PHILOSOPHER_PROFILE=naive-supervisor FORKS_LOCKING=false docker compose up --build` |
| 3.1 | Superviseur, par paire, sans verrou | `PHILOSOPHER_PROFILE=pair-supervisor FORKS_LOCKING=false docker compose up --build` |
| 3.2 | Superviseur, par paire, avec verrou | `PHILOSOPHER_PROFILE=pair-supervisor docker compose up --build` |
| 3.3 | Un jeton par fourchette (Suzuki-Kasami) | `docker compose up --build` |
| 3.4 | Verrous ZooKeeper (Curator) | `docker compose -f docker-compose.yml -f docker-compose.zookeeper.yml up --build` |

Sous Windows (PowerShell), on définit la variable avant :

```powershell
$env:PHILOSOPHER_PROFILE="pair-supervisor"; docker compose up --build
```

On peut aussi mettre les variables dans un fichier `.env` à la racine.

### Autres variables

| Variable | Défaut | Effet |
|---|---|---|
| `THINK_MIN_MS`, `THINK_MAX_MS` | 1000, 3000 | Durée de réflexion |
| `EAT_MIN_MS`, `EAT_MAX_MS` | 1000, 3000 | Durée du repas |
| `PAUSE_BETWEEN_FORKS_MS` | 0 | Partie 2 : pause entre les deux fourchettes. Au-dessus de 0, l'interblocage arrive vite |
| `FORKS_CHECK_TO_WRITE_DELAY_MS` | 0 | Superviseur : rend la condition de course visible |
| `FORK_RETRY_MS` | 100 | Attente avant de redemander au superviseur |
| `ZK_PAIR_RULE` | `least-requested` | Partie 3.4 : `neighbour` pour avoir les mêmes paires qu'en 3.3 |

## Endpoints

Moniteur (8080) :

- `GET /` : tableau de bord
- `POST /events` : réception d'un événement
- `GET /events` : historique trié par Lamport
- `GET /philosophers` : état courant de chaque philosophe
- `GET /stats/waits` : temps d'attente

Superviseur (8082) :

- `GET /forks/{id}` : qui tient la fourchette
- `POST /forks/{id}/acquire`, `POST /forks/{id}/release`
- `POST /pairs/{philosopherId}/acquire`, `POST /pairs/{philosopherId}/release`

Philosophe (8081, réseau Docker seulement), profil `token` :

- `POST /token/requests` : demande d'un jeton
- `POST /token/tokens` : réception d'un jeton

ZooKeeper (partie 3.4) : port 2181, statistiques sur http://localhost:8083/commands/mntr

## Tests

Depuis la racine :

```bash
./mvnw test
```

Les rapports sont dans `target/surefire-reports/` de chaque module.

## Documents

- `docs/sujet.pdf` : le sujet
- `docs/partie4-analyse.md` : analyse de la partie 4 (équité, panne, jeton perdu)

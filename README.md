# E-Bank — Système bancaire distribué

**Travail complémentaire : parcours sécurisé de demande de crédit**  
Encadré par **Pr. Mohamed YOUSSFI** · Projet académique sur données fictives

E-Bank est une application bancaire basée sur une architecture microservices. Cette version complète le projet initial avec un parcours de demande de crédit accessible depuis **Angular et Telegram**, une authentification **Keycloak**, des échanges d'événements **Apache Kafka** et des notifications de décision. L'extension retenue est le suivi des demandes depuis Telegram grâce à la commande `/status`.

## Sommaire

- [Fonctionnalités](#fonctionnalités)
- [Architecture](#architecture)
- [Structure du projet](#structure-du-projet)
- [Technologies](#technologies)
- [Lancement](#lancement)
- [Démonstration et captures d'écran](#démonstration-et-captures-décran)
- [API et sécurité](#api-et-sécurité)
- [Kafka et notifications](#kafka-et-notifications)
- [Tests et validation](#tests-et-validation)

## Fonctionnalités

| Espace client | Espace conseiller |
|---|---|
| Authentification Keycloak | Gestion des clients et comptes bancaires |
| Vue d'ensemble et indicateurs personnels | Consultation de toutes les demandes de crédit |
| Saisie, récapitulatif et confirmation d'un crédit | Acceptation ou refus avec motif obligatoire |
| Historique, recherche et filtrage par statut | Tableau de bord : en attente, acceptées, refusées et délai moyen |
| Association et dissociation du compte Telegram | Filtrage par période de dépôt |
| Consultation des décisions et notifications | Création d'une identité Keycloak avec le rôle CLIENT |
| Nouvelle demande Telegram et suivi via `/status` | Assistant IA Gemini connecté aux outils MCP (optionnel) |

Les deux parcours de dépôt utilisent le **même microservice de crédit**. Une demande confirmée reçoit une référence unique et le statut `PENDING` (*En attente*). Une décision est définitive : elle conserve le statut, le motif et la date de traitement.

## Architecture

![Architecture E-Bank : Angular, Telegram, Keycloak, MCP et Kafka](docs/architecture.svg)

Le [schéma Mermaid détaillé](docs/architecture.md) décrit les flux, y compris la création des accès client.

### Les deux parcours de crédit

1. **Angular** : connexion OIDC avec Keycloak → formulaire → récapitulatif → confirmation → API Gateway → Credit Service → PostgreSQL.
2. **Telegram** : association depuis une session Angular authentifiée → code à usage unique valable cinq minutes → commande `/credit` → montant et durée → confirmation explicite → appel MCP `createCreditRequest` → Credit Service → référence renvoyée au client.
3. **Décision** : conseiller authentifié → API Gateway → Credit Service. Le statut et le motif sont enregistrés dans la base de crédits.
4. **Notification** : après validation de la transaction, l'événement de décision est publié sur Kafka. Notification Service l'enregistre de manière idempotente, puis le client peut le consulter dans Angular.

Le bot Telegram utilise un automate de conversation Java, pas un modèle génératif pour confirmer un dépôt. Un brouillon interrompu ou annulé avant confirmation ne crée aucune demande en base.

### Rôle des composants

| Composant | Responsabilité | Port interne |
|---|---|---:|
| Angular / Nginx | Interface client et conseiller | 80 |
| Gateway Service | Routage, JWT, rôles et création des accès client | 9999 |
| Discovery Service (Eureka) | Découverte des services historiques | 8761 |
| Customer Service | Gestion des fiches des clients | 8056 |
| E-Bank Service | Comptes bancaires et soldes | 8057 |
| E-Bank Bot | Assistant IA Gemini / Spring AI / MCP (optionnel) | 8058 |
| Credit Service | Demandes, décisions, association Telegram et outbox | 8059 |
| Notification Service | Consommation Kafka et consultation des notifications | 8060 |
| Credit Telegram | Conversation Telegram et appels MCP | 8061 |
| Keycloak | Identités, rôles, OAuth 2.0 et OpenID Connect | 8080 |
| Apache Kafka | Transport des événements de crédit | 9092 |
| Credit DB / Notification DB | Deux bases PostgreSQL indépendantes | 5432 chacune |

Seuls les ports **4200, 8080, 8761 et 9999** sont publiés sur localhost. Les autres composants communiquent par le réseau Docker interne.

## Structure du projet

```text
Ebank-complement/
├── angular-front/                  # Frontend Angular 19
│   ├── src/app/
│   │   ├── core/                   # Authentification, modèles et accès API
│   │   ├── interceptors/           # Transmission du JWT et chargement
│   │   ├── pages/
│   │   │   ├── credits/            # Crédit, espace client et conseiller
│   │   │   ├── customers/          # Clients et création de leurs accès
│   │   │   ├── dashboard/          # Tableau de bord bancaire
│   │   │   ├── accounts/           # Comptes bancaires
│   │   │   └── bot/                # Assistant IA
│   │   └── app.routes.ts
│   ├── src/styles.css              # Design clair / sombre
│   ├── Dockerfile
│   └── nginx.conf
├── gatewayservice/                 # Spring Cloud Gateway + sécurité
├── discoveryservice/               # Eureka
├── customerservice/                # Gestion des clients
├── ebankservice/                   # Gestion des comptes bancaires
├── ebankbot/                       # Assistant Gemini, profil legacy-ai
├── creditservice/                  # Microservice de crédit
│   ├── src/main/java/.../
│   │   ├── CreditController.java   # REST : dépôt, suivi et décision
│   │   ├── CreditService.java      # Métier et transaction
│   │   ├── McpController.java      # Outils MCP sécurisés
│   │   ├── TelegramLinks.java      # Association d'identité
│   │   ├── OutboxPublisher.java    # Publication Kafka après commit
│   │   └── SecurityConfig.java
│   └── src/main/resources/
│       ├── application.properties
│       └── schema.sql
├── credittelegram/                 # Bot Telegram
│   ├── src/main/java/.../
│   │   ├── TelegramFlow.java
│   │   ├── TelegramPoller.java
│   │   └── McpClient.java
│   └── src/test/                   # Tests de la conversation
├── notificationservice/            # Consommateur Kafka + API notifications
├── keycloak/
│   └── ebank-realm.json            # Realm et comptes de démonstration
├── docs/
│   ├── architecture.svg           # Schéma statique
│   ├── architecture.md            # Schéma Mermaid
│   ├── scenarios.md               # Grille des tests
│   └── screenshots/               # Captures d'écran
├── scripts/
│   ├── setup-client-provisioning.ps1
│   ├── test-security.ps1
│   ├── test-credit-demo.ps1
│   ├── test-assistant.ps1
│   └── rebuild-assistant.ps1
├── docker-compose.yml              # Orchestration de tous les conteneurs
├── Dockerfile                      # Construction des microservices Java
├── .env.example                    # Configuration de démonstration
├── .gitignore
└── README.md
```

## Technologies

| Couche | Technologies |
|---|---|
| Frontend | Angular 19, TypeScript, Bootstrap, Bootstrap Icons, Nginx |
| Backend | Java 21, Spring Boot, Spring Web, Spring Data |
| Architecture distribuée | Spring Cloud Gateway, Eureka, REST |
| Sécurité | Keycloak 26, Spring Security, OAuth 2.0, OIDC, JWT, PKCE |
| Communication asynchrone | Apache Kafka 3.9.1, transactional outbox |
| Bases de données | PostgreSQL 16 pour crédit et notification ; H2 en mémoire pour les services historiques |
| Chatbots | Telegram Bot API, MCP JSON-RPC / Streamable HTTP, Spring AI / Gemini |
| Déploiement | Docker, Docker Compose, Maven, npm |

Les nouveaux microservices de crédit et de notification utilisent Spring Boot 3.5.8 ; les services historiques conservent leur version Spring Boot 4.0.8.

## Lancement

### 1. Prérequis

- Docker Desktop démarré avec Docker Compose v2.
- Git pour récupérer le dépôt.
- Connexion Internet au premier build pour les dépendances Maven/npm et les images Docker.
- Ports locaux 4200, 8080, 8761 et 9999 disponibles.
- Un bot Telegram obtenu auprès de `@BotFather` pour tester le deuxième canal.

### 2. Récupérer et configurer le projet

```powershell
git clone https://github.com/Agrigah/Projet---Syst-mes-Distribu-s.git
cd Projet---Syst-mes-Distribu-s
if (!(Test-Path .env)) { Copy-Item .env.example .env }
notepad .env
```

Adapter les variables suivantes dans `.env` :

| Variable | Utilisation |
|---|---|
| `TELEGRAM_BOT_TOKEN` | Token du bot Telegram de démonstration |
| `BOT_CLIENT_SECRET` | Secret du client technique Telegram Keycloak |
| `PROVISIONER_CLIENT_SECRET` | Secret du compte technique de création des accès |
| `POSTGRES_PASSWORD` | Mot de passe des bases PostgreSQL |
| `KEYCLOAK_ADMIN_PASSWORD` | Mot de passe de la console Keycloak |
| `GEMINI_API_KEY` | Clé Google AI Studio (seulement pour l'assistant optionnel) |
| `GEMINI_MODEL` | Modèle Gemini configuré pour l'assistant |

**Ne jamais versionner le fichier `.env` ni partager des jetons, secrets ou codes d'association.** Les valeurs de `.env.example` sont réservées à la démonstration locale ; remplacer les secrets avant toute exposition réseau.

### 3. Démarrer les conteneurs

```powershell
docker compose config --quiet
docker compose up -d --build
docker compose ps
```

Si le premier build est trop lourd, construire les images séquentiellement :

```powershell
docker compose --parallel 1 build
docker compose up -d
```

| Service accessible | Adresse |
|---|---|
| Application E-Bank | [http://localhost:4200](http://localhost:4200) |
| Keycloak | [http://localhost:8080/admin/](http://localhost:8080/admin/) |
| Eureka | [http://localhost:8761](http://localhost:8761) |
| API Gateway | [http://localhost:9999](http://localhost:9999) |

Utiliser `localhost` pour Angular afin de respecter l'URI de redirection OIDC.

### 4. Comptes de démonstration

| Identifiant | Mot de passe de démonstration | Rôle |
|---|---|---|
| `client1` | `Demo123!` | CLIENT |
| `client2` | `Demo123!` | CLIENT |
| `conseiller` | `Demo123!` | CONSEILLER |

Pour la console Keycloak, utiliser `admin` et le mot de passe défini dans `.env`. Le realm de l'application est **ebank**, distinct de **master**.

#### Activer la création des accès sur un realm déjà importé

Les nouveaux clients saisis dans Angular reçoivent un accès Keycloak avec le rôle CLIENT. Le conseiller peut aussi créer un accès à une fiche existante via **Clients → Créer un accès**.

Pour mettre à jour une installation dont le realm existe déjà :

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-client-provisioning.ps1
docker compose up -d --build --no-deps gatewayservice angular
```

Le compte technique `ebank-customer-provisioner` obtient un jeton `client_credentials` et les droits de gestion des utilisateurs du realm ebank. Le mot de passe initial n'est pas stocké dans Customer Service ; il est transmis uniquement à Keycloak. L'identité du crédit reste le sujet `sub` du JWT Keycloak.

#### Option : démarrer l'assistant IA Gemini

Après avoir configuré la clé obtenue dans Google AI Studio :

```powershell
docker compose --profile legacy-ai up -d --build ebankbot
docker compose logs --tail 50 ebankbot
```

L'assistant historique est indépendant du bot de demande de crédit. Il est réservé au conseiller ; aucune clé Gemini n'est nécessaire pour utiliser le parcours Telegram crédit.

### Arrêter et reconstruire

```powershell
# Arrêter sans supprimer les volumes
docker compose stop

# Redémarrer
docker compose up -d

# Recompiler uniquement l'interface
docker compose up -d --build --no-deps angular
```

Ne pas utiliser `docker compose down -v` pour une mise à jour : cette commande détruit les volumes persistants. Les services historiques Customer et E-Bank utilisent H2 en mémoire ; leurs données de démonstration sont réinitialisées à leur redémarrage.

## Démonstration et captures d'écran

### Parcours à présenter

1. Se connecter avec `client1` et ouvrir **Nouvelle demande**. Déposer par exemple 1 000 MAD sur 5 mois, récapituler et confirmer.
2. Dans la rubrique Telegram, générer un code d'association. Envoyer `/link CODE` dans la conversation privée avec le bot.
3. Dans Telegram, envoyer séparément :

```text
/credit
15000
12
CONFIRMER
```

4. Dans **Mes crédits**, vérifier les deux demandes et leurs canaux.
5. Se reconnecter avec `conseiller`, traiter la demande Telegram avec un motif et vérifier le tableau de bord.
6. Revenir en `client1`, consulter le statut et les notifications. Envoyer `/status` sur Telegram pour présenter l'extension.

### Résultats observés lors de la démonstration du 24/12/2026

Les captures de la démonstration partagées montrent les deux demandes distinctes rattachées au même client :

| Canal | Montant | Durée | Statut après décision |
|---|---:|---:|---|
| Angular | 1 000 MAD | 5 mois | En attente |
| Telegram | 15 000 MAD | 12 mois | Acceptée |

Le tableau de bord indiquait **1 demande en attente, 1 acceptée, 0 refusée** et un délai moyen de **0,0332 h** (environ 2 minutes). La commande Telegram `/status` a affiché les mêmes statuts.

### Captures du projet bancaire initial

Les images ci-dessous sont les captures réelles du socle E-Bank conservé dans le dépôt, avant la refonte de la palette et l'ajout des écrans de crédit. Elles illustrent les modules historiques, et non les tests de la nouvelle fonctionnalité.

#### Tableau de bord — mode clair

![Tableau de bord bancaire, données fictives](docs/screenshots/dashboard.png)

#### Tableau de bord — mode sombre

![Tableau de bord bancaire en mode sombre](docs/screenshots/dashboard-dark.png)

#### Gestion des comptes bancaires

![Liste des comptes bancaires de démonstration](docs/screenshots/comptes.png)

#### Assistant IA

![Interface de l'assistant bancaire connecté aux outils MCP](docs/screenshots/assistant-ia.png)

### Captures de la nouvelle version à joindre

Les captures crédit détaillées doivent être ajoutées au dossier `docs/screenshots/complement/` après suppression des informations sensibles (e-mails privés, autres conversations Telegram, codes d'association, jetons et mots de passe). Voir la [grille de démonstration complète](docs/scenarios.md). Les tests non illustrés ne sont pas considérés comme validés sur la seule base de ces images historiques.

## API et sécurité

Les API exposées à Angular passent par la Gateway. Les droits sont contrôlés côté serveur et non seulement masqués dans le menu de l'interface.

| Méthode | Endpoint | Rôle |
|---|---|---|
| POST | `/api/credits` | CLIENT |
| GET | `/api/credits` | CLIENT |
| GET | `/api/credits/{reference}` | CLIENT, propriétaire |
| POST | `/api/credits/telegram/code` | CLIENT |
| GET / DELETE | `/api/credits/telegram/link` | CLIENT |
| GET | `/api/credits/advisor/requests` | CONSEILLER |
| GET | `/api/credits/advisor/dashboard` | CONSEILLER |
| POST | `/api/credits/advisor/{reference}/decision` | CONSEILLER |
| GET | `/api/notifications` | CLIENT |
| POST | `/api/client-access` | CONSEILLER |
| POST | `/api/client-access/{customerId}` | CONSEILLER |
| POST | `/mcp` (réseau interne) | BOT |

Le dépôt REST reçoit `amount`, `duration`, `requestId` (UUID). Le montant doit être positif, avec au plus deux décimales, et la durée comprise entre 1 et 360 mois. Le client est rattaché au `sub` du JWT, et non à un identifiant fourni par le formulaire.

Les endpoints conseiller utilisent des dates de dépôt UTC (`from`, `to` inclus), et une décision reçoit `status` (`ACCEPTED` ou `REFUSED`) et `reason`. Une seconde décision renvoie HTTP 409.

### Outils MCP du parcours Telegram

| Outil | Fonction |
|---|---|
| `linkTelegram` | Associer l'identité Telegram au client authentifié |
| `createCreditRequest` | Enregistrer une demande confirmée |
| `getMyCreditRequests` | Consulter uniquement ses demandes (extension `/status`) |

MCP utilise Streamable HTTP et JSON-RPC 2.0 (`initialize`, `tools/list`, `tools/call`). Le bot obtient un jeton à travers `client_credentials` et le rôle BOT. Le code d'association est valable cinq minutes et à usage unique. Les brouillons Telegram expirent après quinze minutes ; une confirmation réessayée avec le même UUID ne produit pas de double dépôt.

## Kafka et notifications

| Topic | Événement | Clé |
|---|---|---|
| `credit.created` | Création d'une demande, provenant des deux canaux | Référence crédit |
| `credit.decided` | Acceptation ou refus motivé | Référence crédit |

Configuration locale : broker `kafka:9092`, trois partitions par topic, réplication 1, groupe consommateur `credit-notifications-v1`.

Le service de crédit écrit la demande et son événement dans une transaction PostgreSQL (table `credit_outbox`). L'ordonnanceur publie l'événement après le commit, attend l'acquittement Kafka, puis marque la ligne publiée. La clé Kafka est la référence du crédit ; chaque événement possède un UUID `eventId`.

Le consommateur Notification Service enregistre les décisions dans sa propre base avec une contrainte unique sur `event_id` et `ON CONFLICT(event_id) DO NOTHING`. Il peut reprendre la consommation après indisponibilité, et un rejeu du même événement ne crée pas une seconde notification.

### Contrôler Kafka et tester un rejeu

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --list
docker compose stop notificationservice
# Dans Angular conseiller : traiter une demande en attente avec un motif.
docker compose exec credit-db psql -U ebank -d credits -c "select reference,topic,event_id,published_at from credit_outbox order by created_at;"
docker compose start notificationservice
# Actualiser l'espace client après reprise de la consommation.
docker compose exec notification-db psql -U ebank -d notifications -c "select event_id,reference,status from notification;"
```

Rejouer exactement le même événement Kafka (même clé, même payload, même eventId) :

```powershell
$event = docker compose exec -T credit-db psql -U ebank -d credits -At -c "select reference || '|' || payload from credit_outbox where topic='credit.decided' order by created_at desc limit 1;"
$event | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic credit.decided --property parse.key=true --property 'key.separator=|'
docker compose exec notification-db psql -U ebank -d notifications -c "select event_id,count(*) from notification group by event_id;"
```

Résultat attendu : une seule notification par eventId. Ces commandes concernent uniquement la démonstration locale.

## Tests et validation

Exécuter [les scénarios à démontrer](docs/scenarios.md) sur des données fictives.

```powershell
# Après avoir déposé une demande depuis chacun des deux canaux :
powershell -ExecutionPolicy Bypass -File .\scripts\test-credit-demo.ps1

# Test de sécurité ciblé
powershell -ExecutionPolicy Bypass -File .\scripts\test-security.ps1
```

Le script de démonstration crée une demande fictive supplémentaire, vérifie les autorisations et le tableau de bord, arrête temporairement le consommateur, traite la demande, redémarre le consommateur et rejoue le même événement. Il préserve les deux demandes existantes. Le client de test `ebank-demo-cli` utilise le password grant uniquement pour la démonstration locale ; Angular utilise Authorization Code + PKCE.

| Scénario | Résultat attendu | État de preuve |
|---|---|---|
| Dépôt Angular et Telegram sous client1 | Deux références et deux canaux | Observé dans les captures partagées |
| Traitement de la demande Telegram | Statut accepté et compteur mis à jour | Observé dans les captures partagées |
| Extension `/status` | Statuts identiques à Angular | Observé dans les captures partagées |
| Client2 consulte la demande de client1 | HTTP 404 | À confirmer par le script |
| Client accède au dashboard ou prend une décision | HTTP 403 | À confirmer par le script |
| Filtre de dates et délai moyen | Statistiques cohérentes | À confirmer par le script |
| Telegram interrompu avant confirmation | Aucune demande supplémentaire | À vérifier manuellement |
| Notification après redémarrage | Une notification visible | À confirmer par le script |
| Rejeu du même eventId | Aucun doublon | À confirmer par le script |
| Création d'un accès client depuis Angular | Compte Keycloak CLIENT utilisable | Code préparé, test réel à effectuer |

### Limites de la démonstration

Ce projet est conçu pour l'apprentissage et le réseau local, pas pour un système bancaire de production. Les services historiques restent isolés sur le réseau Docker. La création d'un accès Keycloak et celle d'une fiche client utilisent une orchestration avec compensation ; la suppression historique d'une fiche ne révoque pas automatiquement son compte Keycloak. En production, il faudrait ajouter TLS, sécuriser Kafka, isoler davantage les services, gérer la rotation des secrets, rendre persistantes les données historiques et renforcer le cycle de vie des identités.

---

**E-Bank — Projet Systèmes distribués / Microservices**  
Travail complémentaire : Angular · Keycloak · Telegram · MCP · Kafka

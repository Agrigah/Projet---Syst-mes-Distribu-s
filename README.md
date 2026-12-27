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
- [Scripts de vérification](#scripts-de-vérification)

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

### Dialogue naturel sur Telegram

Le client peut parler en français sans utiliser les commandes :

- « Bonjour, je veux un crédit » : le bot demande le montant et la durée.
- « Bonjour, je veux un crédit de 15 000 DH sur 12 mois » : récapitulatif immédiat.
- « Quel est le statut de mes demandes ? » : suivi des demandes associées au compte.
- « Je confirme » : dépôt via MCP uniquement après le récapitulatif. Un simple « oui » ne suffit pas.
- « Annule ma demande » : abandon du brouillon avant dépôt.

L'association initiale via `/link CODE` (ou `associer CODE`) reste obligatoire. Les commandes `/credit`, `/status`, `/cancel` restent disponibles. La compréhension utilise des règles de langage naturel en français, sans appel à un modèle externe. Les montants sont exprimés en MAD et la durée est convertie en mois (par exemple 2 ans = 24 mois).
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

1. Se connecter avec `client1`, ouvrir **Nouvelle demande**, saisir par exemple 20 000 MAD sur 12 mois, récapituler puis confirmer.
2. Dans la rubrique Telegram, générer le code d'association à usage unique. Envoyer `/link CODE` au bot dans une conversation privée.
3. Envoyer au bot : « Bonjour, je souhaite obtenir un crédit de 30 000 DH sur 24 mois ». Vérifier son récapitulatif, puis répondre « Je confirme ».
4. Dans **Mes crédits**, vérifier les références et les deux canaux. Se connecter comme `conseiller`, renseigner un motif explicite et traiter la demande Telegram.
5. Revenir dans l’espace client, vérifier le statut et la notification. Envoyer « Quel est le statut de mes demandes ? » ou `/status` pour présenter l'extension.

### Démonstration fonctionnelle du 27 décembre 2026

Les captures de la version finale montrent le même client authentifié (`client1`) avec cinq demandes distinctes déposées par Angular et Telegram. Le dossier de 30 000 MAD sur 24 mois a été confirmé dans Telegram, puis accepté par le conseiller. La demande Angular de 20 000 MAD sur 12 mois demeure en attente.

| Canal | Montant (MAD) | Durée | Statut |
|---|---:|---:|---|
| Telegram | 30 000 | 24 mois | Acceptée |
| Angular | 20 000 | 12 mois | En attente |
| Telegram | 15 000 | 12 mois | Refusée |
| Telegram | 15 000 | 12 mois | Acceptée |
| Angular | 1 000 | 5 mois | Acceptée |

**Indicateurs du tableau de bord :** 5 demandes, 1 en attente, 3 acceptées, 1 refusée, délai moyen de 16,75 h pour les demandes traitées et 4 notifications de décision. La démonstration utilise des données fictives.

### Galerie de la version finale

Les 21 captures ci-dessous reprennent la nouvelle palette cuivre, or et crème et le mode sombre. Les adresses e-mail visibles et certains éléments locaux ont été masqués sur les copies publiées. Les anciennes captures ont été conservées comme [archives](docs/screenshots/complement/README.md), notamment l'ancienne démonstration du suivi `/status`.


### Connexion et sécurité

La connexion Angular délègue l’authentification à Keycloak. Le realm `ebank` comporte les comptes de démonstration.

<details>

<summary>Afficher les captures</summary>



**Écran de connexion E-Bank**

![Écran de connexion E-Bank](docs/screenshots/final/01-connexion-ebank.png)

**Authentification OIDC dans Keycloak**

![Authentification OIDC dans Keycloak](docs/screenshots/final/02-connexion-keycloak.png)

**Utilisateurs de démonstration du realm ebank**

![Utilisateurs de démonstration du realm ebank](docs/screenshots/final/03-realm-keycloak.png)

</details>

### Espace client

Vue d’ensemble et dépôt Angular, association Telegram, historique des crédits et notifications de décision.

**Vue d’ensemble du client en thème clair**

![Vue d’ensemble du client en thème clair](docs/screenshots/final/04-espace-client.png)

**Formulaire de demande de crédit Angular**

![Formulaire de demande de crédit Angular](docs/screenshots/final/06-nouvelle-demande.png)

**Historique : crédits Angular et Telegram**

![Historique : crédits Angular et Telegram](docs/screenshots/final/07-mes-credits.png)

**Quatre notifications de décision reçues**

![Quatre notifications de décision reçues](docs/screenshots/final/08-notifications.png)

### Profil, Telegram et thème sombre

L’utilisateur retrouve sa session et peut associer ou dissocier son compte Telegram.

<details>

<summary>Afficher les captures</summary>



**Association sécurisée du compte Telegram**

![Association sécurisée du compte Telegram](docs/screenshots/final/09-association-telegram.png)

**Profil authentifié et rôle Client**

![Profil authentifié et rôle Client](docs/screenshots/final/10-profil-client.png)

**Vue d’ensemble du client en thème sombre**

![Vue d’ensemble du client en thème sombre](docs/screenshots/final/05-espace-client-sombre.png)

</details>

### Dépôt Telegram via MCP

Le bot reconnaît le montant et la durée en langage naturel, attend une confirmation explicite, enregistre la demande via MCP et renvoie sa référence.

**Dépôt Telegram en langage naturel et confirmation**

![Dépôt Telegram en langage naturel et confirmation](docs/screenshots/final/11-telegram-langage-naturel.png)

### Espace conseiller

Les deux canaux alimentent les mêmes indicateurs et la liste des demandes ; la décision requiert un motif. Le filtre de période est disponible.

**Tableau de bord des crédits et décisions conseiller**

![Tableau de bord des crédits et décisions conseiller](docs/screenshots/final/12-gestion-credits.png)

**Gestion des crédits en thème sombre**

![Gestion des crédits en thème sombre](docs/screenshots/final/13-gestion-credits-sombre.png)

### Gestion bancaire

Tableau de bord global, gestion des clients et des comptes. La capture du formulaire de création de client montre l’interface, pas la réussite de la création dans Keycloak.

<details>

<summary>Afficher les captures</summary>



**Tableau de bord bancaire général**

![Tableau de bord bancaire général](docs/screenshots/final/14-dashboard-bancaire.png)

**Gestion des fiches et accès client**

![Gestion des fiches et accès client](docs/screenshots/final/15-clients.png)

**Formulaire de création de client et accès Keycloak**

![Formulaire de création de client et accès Keycloak](docs/screenshots/final/16-nouveau-client.png)

**Liste et filtre des comptes bancaires**

![Liste et filtre des comptes bancaires](docs/screenshots/final/17-comptes-bancaires.png)

**Création d’un compte bancaire**

![Création d’un compte bancaire](docs/screenshots/final/18-nouveau-compte.png)

</details>

### Assistant IA et infrastructure

Assistant IA de conseiller, découverte de services historiques par Eureka et broker Kafka actif dans Docker.

<details>

<summary>Afficher les captures</summary>



**Assistant IA : clients et agrégation des soldes**

![Assistant IA : clients et agrégation des soldes](docs/screenshots/final/19-assistant-ia.png)

**Registre Eureka des services historiques**

![Registre Eureka des services historiques](docs/screenshots/final/20-eureka.png)

**Conteneurs Docker et démarrage Kafka**

![Conteneurs Docker et démarrage Kafka](docs/screenshots/final/21-docker-kafka.png)

</details>

Retrouvez toutes les captures dans la [galerie indexée](docs/screenshots/final/README.md).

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

## Scripts de vérification

Les scripts fournis permettent de reproduire la démonstration et de contrôler les autorisations, le traitement des crédits et la consommation des événements Kafka sur des données fictives. Voir les [scénarios techniques](docs/scenarios.md).

```powershell
# Après avoir déposé une demande depuis chacun des deux canaux :
powershell -ExecutionPolicy Bypass -File .\scripts\test-credit-demo.ps1

# Test de sécurité ciblé
powershell -ExecutionPolicy Bypass -File .\scripts\test-security.ps1
```

Le script de démonstration crée une demande fictive supplémentaire, vérifie les autorisations et le tableau de bord, arrête temporairement le consommateur, traite la demande, redémarre le consommateur et rejoue le même événement. Il préserve les deux demandes existantes. Le client de test `ebank-demo-cli` utilise le password grant uniquement pour la démonstration locale ; Angular utilise Authorization Code + PKCE.

### Preuves d'exécution du 27 décembre 2026

| Scénario | Résultat constaté | Preuve |
| --- | --- | --- |
| Client1 dépose par Angular et Telegram | Deux canaux dans le même historique | [Historique](docs/screenshots/final/07-mes-credits.png) |
| Client2 consulte une demande de client1 | **HTTP 403 sur l'API déployée**, HTTP 404 en test isolé : accès interdit dans les deux cas | [Journal réel](docs/validation/Preuve_HTTP_API_reelle.png) |
| Un client tente d'accéder au tableau de bord et de décider | **HTTP 403 pour les deux opérations**, vérifié sur l'API déployée et en test isolé | [Journal réel](docs/validation/Preuve_HTTP_API_reelle.png) |
| Annulation Telegram avant confirmation | **Réussi sur le bot réel** : brouillon de 25 000 MAD annulé, les cinq demandes précédentes restent visibles ; 7 tests unitaires réussis | [Capture réelle](docs/validation/telegram-annulation-reelle.webp) · [Journal JUnit](docs/validation/Preuve_tests_unitaires_Telegram.png) |
| Notifications reçues après décision | 4 notifications visibles dans Angular | [Capture](docs/screenshots/final/08-notifications.png) |
| Arrêt puis redémarrage contrôlé du consommateur | **Réussi avec un vrai broker Kafka KRaft de test** : 0 notification avant reprise, 1 après redémarrage | [Journal](docs/validation/Preuve_reprise_Kafka.png) |
| Rejeu du même eventId | **Réussi avec Kafka** : deux livraisons aux offsets 0 et 1, une seule notification persistante | [Journal](docs/validation/Preuve_reprise_Kafka.png) |
| Extension /status | Statuts et références des demandes renvoyés sur Telegram | [Capture](docs/screenshots/complement/06-telegram-mcp.png) |

Les tests HTTP isolés utilisent le vrai contrôleur, le service et la chaîne Spring Security, avec une base H2 et un décodeur JWT de test (sans Keycloak ni Gateway). Les tests Telegram utilisent JUnit et un MCP simulé. Le test de reprise et de rejeu utilise un vrai broker Apache Kafka 3.8.1 KRaft, un client Kafka de test avec le groupe `credit-notifications-v1`, la méthode réelle `Notifications.consume` et une base H2 avec adaptation de la syntaxe `ON CONFLICT`. Ces journaux sont réels : la validation avec ce broker isolé est réussie, tandis que l'exécution complète de Docker Compose avec le PostgreSQL et la Gateway du projet reste distincte.

#### Isolation des comptes clients — vérification sur l'application réelle

Le client1 possède cinq demandes de crédit déposées depuis Angular et Telegram. Avec le compte **client2**, la vue d'ensemble affiche zéro demande et zéro notification ; l'historique ne contient aucune demande de client1.

**Vue d'ensemble de client2 :**

![Vue d'ensemble client2 : zéro demande et zéro notification](docs/validation/client2-vue-ensemble.webp)

**Historique client2 :**

![Mes crédits de client2 : aucune demande](docs/validation/client2-mes-credits.webp)

**Contrôles HTTP sur l'API déployée via la Gateway et les jetons Keycloak : 5/5 réussis.**

| Contrôle réel | Résultat |
| --- | --- |
| Client1 consulte sa propre demande Telegram | HTTP 200 |
| Client2 tente de consulter la demande Telegram de client1 | HTTP 403 |
| Client2 tente d'accéder au tableau de bord conseiller | HTTP 403 |
| Client2 tente de décider sur une demande déjà traitée | HTTP 403 |
| Le conseiller consulte son tableau de bord | HTTP 200 |

![Résultats des cinq contrôles HTTP réels](docs/validation/Preuve_HTTP_API_reelle.png)

[Journal brut des contrôles HTTP réels](docs/validation/live-access-output.txt). L'accès inter-client renvoie HTTP 403 sur le déploiement réel (HTTP 404 dans le test MockMvc isolé). Les captures et les cinq contrôles établissent l'isolation des comptes ainsi que l'interdiction des actions réservées au conseiller.

#### Telegram — démonstration et tests

**Dépôt du crédit et suivi via `/status` :**

![Conversation Telegram E-Bank : association, demande de crédit, confirmation et suivi des statuts](docs/screenshots/complement/06-telegram-mcp.png)

**Validation unitaire du dialogue : 7 tests réussis, aucun échec (MCP simulé).**

![Tests Telegram : 7 réussis](docs/validation/Preuve_tests_unitaires_Telegram.png)

**Annulation avant confirmation : démonstration sur Telegram, 27 décembre 2026 à 23 h 00.**

Le compte Telegram associé demande un crédit fictif de **25 000 MAD sur 24 mois** en langage naturel. Le bot affiche un récapitulatif et attend une confirmation explicite. L'utilisateur répond « annuler » ; le bot indique qu'aucun nouveau dépôt n'a été effectué. La commande `/statut` renvoie ensuite les cinq références existantes, identiques à celles de l'historique de client1, sans nouvelle demande à 25 000 MAD.

![Annulation réelle d'une demande de crédit Telegram avant confirmation, puis suivi des cinq demandes existantes](docs/validation/telegram-annulation-reelle.webp)

**Résultat constaté :** le brouillon a été annulé sans dépôt supplémentaire visible. Cette démonstration complète le test unitaire `interruptedDepositNeverCallsCreation` qui vérifie l'absence d'appel à l'outil de création avant confirmation.

#### Kafka — reprise et rejeu du même événement

Le consommateur est arrêté (le groupe Kafka compte 0 membre actif). Le broker acquitte l'événement `credit.decided` envoyé pendant l'arrêt. Après la reprise avec le même groupe de consommation, le vrai gestionnaire de notifications enregistre une notification pour client1. Le même événement est ensuite rejoué à un nouvel offset : le nombre de lignes reste égal à 1.

![Test Kafka réel : arrêt, reprise et rejeu sans doublon](docs/validation/Preuve_reprise_Kafka.png)

[Journal brut Kafka](docs/validation/kafka-restart-output.txt) · [Source du test de reprise](docs/validation/KafkaRestartEvidence.java) · [Adaptateur SQL de la base de test](docs/validation/NotificationEvidence.java).

<details>
<summary>Autres journaux et captures de validation</summary>

![Isolation et autorisations HTTP : 5 contrôles réussis](docs/validation/Preuve_HTTP_403_404.png)

![Rejeu local : une seule notification](docs/validation/Preuve_rejeu_local.png)

Journaux bruts : [Telegram](docs/validation/telegram-tests-output.txt) · [HTTP](docs/validation/security-tests-output.txt) · [Rejeu](docs/validation/notification-tests-output.txt).

Sources des exécutions isolées : [JUnit Telegram](docs/validation/RunTelegramTests.java) · [MockMvc](docs/validation/SecurityEvidence.java) · [Rejeu local](docs/validation/NotificationEvidence.java).

</details>

### Préparation de Keycloak pour les vérifications

Le script démarre désormais Keycloak, le service de crédit, le service de notifications et la Gateway en plus des dépendances Kafka/PostgreSQL. Il attend la découverte OIDC, récupère les jetons des comptes de démonstration, puis vérifie la disponibilité de l'API de crédit avant de poursuivre. Les connexions locales utilisent IPv4 (`127.0.0.1`) ; l'issuer Keycloak reste `http://localhost:8080/realms/ebank`.

En cas de connexion interrompue lors de la récupération des jetons :

```powershell
docker compose ps -a keycloak gatewayservice creditservice notificationservice
docker compose logs --tail=100 keycloak
powershell -ExecutionPolicy Bypass -File .\scripts\test-credit-demo.ps1
```

---

**E-Bank — Projet Systèmes distribués / Microservices**  
Travail complémentaire : Angular · Keycloak · Telegram · MCP · Kafka
### Dépannage de la connexion Keycloak

Si Angular répond mais le navigateur affiche `ERR_CONNECTION_REFUSED` sur `localhost:8080`, vérifier `docker compose ps -a keycloak`, puis `docker compose start keycloak` si le conteneur est arrêté. Attendre la fin du démarrage (`docker compose logs --tail=50 keycloak`) avant de recharger Angular. Ne pas supprimer les volumes.

### Dépannage des notifications Kafka

Si une décision apparaît dans les crédits mais pas dans les notifications, exécuter depuis la racine du projet :

```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\repair-notifications.ps1
```

Ce script démarre les services requis, compare les événements `credit.decided` conservés dans l'outbox aux notifications présentes en base et republie uniquement les événements manquants avec leur référence et leur `eventId` d'origine. Le consommateur Kafka doit enregistrer les notifications. Aucun crédit, volume, offset ni compte n'est supprimé ; si la récupération échoue, consulter les logs affichés pour diagnostiquer la cause.
#### Kafka : erreur de permissions sur le volume KRaft

Si les logs affichent `AccessDeniedException` sur `bootstrap.checkpoint.tmp`, arrêter uniquement Kafka, réinitialiser les droits de son volume et relancer :

```powershell
docker compose stop kafka
docker compose run --rm --no-deps kafka-init
docker compose up -d --wait --wait-timeout 420 kafka
```

Le conteneur ponctuel `kafka-init` attribue le volume `kafka-data` à l'utilisateur `1000:1000` attendu par Kafka. Son état `Exited (0)` est normal. Le broker continue de fonctionner sans privilèges root, et les volumes ne sont pas supprimés. Relancer ensuite le script `repair-notifications.ps1` pour récupérer les notifications manquantes.

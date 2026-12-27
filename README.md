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

### Captures de la version finale (24–25 décembre 2026)

> **Évolution visuelle du 27 décembre 2026 :** l’interface E-Bank adopte une palette cuivre, or et crème, avec un thème sombre aux tons bruns. Les captures ci-dessous sont celles de la démonstration des 24–25 décembre et montrent la palette précédente ; les fonctionnalités restent identiques.

Les 13 captures suivantes proviennent de la démonstration réelle sur données fictives. Les champs e-mail et le code Telegram ont été occultés de façon permanente sur les copies destinées au dépôt. Le contenu fonctionnel est conservé.

#### Espace client — vue d’ensemble

Le client `client1` est authentifié et retrouve ses indicateurs personnels et les crédits déposés sur les deux canaux.

![Vue d’ensemble client](docs/screenshots/complement/01-client-vue-ensemble.webp)

#### Dépôt et historique des crédits

La demande depuis Angular commence par un formulaire de saisie. L’historique confirme que le même client dispose de deux demandes distinctes avec leur canal, leur montant et leur état.

![Nouvelle demande Angular](docs/screenshots/complement/02-nouvelle-demande.webp)

![Historique des demandes du client](docs/screenshots/complement/03-mes-credits.webp)

<details>
<summary>Association Telegram et profil du client</summary>

#### Association du compte Telegram

L’identité E-Bank est associée au compte du bot.

![Association du compte Telegram](docs/screenshots/complement/04-association-telegram.webp)

#### Profil client

Session authentifiée Keycloak/OIDC, rôle Client et compte Telegram associé.

![Profil client](docs/screenshots/complement/05-profil-client.webp)

</details>

### Dépôt Telegram via MCP et extension de suivi

Le bot reçoit le montant de 15 000 MAD et la durée de 12 mois, demande une confirmation explicite, puis communique une référence. La commande `/status` affiche la demande Telegram acceptée et la demande Angular en attente.

![Conversation Telegram : association, confirmation, référence et suivi](docs/screenshots/complement/06-telegram-mcp.png)

### Espace conseiller — décision et indicateurs

Le conseiller consulte les deux dossiers, dispose du filtre de période et voit les compteurs de crédit. Après la décision sur le dossier Telegram : 1 en attente, 1 acceptée, 0 refusée, délai moyen 2 minutes.

![Pilotage des demandes de crédit](docs/screenshots/complement/07-conseiller-credits.webp)

<details>
<summary>Thème sombre et traitement d’un dossier en attente</summary>

#### Gestion des crédits – thème sombre

Même vue, avec les actions de traitement pour le dossier en attente.

![Gestion des crédits – thème sombre](docs/screenshots/complement/08-conseiller-credits-dark.webp)

</details>

### Autres fonctionnalités bancaires

Le tableau de bord bancaire (distinct des indicateurs de crédit), les clients, les comptes et l’assistant IA ont également été modernisés.

![Tableau de bord bancaire](docs/screenshots/complement/13-dashboard-bancaire.webp)

<details>
<summary>Gestion des clients, des comptes bancaires et détail d’un compte</summary>

#### Gestion des clients

Fiches clients et nombre de comptes ; adresses e-mail masquées.

![Gestion des clients](docs/screenshots/complement/09-clients.png)

#### Liste des comptes bancaires

Recherche, filtre par type, pagination et soldes de démonstration.

![Liste des comptes bancaires](docs/screenshots/complement/10-comptes-bancaires.webp)

#### Détails d’un compte bancaire

Solde, type, date de création et titulaire ; e-mail masqué.

![Détails d’un compte bancaire](docs/screenshots/complement/11-detail-compte.png)

</details>

<details>
<summary>Assistant IA Gemini connecté aux outils MCP</summary>

#### Assistant IA Gemini

Réponse à une question sur les clients via l’assistant connecté aux outils MCP ; adresses e-mail masquées.

![Assistant IA Gemini](docs/screenshots/complement/12-assistant-ia.png)

</details>

Retrouvez les 13 images dans la [galerie des captures](docs/screenshots/complement/README.md). Les captures de la version initiale sont conservées dans [docs/screenshots](docs/screenshots/) comme archives, sans être confondues avec la nouvelle interface.

> **Validation à compléter :** la capture de la vue client indique 0 notification. Elle ne valide donc pas la reprise du consommateur Kafka ni le rejeu idempotent. Les tests API HTTP 403/404, annulation Telegram avant confirmation et notification/rejeu Kafka doivent encore être démontrés conformément à la [grille de scénarios](docs/scenarios.md).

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

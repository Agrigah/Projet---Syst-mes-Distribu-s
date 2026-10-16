# 🏦 E-Bank — Application bancaire en microservices

Application bancaire basée sur une **architecture microservices** (Spring Boot, Spring Cloud) avec un **front-end Angular** et un **assistant IA** capable d'interroger les données bancaires en langage naturel grâce au protocole **MCP** (Model Context Protocol).

> Projet réalisé dans le cadre du module **Systèmes Distribués**.

---

## 📸 Aperçu de l'application

### Tableau de bord
Vue d'ensemble : nombre de clients, comptes ouverts, solde total, répartition par type de compte, top clients et derniers comptes créés.

![Tableau de bord](docs/screenshots/dashboard.png)

### Gestion des clients
Recherche, ajout (avec validation du formulaire), suppression avec confirmation et nombre de comptes par client.

![Clients](docs/screenshots/clients.png)

### Comptes bancaires
Recherche, filtre par type, tri par colonne, pagination, création de compte et fiche détail du titulaire.

![Comptes bancaires](docs/screenshots/comptes.png)

### Assistant IA
Chatbot avec réponses en streaming, rendu Markdown et suggestions de questions. Il interroge les microservices via des outils MCP.

![Assistant IA](docs/screenshots/assistant-ia.png)

### Mode sombre
Bascule clair / sombre depuis la barre du haut (préférence mémorisée).

![Mode sombre](docs/screenshots/dashboard-dark.png)

---

## 🧱 Architecture

```mermaid
flowchart LR
    UI["Angular<br/>:4200"] --> GW["Gateway<br/>:9999"]
    GW --> CS["customerservice<br/>:8056"]
    GW --> ES["ebankservice<br/>:8057"]
    GW --> BOT["ebankbot<br/>:8058"]
    ES -- "OpenFeign" --> CS
    BOT -- "MCP" --> CS
    BOT -- "MCP" --> ES
    BOT --> LLM[("LLM Groq")]
    DS["discoveryservice<br/>Eureka :8761"] -.-> GW
    DS -.-> CS
    DS -.-> ES
    DS -.-> BOT
```

| Service | Port | Rôle |
|---|---|---|
| `discoveryservice` | 8761 | Registre de services (Eureka) |
| `customerservice` | 8056 | Gestion des clients (H2, outils MCP) |
| `ebankservice` | 8057 | Gestion des comptes bancaires (H2, OpenFeign vers customerservice, outils MCP) |
| `gatewayservice` | 9999 | Point d'entrée unique (Spring Cloud Gateway, CORS) |
| `ebankbot` | 8058 | Agent IA (Spring AI + MCP, réponses en streaming) |
| `angular-front` | 4200 | Interface web Angular |

## 🛠️ Technologies

**Back-end** : Java 21 · Spring Boot 4 · Spring Data JPA · H2 · Spring Cloud (Eureka, Gateway, OpenFeign, Resilience4j) · Spring AI · MCP · Springdoc OpenAPI

**Front-end** : Angular 19 · TypeScript · Bootstrap 5 · Bootstrap Icons · ngx-markdown · RxJS (signals)

---

## ✅ Prérequis

- **JDK 21** ou supérieur
- **Node.js 18+** et npm
- Une clé API **Groq** (uniquement pour l'assistant IA)

## 🔐 Configuration des secrets

Ne mettez **jamais** de clés ou tokens directement dans le dépôt. Pour `ebankbot`, utilisez des variables d'environnement :

```properties
# ebankbot/src/main/resources/application.properties
spring.ai.openai.api-key=${GROQ_API_KEY}
```

```powershell
# Windows (PowerShell)
$env:GROQ_API_KEY="votre_cle"
```

```bash
# Linux / macOS
export GROQ_API_KEY="votre_cle"
```

---

## ▶️ Lancer le projet

Chaque service se lance dans **son propre terminal**, **dans cet ordre** :

```bash
# 1. Registre Eureka  → http://localhost:8761
cd discoveryservice
./mvnw spring-boot:run          # Windows : mvnw.cmd spring-boot:run

# 2. Service clients
cd customerservice
./mvnw spring-boot:run

# 3. Service comptes (démarrer APRÈS customerservice : il crée des comptes de test)
cd ebankservice
./mvnw spring-boot:run

# 4. Gateway
cd gatewayservice
./mvnw spring-boot:run

# 5. Assistant IA (GROQ_API_KEY requis)
cd ebankbot
./mvnw spring-boot:run

# 6. Front-end Angular → http://localhost:4200
cd angular-front
npm install
npm start
```

> ⏱️ Après le démarrage d'`ebankservice`, patientez une quinzaine de secondes : 18 comptes de test sont créés en appelant `customerservice`.

### Vérifications rapides

| Vérification | URL |
|---|---|
| Services enregistrés | http://localhost:8761 |
| Clients (via la gateway) | http://localhost:9999/CUSTOMERSERVICE/customers |
| Comptes (via la gateway) | http://localhost:9999/EBANKSERVICE/accounts |
| Application | http://localhost:4200 |

---

## 🔌 API principale (via la Gateway)

| Méthode | Endpoint | Description |
|---|---|---|
| `GET` | `/CUSTOMERSERVICE/customers` | Liste des clients |
| `GET` | `/CUSTOMERSERVICE/customers/{id}` | Détail d'un client |
| `POST` | `/CUSTOMERSERVICE/customers` | Créer un client (JSON) |
| `DELETE` | `/CUSTOMERSERVICE/customers/{id}` | Supprimer un client |
| `GET` | `/EBANKSERVICE/accounts` | Liste des comptes |
| `GET` | `/EBANKSERVICE/account/{id}` | Détail d'un compte (avec le client) |
| `POST` | `/EBANKSERVICE/accounts` | Créer un compte |
| `GET` | `/EBANKBOT/chatStream?query=...&conversationId=...` | Question à l'assistant IA (streaming) |

Types de comptes : `CURRENT-ACCOUNT` (courant) et `SAVING-ACCOUNT` (épargne).

---

## 📁 Structure du projet

```
.
├── discoveryservice/   # Eureka Server
├── customerservice/    # Microservice clients
├── ebankservice/       # Microservice comptes bancaires
├── gatewayservice/     # API Gateway
├── ebankbot/           # Agent IA (Spring AI + MCP)
├── angular-front/      # Interface Angular
│   └── src/app/
│       ├── core/       # Services HTTP, modèles, thème, notifications
│       ├── pages/      # dashboard, customers, accounts, bot
│       └── shared/     # Composants partagés
└── docs/screenshots/   # Captures d'écran du README
```

---

## 🧪 Dépannage

| Problème | Cause probable / solution |
|---|---|
| Erreur 500 sur `/EBANKSERVICE/accounts` après une mise en veille du PC | La base H2 en mémoire a été vidée. Utiliser `jdbc:h2:mem:accounts-db;DB_CLOSE_DELAY=-1` et redémarrer `ebankservice`. |
| « Connexion impossible » dans le front | Vérifier que la Gateway (9999) et les microservices sont démarrés et visibles dans Eureka. |
| L'assistant IA ne répond pas | Vérifier que `ebankbot` (8058) tourne et que `GROQ_API_KEY` est défini. |
| `port already in use` | Un ancien service tourne encore : l'arrêter avant de relancer. |

---

## 👤 Auteur

**Agrigah AYA** — Projet Systèmes Distribués

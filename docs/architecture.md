# Architecture distribuée E-Bank

## Parcours du crédit et échanges asynchrones

```mermaid
flowchart TD
  A["Angular<br/>Client et conseiller"] -->|"OIDC Authorization Code + PKCE"| K["Keycloak<br/>Realm ebank"]
  A -->|"REST / JWT"| G["API Gateway :9999"]
  T["Telegram (conversation privée)"] -->|"Montant, durée, confirmation"| B["Credit Telegram :8061"]
  B -->|"Client credentials / rôle BOT"| K
  B -->|"MCP tools/call + JWT BOT"| C["Credit Service :8059"]
  G -->|"JWT CLIENT ou CONSEILLER"| C
  G -->|"JWT CLIENT"| N["Notification Service :8060"]
  C -->|"Crédit + outbox atomique"| P[("PostgreSQL crédits")]
  C -->|"Après commit, clé = référence"| F["Apache Kafka :9092<br/>credit.created / credit.decided"]
  F -->|"credit.decided"| N
  N -->|"eventId unique"| Q[("PostgreSQL notifications")]
  G --> L["Customer Service :8056<br/>E-Bank Service :8057"]
  G --> IA["Assistant IA Gemini :8058<br/>Profil optionnel"]
  IA -.->|"Outils MCP historiques"| L
  L -.-> E["Eureka :8761"]
  G -.-> E
```

Le code d'association à usage unique est généré depuis Angular authentifié. Le bot transmet l'identifiant Telegram issu de la mise à jour Telegram, et Credit Service résout le sujet Keycloak (sub) associé. Le conseiller ne peut pas déposer de demande et le client ne peut pas décider. L'extension `/status` emprunte le même flux MCP.

Le tableau de bord conseiller lit directement la base crédit ; il n'utilise pas une projection Kafka. La notification est consommée de manière idempotente à partir de l'événement de décision.

## Création d'un accès client

```mermaid
sequenceDiagram
  actor Conseil as Conseiller
  participant UI as Angular
  participant G as Gateway (CONSEILLER)
  participant KC as Keycloak ebank
  participant CS as Customer Service
  Conseil->>UI: Créer client + accès
  UI->>G: POST /api/client-access + JWT
  G->>KC: Jeton client_credentials
  G->>KC: Créer identité désactivée
  G->>KC: Attribuer le rôle CLIENT
  G->>CS: Enregistrer la fiche bancaire
  G->>KC: Activer la nouvelle identité
  G-->>UI: Identifiant et confirmation
```

L'action `POST /api/client-access/{customerId}` permet aussi de provisionner un accès pour une fiche bancaire existante. Le mot de passe n'est jamais enregistré dans la base Customer Service. La récupération du jeton technique et les appels d'administration sont effectués côté Gateway, sans exposer le secret au navigateur.

La création de l'identité est compensée en cas d'échec détecté. Le service bancaire historique et l'identité de crédit restent des modèles distincts : le crédit est lié au sujet JWT Keycloak, et pas à l'identifiant numérique d'une fiche client.

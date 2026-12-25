# Architecture E-Bank — crédit sécurisé

```mermaid
flowchart TD
  A[Angular : client et conseiller] -->|OIDC + PKCE| K[Keycloak]
  A -->|JWT REST| G[API Gateway :9999]
  T[Telegram privé] -->|montant durée confirmation| B[Credit Telegram :8061]
  B -->|client credentials| K
  B -->|MCP tools/call + JWT BOT| C[Credit Service :8059]
  G -->|JWT CLIENT ou CONSEILLER| C
  G -->|JWT CLIENT| N[Notification Service :8060]
  C -->|transaction crédit + outbox| P[(PostgreSQL crédits)]
  C -->|après commit, clé référence| F[Kafka :9092]
  F -->|credit.decided| N
  N -->|eventId unique| Q[(PostgreSQL notifications)]
  G --> L[Customer / Ebank / assistant IA historique]
  L -.-> E[Eureka :8761]
  G -.-> E
```

Le code à usage unique est généré depuis Angular authentifié ; le bot transmet l'identifiant Telegram issu de la mise à jour Telegram, et le service résout son identité Keycloak associée. Le conseiller ne peut pas déposer et le client ne peut pas décider. L'extension `/status` emprunte le même flux MCP. La vue conseiller lit la base crédit directement ; aucune projection Kafka optionnelle n'a été ajoutée.

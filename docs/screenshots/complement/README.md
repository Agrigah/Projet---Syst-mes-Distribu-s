# Galerie de démonstration — E-Bank

Captures réelles de la version finale, réalisées sur des données fictives les 24 et 25 décembre 2026. Les copies d’écran contenant des e-mails ou un code d’association ont été anonymisées.

[Retour au README principal](../../../README.md)

## 1. Espace client

#### Vue d’ensemble de client1

Le client authentifié voit ses indicateurs et les deux demandes.

![Vue d’ensemble de client1](./01-client-vue-ensemble.webp)

#### Formulaire de demande Angular

Saisie du montant et de la durée avant récapitulatif et confirmation.

![Formulaire de demande Angular](./02-nouvelle-demande.webp)

#### Historique des crédits

Deux demandes du même client : Angular et Telegram, avec leur statut.

![Historique des crédits](./03-mes-credits.webp)

#### Association du compte Telegram

L’identité E-Bank est associée au compte du bot.

![Association du compte Telegram](./04-association-telegram.webp)

#### Profil client

Session authentifiée Keycloak/OIDC, rôle Client et compte Telegram associé.

![Profil client](./05-profil-client.webp)

## 2. Chatbot Telegram et MCP

#### Dépôt et suivi via Telegram

Association, montant, durée, récapitulatif, confirmation explicite, référence, puis /status. Code d’association masqué.

![Dépôt et suivi via Telegram](./06-telegram-mcp.png)

## 3. Espace conseiller

#### Gestion des crédits – thème clair

Compteurs, délai moyen et filtre de dépôt. La demande Telegram est acceptée.

![Gestion des crédits – thème clair](./07-conseiller-credits.webp)

#### Gestion des crédits – thème sombre

Même vue, avec les actions de traitement pour le dossier en attente.

![Gestion des crédits – thème sombre](./08-conseiller-credits-dark.webp)

#### Tableau de bord bancaire

Indicateurs d’activité, répartition des comptes et derniers comptes créés.

![Tableau de bord bancaire](./13-dashboard-bancaire.webp)

#### Gestion des clients

Fiches clients et nombre de comptes ; adresses e-mail masquées.

![Gestion des clients](./09-clients.png)

#### Liste des comptes bancaires

Recherche, filtre par type, pagination et soldes de démonstration.

![Liste des comptes bancaires](./10-comptes-bancaires.webp)

#### Détails d’un compte bancaire

Solde, type, date de création et titulaire ; e-mail masqué.

![Détails d’un compte bancaire](./11-detail-compte.png)

#### Assistant IA Gemini

Réponse à une question sur les clients via l’assistant connecté aux outils MCP ; adresses e-mail masquées.

![Assistant IA Gemini](./12-assistant-ia.png)

## 4. Scénarios à compléter

- Preuve d’une notification après redémarrage du consommateur Kafka.
- Preuve du rejeu d’un événement sans doublon.
- Réponses HTTP 403 et 404 pour vérifier les droits.
- Annulation d’un dépôt Telegram avant confirmation.
- Capture de la confirmation Angular (le formulaire et l’historique sont déjà illustrés).

Voir les [scénarios de test](../../scenarios.md).

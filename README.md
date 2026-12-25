# E-Bank — Travail complémentaire (Pr. Mohamed YOUSSFI)

Adaptation du projet E-Bank d'origine. Socle crédit à deux canaux (Angular et Telegram via MCP), décisions conseiller, Kafka, notifications idempotentes et sécurité Keycloak. Extension choisie : suivi de ses demandes via Telegram (`/status`).

## Démarrage Windows / PowerShell

Prérequis : Docker Desktop démarré, Compose v2, Internet pour les dépendances Maven/npm et les images. Prévoir suffisamment de mémoire disque/RAM. Les ports 4200, 8080, 8761 et 9999 doivent être disponibles. Utiliser `localhost`, pas `127.0.0.1`, pour l'interface OIDC.

```powershell
Copy-Item .env.example .env
notepad .env
# Renseigner TELEGRAM_BOT_TOKEN avec un nouveau token obtenu via @BotFather.
docker compose config --quiet
docker compose up -d --build
docker compose ps
docker compose logs --tail=80 gatewayservice creditservice notificationservice credittelegram
```

Angular : http://localhost:4200 ; Keycloak : http://localhost:8080 ; Eureka : http://localhost:8761 ; Gateway : http://localhost:9999. Les microservices et Kafka ne sont pas publiés sur l'hôte. En cas de manque de RAM, lancer les builds séquentiellement : `docker compose --parallel 1 build`, puis `docker compose up -d`.

| Identifiant | Mot de passe (démo) | Rôle |
|---|---|---|
| client1 | Demo123! | CLIENT |
| client2 | Demo123! | CLIENT |
| conseiller | Demo123! | CONSEILLER |

Keycloak admin : `admin`, mot de passe défini dans `.env`. Le compte technique `telegram-bot` reçoit le rôle BOT via client_credentials. Les identités client sont les `sub` Keycloak, indépendantes des IDs numériques historiques de Customer Service. Les données de crédit et notification sont fictives. Les volumes persistent après `docker compose down`. `docker compose down -v` détruit toutes les données, y compris les comptes et associations : réserver aux réinitialisations de démo. Le realm est importé au premier démarrage uniquement ; si modification d'un secret ensuite, mettre à jour le client Keycloak ou réinitialiser le volume de démo.

## Dépôt Angular et Telegram

1. Se connecter en `client1` ; saisir 50000 MAD et 24 mois ; récapituler puis confirmer. Noter la référence.
2. Depuis le même espace, générer un code d'association valable 5 minutes, à usage unique. Dans la conversation privée avec le bot configuré, envoyer `/link CODE`. Ne jamais partager ce code.
3. Envoyer `/credit`, puis `30000`, puis `36`. Vérifier le récapitulatif. Envoyer `CONFIRMER` ; noter la deuxième référence. Actualiser Angular : deux demandes apparaissent.
4. Se déconnecter, se connecter en `conseiller`. Ouvrir « Demandes de crédit ». Filtrer par période, vérifier les deux canaux, accepter ou refuser la demande Telegram avec un motif. Une décision est définitive. Le tableau de bord affiche le délai moyen en heures sur les demandes traitées, pour la période de dépôt (UTC).
5. Revenir en `client1`, actualiser : statut et notification visibles. Dans Telegram, `/status` donne uniquement les demandes du compte associé (extension).

## Kafka, arrêt/reprise, rejeu

Topics `credit.created` et `credit.decided`, trois partitions, réplication 1 en local, clé = référence. La table `credit_outbox` est enregistrée dans la transaction de crédit, puis un ordonnanceur envoie les événements confirmés par Kafka et marque les lignes publiées. Une panne après publication mais avant marquage peut produire un doublon de livraison, avec le même eventId. Le consommateur utilise le groupe `credit-notifications-v1` et écrit en base avec `ON CONFLICT(event_id) DO NOTHING` ; l'offset n'est validé qu'après traitement.

```powershell
docker compose exec kafka /opt/kafka/bin/kafka-topics.sh --bootstrap-server kafka:9092 --list
docker compose stop notificationservice
# Dans Angular conseiller : traiter une demande en attente.
docker compose exec credit-db psql -U ebank -d credits -c "select reference,topic,event_id,published_at from credit_outbox order by created_at;"
docker compose start notificationservice
# Attendre le retour du consommateur, puis actualiser Angular client.
docker compose exec notification-db psql -U ebank -d notifications -c "select event_id,reference,status from notification;"
# Rejouer le dernier événement de décision EXACT (même clé et eventId).
$event = docker compose exec -T credit-db psql -U ebank -d credits -At -c "select reference || '|' || payload from credit_outbox where topic='credit.decided' order by created_at desc limit 1;"
$event | docker compose exec -T kafka /opt/kafka/bin/kafka-console-producer.sh --bootstrap-server kafka:9092 --topic credit.decided --property parse.key=true --property 'key.separator=|'
docker compose exec notification-db psql -U ebank -d notifications -c "select event_id,count(*) from notification group by event_id;"
```

Attendu : une notification par eventId, même après rejeu. Ne pas utiliser ce script de rejeu en production sans autorisations et contrôles dédiés.

## Tests de sécurité et démonstration

Script PowerShell : `./scripts/test-security.ps1`. Il utilise le client de test `ebank-demo-cli` (password grant uniquement pour la démo locale, pas pour Angular). Le script crée une demande de test distincte, vérifie HTTP 404 pour client2, HTTP 403 pour les routes conseiller et HTTP 409 pour une deuxième décision. Voir `docs/scenarios.md` pour les captures à produire et les tests Telegram.

## Architecture / API

- `docs/architecture.md` : schéma Mermaid des flux ; `docs/architecture.svg` : version statique.
- `POST /api/credits` : amount, duration, requestId UUID ; identité depuis JWT, statut PENDING.
- `GET /api/credits` et `GET /api/credits/{reference}` : uniquement les demandes du client.
- `POST /api/credits/telegram/code`, `GET/DELETE /api/credits/telegram/link` : association.
- `GET /api/credits/advisor/requests`, `/advisor/dashboard` (from/to ISO date), `POST /api/credits/advisor/{reference}/decision` : status ACCEPTED/REFUSED, reason.
- `GET /api/notifications` : uniquement notifications du client.
- MCP stateless Streamable HTTP `/mcp`, JSON-RPC 2.0, protocole 2025-03-26, `initialize`, `tools/list`, `tools/call` ; réservé au compte BOT. Outils : `linkTelegram`, `createCreditRequest`, `getMyCreditRequests`. Le bot utilise un automate Java (pas de LLM pour décider d'un dépôt). Brouillon en mémoire, expirant après 15 minutes ; une interruption avant confirmation n'écrit rien en base. Un même UUID permet de retenter une confirmation sans double dépôt.

## Projet d'origine conservé

Les services Customer, E-Bank, Discovery, Gateway et l'interface Angular sont conservés. Les anciennes API sont accessibles uniquement au conseiller via le Gateway. Le chatbot IA historique (Gemini/Spring AI/MCP) est dans le profil optionnel `legacy-ai`, non nécessaire au crédit. Pour essayer ce profil, renseigner `GEMINI_API_KEY`, puis `docker compose --profile legacy-ai up -d --build ebankbot`. Les anciens canaux Telegram/Discord non liés à l'identité sont archivés dans `ebankbot/src/legacy/java/` et exclus de la compilation ; aucun token Discord n'est nécessaire. Le parcours Telegram crédit utilise un nouveau composant indépendant `credittelegram`, seul poller à lancer avec le token.

Les nouveaux microservices utilisent Spring Boot 3.5.8 / Java 21 ; versions des services d'origine conservées (Spring Boot 4.0.8). L'authentification Angular repose sur OIDC Authorization Code + PKCE, avec jetons en mémoire (un rechargement nécessite de repasser par la connexion SSO). Les API crédit et notification valident signature, émetteur, audience et rôles. Le réseau Docker local isole les anciennes API et le broker Kafka. Configuration conçue pour la démo locale, pas un déploiement bancaire de production : TLS, sécurité Kafka, rotation des secrets, séparation réseau et durcissement des services historiques à prévoir.

## Vérification et captures

Les fichiers source, configurations et scénarios ont été préparés sans exécution Docker/Maven/npm dans l'environnement de génération. Les tests doivent être exécutés localement. Les captures historiques dans `docs/screenshots/` proviennent du projet initial ; elles ne prouvent pas le fonctionnement de la nouvelle fonctionnalité. Ajouter les captures réelles de la démonstration dans `docs/screenshots/complement/`. Les anciennes clés présentes dans le ZIP d'origine ont été retirées de la configuration principale : révoquer les tokens exposés précédemment et vérifier l'historique Git avant tout push.

## Nouvelle interface client

Après la connexion avec `client1`, la vue d’ensemble affiche les compteurs et les demandes récentes. Le menu client donne accès à Nouvelle demande, Mes crédits (recherche et filtre par statut), Notifications, Telegram et Mon profil. Les données proviennent des mêmes API sécurisées ; le profil affiche l’identité Keycloak connectée. Pour déposer un crédit, ouvrir Nouvelle demande, saisir le montant et la durée, récapituler puis confirmer. Pour associer Telegram, ouvrir la rubrique Telegram. Les services de gestion et le tableau de bord conseiller restent réservés au rôle CONSEILLER.

Pour reconstruire uniquement l’interface après une modification Angular, depuis la racine du projet :

```powershell
docker compose up -d --build --no-deps angular
```

Ouvrir ensuite http://localhost:4200. Cette commande ne supprime pas les bases de données ni les volumes Kafka.

## Création des accès client depuis Angular

Depuis l’espace conseiller, rubrique Clients, « Nouveau client » crée une fiche bancaire et un compte Keycloak (rôle CLIENT). « Créer un accès » permet aussi de créer le compte d’une fiche existante. L’identifiant et le mot de passe initial sont saisis par le conseiller et le mot de passe est transmis uniquement à Keycloak. L’endpoint `/api/client-access` est réservé au rôle CONSEILLER. Le compte technique `ebank-customer-provisioner` utilise client_credentials avec les rôles de gestion des utilisateurs du seul realm ebank. L’administrateur maître n’est pas utilisé pendant les opérations ordinaires.

Pour un realm déjà importé, configurer le client technique sans réinitialiser Keycloak :
```powershell
powershell -ExecutionPolicy Bypass -File .\scripts\setup-client-provisioning.ps1
docker compose up -d --build --no-deps gatewayservice angular
```

La base Customer Service historique est en mémoire : ne pas reconstruire ni arrêter ce service pendant cette mise à jour, afin de conserver ses fiches et les identifiants des comptes. L’identité crédit reste le sujet Keycloak (sub). La suppression historique d’une fiche bancaire ne révoque pas automatiquement le compte Keycloak ; gérer la désactivation de l’identité dans Keycloak. Utiliser des données et mots de passe fictifs pour la démonstration. Ne jamais publier le fichier .env.
# Grille de démonstration — à exécuter sur les données fictives

| Test | Action | Résultat attendu | Capture réelle à ajouter |
|---|---|---|---|
| 1 | client1, dépôt Angular confirmé | référence, PENDING | 01-angular.png |
| 2 | client1, code Angular puis /link | compte associé | 02-link.png (masquer code) |
| 3 | /credit, montant, durée, CONFIRMER | deuxième référence | 03-telegram.png |
| 4 | client1 actualise | deux canaux, deux demandes | 04-mes-demandes.png |
| 5 | conseiller filtre la période et décide Telegram | compteurs et délai changent | 05-dashboard.png |
| 6 | client2 GET de la référence de client1 | 404 | 06-isolation.png |
| 7 | client1 GET dashboard ou POST décision | 403 | 07-roles.png |
| 8 | /credit, montant, durée, /cancel ou arrêt du bot avant confirmation | aucune nouvelle ligne en base | 08-cancel.png |
| 9 | arrêter notificationservice, traiter une demande, redémarrer | notification visible après reprise | 09-reprise.png |
| 10 | rejouer le même événement Kafka | une notification par eventId | 10-rejeu.png |
| 11 | /status depuis Telegram associé | mêmes statuts que Angular | 11-extension.png |
| 12 | réutiliser code d'association ou code expiré | refus | 12-code.png |
| 13 | rejouer POST Angular même UUID | même référence | 13-idempotence.png |

Vérifier également un refus motivé et une deuxième décision (409). Les résultats ci-dessus sont des attentes, pas des résultats mesurés. Exécuter le script PowerShell de sécurité et les tests Java du module credittelegram (`mvn -f credittelegram/pom.xml test`) quand Maven est disponible. Ne pas capturer de jetons, mots de passe, codes d'association ou données personnelles réelles.

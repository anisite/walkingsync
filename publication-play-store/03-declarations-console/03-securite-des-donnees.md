# 3. Sécurité des données (Contenu de l'appli > Sécurité des données)

Réponses établies d'après le code : l'application n'a **aucun serveur** et ne transmet rien à l'éditeur. Les seules données qui quittent l'appareil vont à **Strava**, quand l'utilisateur touche « Envoyer à Strava » (ou si l'envoi automatique est activé après liaison du compte).

## Section « Collecte et partage de données »

| Question | Réponse |
|---|---|
| L'appli collecte-t-elle ou partage-t-elle des types de données utilisateur obligatoires ? | **Oui** (les données de séance envoyées à Strava) |
| Toutes les données collectées sont-elles chiffrées en transit ? | **Oui** (HTTPS vers strava.com) |
| Les utilisateurs peuvent-ils demander la suppression de leurs données ? | **Oui** (voir plus bas) |

## Types de données à déclarer

Dans la Console, déclare uniquement ces deux types. Pour chacun, coche **Collectées** et **Partagées**. Raison : les données quittent l'appareil vers un tiers (Strava). Tu ne les reçois jamais, mais Google demande de déclarer ce qui est transmis hors de l'appareil. Déclarer plus que nécessaire ne pose pas de problème ; déclarer moins peut faire refuser la mise à jour.

| Catégorie | Type | Collectée | Partagée | Obligatoire ou facultative | Finalité | Traitée de façon éphémère ? |
|---|---|---|---|---|---|---|
| Santé et forme | **Informations sur la santé** (fréquence cardiaque pendant la séance) | Oui | Oui, avec Strava | **Facultative** (l'utilisateur choisit d'envoyer) | **Fonctionnalités de l'appli** | Non |
| Santé et forme | **Informations sur la forme physique** (séance : durée, distance, puissance, cadence, calories) | Oui | Oui, avec Strava | **Facultative** | **Fonctionnalités de l'appli** | Non |

Pour « partagée avec un tiers », réponds : l'envoi est **déclenché par l'utilisateur** et se fait **vers le service qu'il a lui-même lié** ; ce n'est ni une vente, ni de la publicité, ni de l'analyse.

## Types de données à NE PAS déclarer (et pourquoi)

| Donnée | Raison |
|---|---|
| Poids et taille (Health Connect ou saisis dans le profil) | Restent sur l'appareil ; jamais envoyés par l'appli. Health Connect est un service local d'Android. |
| Date de naissance / âge | Reste sur l'appareil (calcul de la FC max). |
| FC max saisie, FTP, historique de séances | Restent sur l'appareil. Seul le contenu d'une séance envoyée va à Strava. |
| Appareils Bluetooth mémorisés | Restent sur l'appareil. |
| Jetons Strava | Gardés dans les préférences privées de l'appli, jamais dans la sauvegarde Google. |
| Position | Jamais lue. Le fichier TCX envoyé à Strava ne contient aucune coordonnée GPS. |
| Identifiants d'appareil, publicité, analytique, plantages | Aucun SDK de ce genre dans l'application. |

## Suppression des données
- Données locales : **désinstaller l'application** les efface toutes.
- Sauvegarde Google Android : l'utilisateur la gère dans les réglages Android (sauvegarde des réglages et de la progression seulement, sans jetons Strava).
- Strava : délier le compte depuis l'écran Profil de Kadenzo, ou dans Strava (Paramètres > Mon compte > Applications). Supprimer une activité se fait dans Strava.
- URL à indiquer si la Console demande une page de suppression : la page de ta politique de confidentialité, section « Suppression ».

## Pratiques de sécurité (cases du bas de la section)
- Données chiffrées en transit : **oui**.
- L'utilisateur peut demander la suppression de ses données : **oui** (voir ci-dessus).
- Respect de la politique Familles : **non applicable** (public 18+).
- Examen de sécurité indépendant : **non**.

## À vérifier toi-même avant d'envoyer
1. **Bibliothèque ML Kit GenAI TTS (version alpha).** Google publie la liste des données traitées par ses bibliothèques ML Kit. Ouvre la page « Android data disclosure » de ML Kit dans la documentation Google et assure-toi qu'aucune collecte supplémentaire ne s'applique à ton usage (voix locales). Si une collecte est indiquée, ajoute-la ici.
2. **Cohérence avec la politique de confidentialité.** Tout ce que tu déclares ici doit figurer dans la politique publiée (le modèle fourni le fait).
3. La Console peut renommer des cases ou en ajouter. En cas de doute, la définition officielle de « collecter » et « partager » est dans l'aide Google Play « Fournir des informations pour la section Sécurité des données ».

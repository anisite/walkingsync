# 2. Contenu de l'appli (Play Console > Surveiller et améliorer > Contenu de l'appli)

Chaque ligne ci-dessous est une tâche de cette page. Réponses calculées à partir du code réel de l'application.

## Politique de confidentialité
- URL à saisir : l'adresse publique où tu héberges le fichier de `../04-politique-de-confidentialite/` (ex. `https://kadenzo.infologique.net/confidentialite.html`).
- La page doit être **publique, sans connexion, lisible dans un navigateur** (pas un PDF à télécharger).
- Remplace d'abord les deux repères `[À RENSEIGNER]` (courriel de contact et date).

## Accès à l'appli
- Réponse : **Toutes les fonctionnalités sont disponibles sans restriction d'accès** (pas de compte, pas de connexion obligatoire).
- Champ « instructions » pour le relecteur de Google (il n'a ni vélo, ni rameur, ni tapis) :

> L'application n'exige aucun compte. Elle pilote du matériel d'entraînement Bluetooth (vélo, rameur, tapis) que le relecteur n'a sans doute pas. Pour tout essayer sans matériel : choisir un sport sur l'accueil (Vélo, Rameur ou Tapis), puis toucher « Essayer avec des données simulées » (vélo, rameur) ou le bouton de données simulées de l'écran de connexion (tapis). Les séances se déroulent alors avec des valeurs fictives, sans Bluetooth. La liaison Strava est facultative.

## Publicités
- **Non**, l'application ne contient aucune publicité. (Le manifeste fusionné ne contient pas non plus la permission `AD_ID`.)

## Classification du contenu (questionnaire IARC)
- Adresse courriel : ton courriel de contact.
- Catégorie : **Utilitaire, productivité, communication ou autre** (une appli de suivi sportif n'est ni un jeu, ni un réseau social, ni une appli de contenu).
- Réponds **Non** à toutes les questions : violence, sexe, langage cru, substances contrôlées, jeux d'argent, contenu généré par les utilisateurs, partage de position avec d'autres, achats numériques, accès Web illimité.
- Résultat attendu : tout public (PEGI 3 / ESRB Everyone / IARC 3+). Vérifie le résumé avant d'enregistrer.

## Public cible et contenu
- Tranches d'âge : **18 ans et plus** seulement. Raison : l'appli propose des efforts maximaux (test de rampe, intervalles) et des estimations cardiaques ; viser 18+ évite les obligations liées aux mineurs. Tu pourras élargir plus tard.
- « L'appli attire-t-elle les enfants ? » : **Non**.
- Elle n'a donc pas à respecter la politique « Famille ».

## Sécurité des données
- Voir `03-securite-des-donnees.md` (réponses détaillées).

## Applis de santé (déclaration « Santé »)
Catégorie de la fiche : *Santé et remise en forme*, donc la Console demande cette déclaration. Voir `04-sante-et-services-premier-plan.md`.

## Services de premier plan
- Voir `04-sante-et-services-premier-plan.md` (type « appareil connecté », avec justification et vidéo).

## Autres déclarations : réponses
| Tâche | Réponse |
|---|---|
| Fonctionnalités financières | **Aucune** |
| Applis d'actualités | **Ce n'est pas une appli d'actualités** |
| Applis gouvernementales | **Non** |
| Recherche de contacts COVID-19 / statut | **Non** |
| ID de publicité | **Non, l'appli n'utilise pas d'ID de publicité** |
| Suppression de compte | **Sans objet** : il n'y a pas de compte (Strava est un compte tiers, délié depuis le Profil) |
| Fonctions d'IA générative | **Non, en principe** : l'appli ne génère aucun texte, image ou audio à la demande d'un modèle ; les phrases du coach sont écrites d'avance et seulement lues par une voix de synthèse. Comme la bibliothèque s'appelle « ML Kit GenAI Text-to-Speech », relis la question dans la Console : si elle vise toute fonction utilisant un modèle d'IA, réponds-y en précisant qu'il s'agit uniquement de synthèse vocale de phrases fixes. |
| Autorisations sensibles (SMS, journal d'appels, localisation en arrière-plan…) | **Aucune demandée** |

## Autorisations réellement déclarées dans l'application
À connaître si la Console te les demande une par une :

| Autorisation | Pourquoi |
|---|---|
| `BLUETOOTH_SCAN` (avec `neverForLocation`) et `BLUETOOTH_CONNECT` | Trouver et connecter le vélo, le rameur, le tapis et la montre. Aucune position n'est utilisée. |
| `BLUETOOTH`, `BLUETOOTH_ADMIN`, `ACCESS_FINE_LOCATION` limitées à Android 11 et moins (`maxSdkVersion=30`) | Sur ces anciennes versions, Android exige la localisation pour chercher des appareils Bluetooth. L'appli ne lit jamais la position. |
| `INTERNET` | Envoi à Strava et téléchargement éventuel des voix Google. |
| `FOREGROUND_SERVICE` + `FOREGROUND_SERVICE_CONNECTED_DEVICE` | Garder la connexion au matériel pendant une séance, écran éteint. |
| `POST_NOTIFICATIONS` | Notification de la séance en cours. |
| Health Connect : lecture et écriture du poids et de la taille | Calories et profil. Voir `04-sante-et-services-premier-plan.md`. |

La fonctionnalité `bluetooth_le` est déclarée **obligatoire** : Google Play masquera donc l'appli aux appareils sans Bluetooth basse consommation (c'est voulu).

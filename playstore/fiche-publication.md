# Kadenzo — fiche de publication Google Play

## Fichiers prêts
| Élément | Fichier | Spécification Play |
|---|---|---|
| Icône | `icone-512.png` | 512 × 512, PNG |
| Image de présentation | `feature-graphic-1024x500.png` | 1024 × 500, PNG ou JPEG |
| Textes en français | `description-fr.txt` | titre 30, courte 80, complète 4000 |
| Textes en anglais | `description-en.txt` | idem |
| Captures d'écran | `captures/` (à produire) | 2 à 8, téléphone, 16:9 ou 9:16, 320 à 3840 px |

## Informations de la fiche
- Catégorie : Santé et remise en forme
- Langue par défaut : français (Canada) ; traduction : anglais
- Étiquettes suggérées : vélo d'appartement, tapis de marche, intervalles, fréquence cardiaque, Strava
- Courriel de contact : à renseigner (adresse publique de ton choix)
- Site web : à renseigner si tu en as un (la page promo est dans `promo/`)

## À fournir dans la Play Console
1. **Politique de confidentialité** : adresse publique obligatoire (modèle ci-dessous, à publier sur ton site).
2. **Sécurité des données** : voir le tableau plus bas.
3. **Autorisations sensibles** : Health Connect (poids, taille : lecture et écriture), Bluetooth, service de premier plan de type « appareil connecté », notifications. La Console demande de justifier chacune.
4. **Classification du contenu** : questionnaire (aucun contenu sensible).
5. **Public cible** : adultes (13 ans et plus ; ne pas viser les enfants).
6. **Compte développeur** : frais uniques d'environ 25 USD. Un compte personnel récent doit en général passer par un test fermé (environ 12 testeurs pendant 14 jours) avant la production : à vérifier dans la Console, les règles changent.

## Points techniques avant publication
- **Taille** : l'APK de test fait environ 15 Mo (les voix neuronales embarquées Supertonic ont été retirées). Play impose un format AAB.
- **Architecture** : l'app n'est compilée que pour arm64-v8a. Les appareils 32 bits ne sont pas pris en charge.
- **Licences** : Google ML Kit GenAI TTS (version alpha : à surveiller).
- **Signature** : générer une clé de téléversement et un fichier AAB de production (l'APK actuel est en mode debug).
- **Marque Strava** : ne pas utiliser le logo ni le nom Strava dans le nom de l'app ni dans l'icône ; on peut écrire « fonctionne avec Strava » (déjà le cas). Respecter les consignes de marque de Strava pour le bouton de connexion si tu publies l'app.
- **Quota API Strava** : une application Strava non approuvée est limitée à un seul athlète (toi). Pour d'autres utilisateurs, il faut demander l'augmentation de limite à Strava.
- **Identifiant** : `com.kadenzo`.

## Sécurité des données (brouillon à vérifier avant de soumettre)
| Donnée | Collectée / partagée | Détail |
|---|---|---|
| Santé et forme (FC, poids, taille, séances) | Traitée sur l'appareil ; partagée avec Strava seulement si l'utilisateur envoie une séance | Pas de serveur de l'éditeur |
| Informations personnelles (date de naissance, âge) | Sur l'appareil seulement | Servent à estimer la FC max |
| Identifiants / jetons Strava | Sur l'appareil seulement | Exclus de la sauvegarde |
| Données chiffrées en transit | Oui (HTTPS) | |
| Suppression des données | Désinstaller l'app efface tout ; délier Strava révoque l'accès | |

## Politique de confidentialité (modèle à adapter et publier)
> **Kadenzo — politique de confidentialité**
>
> Dernière mise à jour : [date]
>
> Kadenzo n'a pas de compte, pas de publicité et n'envoie aucune donnée à l'éditeur.
>
> **Données traitées sur ton téléphone** : poids, taille, date de naissance ou âge, FTP estimé, historique des séances, appareils Bluetooth mémorisés, fréquence cardiaque, puissance, cadence, vitesse et distance pendant les séances. Ces données restent dans l'application. Elles peuvent être incluses dans la sauvegarde Google d'Android si elle est activée, à l'exception de la connexion Strava.
>
> **Health Connect** : si tu l'autorises, l'application lit et met à jour ton poids et ta taille. Ces données ne sont pas transmises ailleurs.
>
> **Strava** : si tu lies ton compte, l'application envoie à Strava les séances que tu choisis d'envoyer (durée, distance, fréquence cardiaque, puissance, cadence, description). Strava traite ces données selon sa propre politique. Tu peux délier le compte dans l'application ou dans les réglages de Strava.
>
> **Voix** : les voix Google peuvent être téléchargées sur ton téléphone par les services de Google lors de la première utilisation.
>
> **Bluetooth** : l'application cherche et se connecte à ton tapis, ton vélo et ta montre. Aucune position n'est utilisée.
>
> **Pas d'usage médical** : les estimations (FC max, FTP, calories) sont approximatives.
>
> **Suppression** : désinstalle l'application pour effacer toutes les données locales.
>
> **Contact** : [courriel de contact]

## Images prêtes (français et anglais)
Dossiers `images/fr/` et `images/en/` :
| Fichier | Usage |
|---|---|
| `icone-512.png` | Icône de l'application (512 × 512) |
| `feature-graphic-1024x500.png` | Image de présentation (1024 × 500) |
| `01-seance-velo.png` | Capture téléphone, portrait (1080 × 1920) |
| `02-securite-fc.png` | Capture téléphone, portrait : la sécurité cardiaque |
| `03-paysage.png` | Capture téléphone, paysage (1920 × 1080) |

Les captures viennent de l'application réelle, en mode « données simulées » (aucune donnée personnelle ; la barre orange de simulation et la barre d'état sont retirées). Les images françaises montrent l'interface française, les images anglaises l'interface anglaise (langue de l'application : Android 13 et plus, Paramètres > Applications > Kadenzo > Langue).

À ajouter plus tard, quand tu auras une vraie séance : la préparation vélo avec le choix du format, le résumé de séance avec le graphique, la marche sur tapis. Le script `capture.sh` prend les captures sur le téléphone (`fr` ou `en`) et `composer.py` assemble les images.

## Notes de version (première publication)
- Séances d'intervalles guidées au vélo avec quatre formats et recommandation du jour
- Voix d'entraîneur, bip de cadence, notification et image dans l'image
- Envoi à Strava avec description détaillée et un tour par intervalle

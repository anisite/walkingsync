# 1. Formulaire « Créer une appli » (celui de ta capture)

Play Console > **Créer une appli**. Voici quoi mettre dans chaque champ.

## Détails de l'appli

| Champ | Réponse | Pourquoi |
|---|---|---|
| **Nom de l'appli** (30 max) | `Kadenzo : vélo, tapis, rameur` (29 caractères) | Visible dans Google Play. Modifiable plus tard. Ne contient pas « Strava » (interdit par la marque). |
| **Nom du paquet** | `com.kadenzo` | C'est l'`applicationId` du projet ([app/build.gradle.kts](../../app/build.gradle.kts)). **Définitif après le premier envoi.** Clique sur **Vérifier la disponibilité** avant d'aller plus loin. |
| **Langue par défaut** | `Français (Canada) – fr-CA` | Garde le choix déjà affiché. L'anglais s'ajoute ensuite comme traduction (fiche `textes-en.txt`). |
| **Appli ou jeu** | **Appli** | |
| **Gratuite ou payante** | **Gratuit** | **Irréversible** : une appli publiée gratuite ne peut plus devenir payante (tu pourrais seulement ajouter des achats intégrés plus tard). Kadenzo n'a ni publicité ni achat. |

### Si le nom de paquet `com.kadenzo` est déjà pris
Choisis-en un à toi, par exemple `net.infologique.kadenzo` (ton domaine à l'envers), puis dans [app/build.gradle.kts](../../app/build.gradle.kts) change seulement :

```kotlin
applicationId = "net.infologique.kadenzo"   // le `namespace = "com.kadenzo"` reste tel quel
```

Rien d'autre à modifier : l'autorité du FileProvider utilise `${applicationId}`, et le retour Strava utilise `kadenzo://kadenzo.infologique.net`, qui ne dépend pas du paquet. Fais-le **avant** de générer le premier AAB.

## Déclarations (cases à cocher en bas du formulaire)

| Déclaration | Réponse |
|---|---|
| **Politiques du programme pour les développeurs** | Coche. Kadenzo n'a rien qui les enfreigne (pas de pub, pas de contenu sensible, pas de collecte cachée). |
| **Lois américaines sur l'exportation** | Coche. Le seul chiffrement utilisé est le HTTPS standard d'Android (appels à Strava) : il relève de l'exemption courante. |
| **Play App Signing / conditions** (si proposé) | Accepte. Google garde la clé de signature finale ; toi tu gardes une **clé de téléversement** (voir `06-build-et-signature/`). |

Clique ensuite sur **Créer l'appli**. Tu arrives sur le tableau de bord avec la liste des tâches à finir : suis l'ordre du fichier `README.md` à la racine de ce dossier.

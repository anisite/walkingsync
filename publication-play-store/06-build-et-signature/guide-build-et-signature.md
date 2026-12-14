# 6. Construire et signer l'AAB de production

Google Play n'accepte plus les APK pour une nouvelle appli : il faut un **AAB** (Android App Bundle) signé avec une **clé de téléversement**.

État actuel du projet (relevé dans les fichiers) : AGP 8.5.2, Gradle 8.9, Kotlin 2.0.20, `compileSdk = 35`, `targetSdk = 35`, `versionCode = 1`, `versionName = "0.1"`, aucun bloc `buildTypes` ni signature de production.

---

## ⛔ Point bloquant n° 1 — niveau d'API cible

Selon la page d'aide Google Play « Exigences de niveau d'API cible », les **nouvelles applis et mises à jour envoyées après le 31 août 2026 doivent cibler Android 16 (API 36)** ; Google prévoit une prolongation possible jusqu'au 1er novembre 2026. Nous sommes en décembre 2026 : avec `targetSdk = 35`, la Console **refusera l'envoi**. (Source : [aide Google Play](https://support.google.com/googleplay/android-developer/answer/11926878?hl=fr).)

Ce n'est pas un simple changement de chiffre : AGP 8.5.2 est trop ancien pour `compileSdk 36`, et la plateforme Android 36 n'est pas installée sur ce poste (seules `android-35` et `build-tools 34/35` le sont). Étapes :

1. Android Studio > **SDK Manager** > installe **Android 16 (API 36)** et les build-tools correspondants.
2. Mets à jour le plugin Android (AGP) vers une version qui prend en charge `compileSdk 36` (les notes de version d'AGP indiquent la version minimale ; à ma connaissance la série 8.9 ou plus récente), puis Gradle et le plugin Kotlin en conséquence (Android Studio propose l'**Assistant de mise à niveau AGP**).
3. Dans [app/build.gradle.kts](../../app/build.gradle.kts) : `compileSdk = 36` et `targetSdk = 36`.
4. Relance `gradlew testDebugUnitTest`, puis **teste l'appli sur un téléphone Android 16** : écrans (affichage bord à bord obligatoire, déjà géré par `safeDrawingPadding`), Bluetooth, notification, image dans l'image, rotation.

Je peux faire cette migration sur demande ; elle change le comportement de l'appli sur Android 16, donc je ne l'ai pas faite sans ton accord.

## ⚠ Point à vérifier n° 2 — pages mémoire de 16 Ko

Les applis ciblant Android 15 ou plus avec du code natif doivent le supporter sur les appareils 64 bits. La documentation Android actuelle indique que les mises à jour non conformes seront bloquées à partir du **1er février 2027** (un ancien billet de blog disait 1er novembre 2025 : en cas de doute, la Console fait foi). Voir [Support 16 KB page sizes](https://developer.android.com/16kb-page-size).

Le seul code natif trouvé dans l'APK de debug est `libandroidx.graphics.path.so` (fourni par AndroidX ; il existe pour arm64-v8a, armeabi-v7a, x86 et x86_64). Les bibliothèques Kotlin/Java pures sont conformes d'office. **Vérification :** Android Studio > Build > *Analyze APK* > `lib/arm64-v8a/` > colonne *Alignment* ; ou, après le premier envoi, la page *App bundle explorer* de la Console. Si un avertissement apparaît, mets à jour la dépendance AndroidX concernée (Compose BOM).

> Remarque : la fiche `playstore/fiche-publication.md` dit que l'appli n'est compilée que pour arm64-v8a. Ce n'est pas ce que montre l'APK de debug actuel (4 architectures pour cette bibliothèque) : ne le mets pas dans la fiche.

---

## 1. Numéro de version

Pour la première publication, dans [app/build.gradle.kts](../../app/build.gradle.kts) :

```kotlin
versionCode = 1        // entier, +1 à CHAQUE nouvel AAB envoyé à la Console
versionName = "1.0"    // texte affiché aux utilisateurs
```

## 2. Créer la clé de téléversement (une seule fois)

Dans PowerShell (le JDK 17 est installé ici : `C:\Program Files\Microsoft\jdk-17.0.21.102-hotspot\`) :

```powershell
& "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -v `
  -keystore "$HOME\kadenzo-upload.jks" -alias kadenzo-upload `
  -keyalg RSA -keysize 2048 -validity 10000
```

- Choisis un mot de passe solide pour le magasin **et** pour la clé ; réponds aux questions d'identité (nom, pays…).
- Garde le fichier `.jks` **hors du dépôt Git**, et fais-en **deux copies** (gestionnaire de mots de passe, disque externe). Avec *Play App Signing*, Google garde la clé finale : si tu perds la clé de téléversement, il existe une procédure de réinitialisation, mais elle prend du temps.

## 3. Brancher la signature dans Gradle

Crée `keystore.properties` à la racine du projet (déjà ignoré par Git, voir plus bas) :

```
storeFile=C:\\Users\\infol\\kadenzo-upload.jks
storePassword=MOT_DE_PASSE_DU_MAGASIN
keyAlias=kadenzo-upload
keyPassword=MOT_DE_PASSE_DE_LA_CLE
```

Dans [app/build.gradle.kts](../../app/build.gradle.kts), sous le bloc `Properties` existant, ajoute :

```kotlin
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
```

et dans `android { ... }` :

```kotlin
signingConfigs {
    create("release") {
        if (keystoreProps.isNotEmpty()) {
            storeFile = file(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }
}
buildTypes {
    release {
        signingConfig = signingConfigs.getByName("release")
        isMinifyEnabled = false   // laisse à false pour une première version : R8 demande des règles à tester
    }
}
```

## 4. Construire l'AAB

```powershell
.\gradlew.bat bundleRelease
```

Résultat : `app\build\outputs\bundle\release\app-release.aab`. C'est ce fichier que tu envoies dans la Console (*Tests > Test fermé > Créer une version*).

Si Gradle répond que `R.jar` est « utilisé par un autre processus » (verrou Windows pendant qu'Android Studio indexe), ferme Android Studio ou attends la fin de l'indexation, puis relance.

## 5. Ce qu'on ne peut pas régler par un fichier : le secret Strava

[app/build.gradle.kts](../../app/build.gradle.kts) copie `strava.clientSecret` de `local.properties` dans `BuildConfig` : **le secret est donc embarqué dans l'appli publiée** et peut être extrait par quiconque décompile l'AAB/APK. Conséquences possibles : quelqu'un pourrait se faire passer pour ton appli auprès de Strava. Options :

1. **L'accepter** pour une première version publique, en sachant que tu peux *réinitialiser* le secret dans les paramètres d'API Strava si un abus apparaît (ce qui oblige à publier une mise à jour).
2. **Mieux :** faire passer l'échange de jeton par un petit serveur à toi qui garde le secret. C'est un vrai chantier (hébergement, maintenance).

Dis-moi si tu veux que j'étudie l'option 2.

## 6. Strava : conditions pour une appli publique

- Une appli Strava toute neuve est en **« Single Player Mode »** : capacité de **1 athlète**, le développeur lui-même. Tant qu'elle n'a pas été examinée, **aucun autre utilisateur ne peut se connecter** : le bouton « Lier Strava » échouerait chez tous les utilisateurs de Google Play. Il faut demander l'augmentation de capacité depuis le tableau de bord de l'API (<https://www.strava.com/settings/api>) ; les délais rapportés par la communauté vont de quelques jours à plusieurs semaines. Source : [Strava, limites et capacité](https://developers.strava.com/docs/rate-limits/).
- Respecte l'accord API et les consignes de marque de Strava (nom « compatible avec Strava » autorisé, mais pas « Strava » dans le nom de l'appli, ni logo détourné). Je n'ai pas pu lire le texte actuel de ces consignes : relis-les sur <https://developers.strava.com> avant de soumettre.
- Mets à jour le texte de la fiche si Strava te demande une formulation précise (« Compatible with Strava », bouton officiel « Connect with Strava »).
- En attendant l'approbation, **dis-le dans la fiche et les notes de version** (ex. : « La liaison Strava est en cours d'ouverture ») ou retarde la publication.

## 7. Fichiers à ne jamais publier

Ajoute à [.gitignore](../../.gitignore) (déjà fait dans ce dépôt) : `*.jks`, `*.keystore`, `keystore.properties`. `local.properties` y est déjà.

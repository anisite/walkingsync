# Kadenzo

App Android (Kotlin / Jetpack Compose) : lit un tapis de marche en Bluetooth, la fréquence cardiaque
d'une montre Huawei (diffusion FC) et envoie la séance à Strava (fichier TCX, activité « Marche », sur tapis).

## État
Code écrit mais **jamais compilé ni testé sur un vrai tapis**. Attends-toi à corriger des détails.
Le protocole du tapis n'est pas confirmé : l'app gère le protocole standard FTMS (0x1826) et le protocole
propriétaire KingSmith/WalkingPad (service 0xFE00, décalages à valider). Si aucun des deux n'est trouvé,
l'app affiche la liste des services découverts.

## Installer
1. Installe **Android Studio** (il apporte le JDK 17 et le SDK Android).
2. Ouvre ce dossier dans Android Studio, laisse Gradle se synchroniser.
3. Crée l'app Strava sur https://www.strava.com/settings/api avec
   « Authorization Callback Domain » = `kadenzo.infologique.net`.
4. Crée `local.properties` à la racine (jamais commité) :
   ```
   strava.clientId=TON_ID
   strava.clientSecret=TON_SECRET
   ```
5. Active le débogage USB sur le téléphone, branche-le, puis **Run ▶** (ou `gradlew installDebug`).

## Utiliser
1. Sur la montre : Réglages → Diffusion des données FC.
2. Allume le tapis (ferme KS Fit, une seule app à la fois).
3. Dans l'app : Rechercher → « Tapis » sur le tapis, « FC » sur la montre → Démarrer.
4. « Terminer » envoie l'activité à Strava si le compte est lié.

Bouton « données simulées » pour essayer l'interface sans appareil.

## Pistes suivantes
Mémoriser les appareils, reconnexion automatique, FIT à la place de TCX, prise en compte du poids Strava.

# 4. Santé, Health Connect et service de premier plan

Trois déclarations demandent du texte libre. Voici des textes prêts à coller (en anglais, car les relecteurs de Google travaillent en anglais ; la version française est juste en dessous pour que tu saches ce que tu envoies).

---

## A. Health Connect (déclaration des types de données)

La Console demande, pour chaque autorisation Health Connect du manifeste, de justifier son usage.

| Autorisation | Usage à déclarer |
|---|---|
| `READ_WEIGHT` | Lire le dernier poids de l'utilisateur pour estimer les calories d'une séance. |
| `WRITE_WEIGHT` | Enregistrer dans Health Connect le poids que l'utilisateur saisit dans le profil de l'appli. |
| `READ_HEIGHT` | Afficher la taille dans le profil (elle ne sert pas au calcul des calories). |
| `WRITE_HEIGHT` | Enregistrer dans Health Connect la taille saisie dans le profil. |

**Texte (anglais) :**
> Kadenzo is an indoor workout companion (bike, rower, treadmill). It reads the user's latest weight from Health Connect to estimate calories burned during a workout, and displays the user's height in the profile screen. When the user types their weight or height in the app's Profile screen, the app writes that value back to Health Connect so the user's records stay consistent. Data is only read or written after the user grants permission, stays on the device, is never sent to a server, and is never used for advertising. The permission rationale screen (ACTION_SHOW_PERMISSIONS_RATIONALE) and the Android 14+ permission usage screen (VIEW_PERMISSION_USAGE) are implemented.

**Version française :** Kadenzo lit le dernier poids dans Health Connect pour estimer les calories et affiche la taille dans le profil. Quand l'utilisateur saisit son poids ou sa taille dans le profil, l'appli l'écrit dans Health Connect pour garder ses données cohérentes. Les données ne sont lues ou écrites qu'avec l'autorisation, restent sur l'appareil, ne sont jamais envoyées à un serveur ni utilisées pour la publicité. L'écran d'explication des droits et la page « utilisation des autorisations » (Android 14+) existent dans l'appli.

Condition de Health Connect : une **politique de confidentialité** publique est obligatoire (voir dossier 04). Sans elle, l'accès est refusé.

---

## B. Déclaration « Applis de santé » (Health apps)

À cocher selon les fonctions réelles de l'appli :

| Fonction | Case |
|---|---|
| Suivi d'activité et de forme physique (séances, calories, fréquence cardiaque affichée) | **Oui** |
| Mesures sur capteurs (fréquence cardiaque reçue d'une montre ou d'une ceinture Bluetooth) | **Oui** (lecture d'un capteur externe ; l'appli n'utilise pas les capteurs du téléphone) |
| Appli médicale, diagnostic, dispositif médical | **Non** |
| Suivi de symptômes, santé mentale, cycle, sommeil, nutrition | **Non** |
| Utilise Health Connect | **Oui** (poids et taille) |
| Facilite l'accès à des soins | **Non** |

**Avertissement à confirmer** (déjà présent dans la fiche boutique et à reprendre dans la politique) :
> Kadenzo is not a medical device. Max heart rate, FTP, heart-rate zones and calorie values are estimates. The ramp test is an all-out effort; users should consult a health professional before starting a training program.

---

## C. Service de premier plan (type « appareil connecté »)

Dans [AndroidManifest.xml](../../app/src/main/AndroidManifest.xml) : `WalkingService` déclare `foregroundServiceType="connectedDevice"`. La Console (Contenu de l'appli > Services de premier plan) demande une description, l'impact sur l'utilisateur si le service est interdit, et en général une **vidéo**.

**Type à déclarer :** *Connected device* (appareil connecté).

**Description de la fonctionnalité (anglais) :**
> During a workout, Kadenzo keeps a live Bluetooth Low Energy connection to the user's exercise equipment (smart bike, rower or treadmill) and to a heart-rate monitor, and records the workout second by second. The user starts the workout explicitly by tapping "Start workout". The foreground service shows an ongoing notification with the current workout status (time, target and measured power or pace, heart rate) and stops when the workout ends.

**Impact si le service n'est pas autorisé (anglais) :**
> Android would suspend the Bluetooth connection and the recording as soon as the screen turns off or the app goes to the background. The workout would lose data or stop, and on the smart bike the power target (ERG mode) could no longer be controlled, which would interrupt the user's training mid-session.

**Vidéo à fournir** (écran enregistré, 30 à 60 secondes, avec le **vrai** matériel si possible, car la déclaration concerne un appareil connecté) :
1. Accueil de Kadenzo, toucher **Vélo** (ou **Rameur**).
2. L'appli est connectée à l'appareil Bluetooth (indicateur « Connecté »).
3. Toucher **Démarrer la séance** : la séance démarre.
4. Éteindre l'écran ou aller à l'accueil Android, puis baisser le volet de notifications : la notification de la séance en cours est visible et se met à jour.
5. Revenir dans l'appli et toucher **Terminer** : la notification disparaît.

Héberge la vidéo en lien « non répertorié » (YouTube) accessible sans connexion, et colle le lien.

> Je n'ai pas pu confirmer dans la documentation de Google si la vidéo est obligatoire pour ce type précis ; fournis-la dans tous les cas, elle ne peut que faciliter l'examen. Le libellé exact des champs peut changer : suis les textes de la Console.

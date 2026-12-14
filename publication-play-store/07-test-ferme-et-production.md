# 7. Test fermé, puis production

## La règle des 12 testeurs
Selon la page d'aide Google Play sur les exigences de test, un compte développeur **personnel créé après le 13 novembre 2023** doit exécuter un **test fermé avec au moins 12 testeurs inscrits en continu pendant 14 jours** avant de pouvoir demander l'accès à la production. Les tests ouverts ne comptent pas. Après les 14 jours, il faut **faire la demande** d'accès à la production : ce n'est pas automatique, et un refus peut relancer la période. (Source : [aide Google Play](https://support.google.com/googleplay/android-developer/answer/14151465).)

Je n'ai pas pu vérifier dans la documentation officielle si un compte **organisation** (avec numéro D-U-N-S) en est dispensé : plusieurs sites tiers l'affirment, la page officielle consultée ne le dit pas. Vérifie dans ta Console (page *Tests et diffusion*), le message affiché pour ton compte fait foi.

## Déroulé

1. **Console > Tests > Test fermé > Créer une piste** (ou utilise la piste « Test fermé » par défaut).
2. **Testeurs** : crée une liste d'adresses Gmail (12 au minimum, 15 conseillé pour couvrir les désistements). Ils doivent **accepter l'invitation** (lien « Participer au test » dans le message) et **rester inscrits** les 14 jours. Garde leur nombre au-dessus de 12 pendant toute la période.
3. **Créer une version** : envoie `app-release.aab` (voir `06-build-et-signature/`), renseigne les notes de version (voir `02-fiche-boutique/`), enregistre, puis *Examiner la version* et *Lancer le déploiement*.
4. L'examen du test fermé prend en général quelques heures à quelques jours. Quand il est approuvé, envoie le lien d'invitation aux testeurs.
5. **Pendant 14 jours** : demande à tes testeurs d'ouvrir l'appli de temps en temps (le mode « données simulées » leur permet d'essayer sans matériel) et de t'écrire s'ils trouvent un problème. Corrige, et si tu envoies un nouvel AAB, **augmente `versionCode`**.
6. Après 14 jours : Console > **Production > Demander l'accès** (un questionnaire demande comment le test s'est passé, ce que tu as corrigé et pourquoi l'appli est prête). Réponds avec des faits.
7. Quand l'accès est accordé : **Production > Créer une version**, envoie l'AAB, choisis les pays, publie. L'examen de la première publication peut prendre plusieurs jours.

## Message d'invitation à envoyer aux testeurs (à adapter)

> Bonjour ! Peux-tu m'aider à tester Kadenzo, mon appli d'entraînement (vélo d'appartement, rameur, tapis) ? Il suffit de : 1) ouvrir ce lien depuis ton téléphone Android, avec ton compte Google : [LIEN] ; 2) toucher « Devenir testeur », puis installer l'appli ; 3) la garder installée pendant 14 jours et l'ouvrir de temps en temps. Tu n'as pas besoin de matériel : le bouton « Essayer avec des données simulées » permet de tout voir. Dis-moi si quelque chose plante ou n'est pas clair. Merci !

## Avant de lancer le test : liste de vérification

- [ ] Politique de confidentialité en ligne, URL saisie dans la Console, courriel et date remplis.
- [ ] `targetSdk` à 36 et AAB signé (voir `06-build-et-signature/`).
- [ ] Toutes les tâches « Contenu de l'appli » à l'état fait (voir `03-declarations-console/`).
- [ ] Fiche boutique FR + EN remplie, icône 512, image de présentation 1024 × 500, au moins 2 captures (voir `05-visuels/`).
- [ ] Déclaration du service de premier plan faite, vidéo envoyée.
- [ ] Capacité Strava demandée (sinon, la liaison ne marchera que pour toi).

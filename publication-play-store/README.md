# Kadenzo — dossier de publication Google Play

Tout ce qu'il faut pour publier l'appli et répondre aux formulaires de la Play Console, **dans l'ordre**.

| # | Dossier / fichier | Contenu |
|---|---|---|
| 1 | [03-declarations-console/01-creer-l-appli.md](03-declarations-console/01-creer-l-appli.md) | Réponses au formulaire « Créer une appli » (nom, paquet, langue, gratuit, déclarations) |
| 2 | [02-fiche-boutique/](02-fiche-boutique/) | Titre, descriptions courte et complète, notes de version : FR (Canada) et EN, limites de caractères vérifiées |
| 3 | [03-declarations-console/02-contenu-de-l-appli.md](03-declarations-console/02-contenu-de-l-appli.md) | Politique, accès, pubs, classification, public cible, autorisations |
| 4 | [03-declarations-console/03-securite-des-donnees.md](03-declarations-console/03-securite-des-donnees.md) | Questionnaire « Sécurité des données », case par case |
| 5 | [03-declarations-console/04-sante-et-services-premier-plan.md](03-declarations-console/04-sante-et-services-premier-plan.md) | Health Connect, applis de santé, service de premier plan (textes + script de vidéo) |
| 6 | [04-politique-de-confidentialite/](04-politique-de-confidentialite/) | Politique FR et EN en HTML, prête à héberger |
| 7 | [05-visuels/](05-visuels/) | Icône, image de présentation, captures (FR et EN) |
| 8 | [06-build-et-signature/guide-build-et-signature.md](06-build-et-signature/guide-build-et-signature.md) | API 36, clé de signature, AAB, secret Strava |
| 9 | [07-test-ferme-et-production.md](07-test-ferme-et-production.md) | 12 testeurs pendant 14 jours, puis accès à la production |

## ⛔ À régler AVANT d'envoyer quoi que ce soit

1. **Niveau d'API cible 36 obligatoire.** Le projet cible 35 ; depuis le 31 août 2026, Google refuse les nouvelles applis qui ne ciblent pas Android 16. Il faut mettre à niveau AGP et installer la plateforme 36 (détails dans le guide de build). Je ne l'ai pas fait sans ton accord : dis-le-moi si tu veux que je m'en charge.
2. **Hébergement de la politique de confidentialité.** Publie `confidentialite-fr.html` et `confidentialite-en.html` à une adresse publique (par ex. sur ton site `kadenzo.infologique.net`).
3. **Deux champs à remplir à la main** dans ces deux pages : `[À RENSEIGNER : courriel de contact public]` et la date. Choisis une adresse que tu acceptes de rendre publique (elle apparaîtra aussi dans la fiche Play).
4. **Capacité Strava.** Une appli Strava neuve ne peut connecter que toi (« Single Player Mode »). Sans demande d'augmentation de capacité à Strava, la liaison échouera chez tous les autres utilisateurs.
5. **Compte développeur** : frais uniques de 25 USD et vérification d'identité (pièce d'identité, téléphone). Compte personnel : test fermé obligatoire (12 testeurs, 14 jours) avant la production.

## ⚠ Bon à savoir

- **Secret Strava embarqué** dans l'appli publiée (voir le guide de build, section 5).
- **Les captures d'écran** ne montrent pas encore les nouveautés (rampe, rameur guidé) : voir `05-visuels/LISEZ-MOI.md`.
- **Avertissement santé** : l'appli propose un test maximal ; les avertissements sont déjà dans la fiche, la politique et l'écran de préparation du test.
- **Ce que je n'ai pas pu vérifier** : le libellé exact des formulaires de la Console (il évolue), les consignes de marque Strava actuelles, et si les comptes « organisation » sont dispensés du test fermé. Chaque fichier le signale à l'endroit concerné.
- Le dossier existant `playstore/` (scripts de capture, SVG, anciennes descriptions) est conservé tel quel ; ce nouveau dossier le remplace pour la soumission, avec les textes mis à jour.

## Sources consultées (décembre 2026)

- [Exigences de niveau d'API cible (Google Play)](https://support.google.com/googleplay/android-developer/answer/11926878?hl=fr)
- [Exigences de test pour les nouveaux comptes personnels (Google Play)](https://support.google.com/googleplay/android-developer/answer/14151465)
- [Services de premier plan : déclaration dans la Console](https://support.google.com/googleplay/android-developer/answer/13392821)
- [Pages mémoire de 16 Ko (Android)](https://developer.android.com/16kb-page-size)
- [Strava : limites et capacité d'athlètes](https://developers.strava.com/docs/rate-limits/)

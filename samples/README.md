# Fichiers d'exemple pour Strava

Quatre séances simulées, générées par le même code que l'app (`TcxWriter`), pour voir ce que Strava affiche.
Elles sont créées par le test `genere_les_fichiers_d_exemple` (commande : `gradlew testDebugUnitTest`).

Les calories sont les calories **nettes** de la marche (sans le métabolisme de repos), calculées avec l'équation ACSM
pour un poids de 95,2 kg. Ce sont des estimations.

| Fichier | Contenu | Valeurs envoyées à Strava |
|---|---|---|
| `1-marche-45min-avec-fc.tcx` | Cas normal : tapis + montre | 2,40 km · 45 min · allure ≈ 18:45 /km · FC moy. 97, max 105 · 114 kcal |
| `2-marche-30min-sans-fc.tcx` | Montre non connectée | 1,50 km · 30 min · pas de FC · 71 kcal |
| `3-marche-1h-vitesse-variable.tcx` | Vitesse qui change (2 → 4,5 km/h) et FC qui monte | 3,33 km · 60 min · FC moy. 102, max 118 · 158 kcal |
| `4-courte-5min.tcx` | Séance très courte | 0,21 km · 5 min · FC 88 · 9 kcal |

## Les voir dans Strava (à vérifier, je n'ai pas envoyé ces fichiers)
1. Va sur https://www.strava.com/upload/select (sur le site, pas dans l'app mobile) et glisse un fichier `.tcx`.
2. Choisis le type « Marche » et coche « Sur tapis » si Strava ne le fait pas seul.
3. **Attention : ça crée de vraies activités sur ton compte** (dates de 2026-11-21 à 13:00). Supprime-les ensuite
   (Strava → l'activité → ⋯ → Supprimer).

## Ce que tu devrais y voir (attentes, non vérifiées)
- Distance, durée, allure moyenne, vitesse, fréquence cardiaque (courbe + moyenne/max) et calories.
- **Pas de carte** : le fichier n'a pas de position GPS.
- D'après l'aide de Strava, les calories envoyées dans un fichier sont affichées telles quelles (Strava ne les recalcule que si le fichier n'en contient pas).
- L'allure d'une marche lente (≈ 19 min/km) peut paraître étrange selon l'affichage du type d'activité.

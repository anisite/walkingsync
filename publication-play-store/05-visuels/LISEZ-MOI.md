# 5. Visuels

Dossiers `fr/` et `en/` : mêmes fichiers dans chaque langue (l'interface montrée suit la langue de la fiche).

| Fichier | Dimensions | Où le mettre dans la Console |
|---|---|---|
| `icone-512.png` | 512 × 512 | Icône de l'appli |
| `feature-graphic-1024x500.png` | 1024 × 500 | Image de présentation |
| `01-seance-velo.png` | 1080 × 1920 | Captures d'écran du téléphone |
| `02-securite-fc.png` | 1080 × 1920 | Captures d'écran du téléphone |
| `03-paysage.png` | 1920 × 1080 | Captures d'écran du téléphone |

Exigences Google Play : 2 à 8 captures de téléphone (PNG ou JPEG, côté court d'au moins 320 px, côté long d'au plus 3840 px, rapport 16:9 ou 9:16), icône 512 × 512 en 32 bits, image de présentation 1024 × 500.

## À compléter si tu veux
- Les 3 captures existantes ont été prises **avant** le test de rampe, les séances de rameur guidées et la FC max Tanaka : elles montrent le vélo en séance. La fiche reste exacte, mais **ajoute 2 captures du rameur guidé et du test de rampe** pour montrer les nouveautés.
- Le script `playstore/capture.sh` prend les captures sur le téléphone relié, et `playstore/composer.py` les met en forme (mode « données simulées », sans donnée personnelle).
- Captures de tablette 7 et 10 pouces : facultatives (l'appli est conçue pour téléphone).

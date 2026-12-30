# Gaïa Translate Android 0.1.9-test — Loupe au-dessus du pouce + scroll synthétique

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : scroll synthétique toujours pas satisfaisant.

## Améliorations et corrections

- Loupe toujours entièrement au-dessus du pouce dans les deux modes ; réglage « Hauteur loupe au-dessus du pouce » 84–196 (défaut 132), persistant.
- Doigt en haut d'écran : cercle rétrécit et se décale latéralement au lieu de passer sous le doigt.
- Scroll synthétique amélioré (échantillons historiques, prédiction, fling extrapolé). Idées BrightControl/vitRemote consultées et réimplémentées, aucun code copié.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

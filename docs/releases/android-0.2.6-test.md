# Gaïa Translate Android 0.2.6-test — Opacité : composition SRC_OVER

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : diagnostic 100 affiché, loupe toujours semi-transparente volet minimisé.

## Améliorations et corrections

- Suppression du xfermode SRC (il remplaçait le fond opaque par l'alpha ~50 % des frames MediaProjection du S24 Ultra) ; composition SRC_OVER, disque de fond + image à la même opacité.
- Diagnostic temporaire sur la pastille minimisée (🔍100) et toast d'opacité.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

# Gaïa Translate Android 0.2.5-test — Opacité : audit + diagnostic

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : volet ouvert 100 %, volet minimisé environ 50 % visuellement.

## Améliorations et corrections

- Suppression de saveLayerAlpha, disque opaque puis bitmap SRC avec paint alpha = opacité choisie.
- Diagnostic visible dans le volet : version + opacité lue.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

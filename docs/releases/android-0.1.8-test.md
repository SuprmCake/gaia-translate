# Gaïa Translate Android 0.1.8-test — Correction maintien pastille Scroll natif

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : un peu mieux, mais loupe sous le pouce.

## Améliorations et corrections

- Cause du bug 0.1.7 : la capture masquait la pastille sous le doigt, Android envoyait ACTION_CANCEL et fermait la loupe. Pastille visible pendant la capture.
- Retour visuel immédiat, anneau vert quand la loupe est active, tolérance de glissement élargie, pastille au premier plan.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

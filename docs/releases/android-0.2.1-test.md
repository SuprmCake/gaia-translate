# Gaïa Translate Android 0.2.1-test — Scroll volet minimisé corrigé

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : fonctionne très bien.

## Améliorations et corrections

- Cause 0.2.0 : setMotionEventSources(SOURCE_TOUCHSCREEN) consommait le tactile et pouvait avaler le geste rejoué ; source remise à 0.
- Glisser délégué au pipeline tactile natif (TouchInteractionController), maintien = loupe au-dessus du pouce, pincement zoom conservé.
- Moteur GitHub en secours si délégation non confirmée sous 150 ms ; repli automatique ancien chemin si interception impossible ; diagnostic discret dans le volet.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

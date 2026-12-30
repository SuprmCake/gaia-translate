# Gaïa Translate Android 0.2.0-test — Moteur de gestes GitHub intégré

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : « mille fois mieux », mais scroll impossible dès le volet minimisé.

## Améliorations et corrections

- Code GitHub réellement intégré et adapté (licences MIT conservées) : BrightControl (Giovanni Lupo) pour le doigt synthétique continu, vitRemote (Vũ Đình Việt) pour la pompe tactile temps réel.
- Architecture Appui partout volet minimisé : interception du vrai flux tactile, overlay non tactile, rejeu en doigt synthétique continu.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

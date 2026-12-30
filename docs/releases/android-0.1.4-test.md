# Gaïa Translate Android 0.1.4-test — Loupe : scroll + maintien, sans viseur

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : « très bien ». Play Protect bloque l'installation à cause du service d'accessibilité.

## Améliorations et corrections

- Viseur central retiré.
- Workflow : glisser = défiler le webtoon, rester appuyé le délai choisi (défaut 0,6 s) = loupe, relâcher = re-défiler.
- Scroll transmis par service d'accessibilité (gestes uniquement, ne lit pas le contenu des applications).

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

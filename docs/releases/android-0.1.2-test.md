# Gaïa Translate Android 0.1.2-test — Mode Live + appui long bulle

- **Date :** 29 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée et fonctionnelle sur Galaxy S24 Ultra le 29 décembre 2026.

## Améliorations et corrections

- Mode Live léger sans IA locale : cadre non tactile, capture toutes les 1,5 s, OCR seulement si l'image change, traduction seulement si le texte change, arrêt auto après 15 min.
- Menu bulle : Traduire une zone / Mode Live / Éteindre la bulle ; appui long sur la bulle = éteindre.
- Badge moteur affiché (ex. EN → FR · Google Translate).
- Limites : OCR latin uniquement, traduction en ligne (réseau requis).

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

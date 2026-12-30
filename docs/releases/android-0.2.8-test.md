# Gaïa Translate Android 0.2.8-test — Opacité : alpha appliqué une seule fois (groupe opaque)

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : toujours transparente volet minimisé ; Mika propose une échelle jusqu’à 200 %.

## Améliorations et corrections

- Audit du mapping % → alpha : formule exacte (100 % → 255, 40 % → 102), mais alpha appliqué deux fois dans la vraie loupe (disque de fond + image SRC_OVER), soit un alpha effectif de 2A−A² au lieu de A.
- Loupe composée comme un groupe opaque unique hors écran (fond blanc alpha 255 + image paint alpha 255, `hasAlpha=false`) ; alpha utilisateur appliqué exactement une fois au dessin du groupe. À 100 %, aucun fantôme, volet minimisé compris.
- Capture : suppression de la déprémultiplication 0.2.7 ; RGB conservés tels que capturés, alpha forcé à 255.
- Test interne du mapping (`LensOpacityTest`) : 40 % → 102, 50 % → 128, 100 % → 255 vérifiés.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`, réactiver Play Protect juste après l'installation. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

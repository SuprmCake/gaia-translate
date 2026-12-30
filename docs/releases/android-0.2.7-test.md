# Gaïa Translate Android 0.2.7-test — Opacité : fenêtre forcée + capture déprémultipliée

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Testée : baisser l'opacité au maximum montre une différence, 100 % est mieux mais toujours un fantôme volet minimisé.

## Améliorations et corrections

- Alpha fenêtre/vue de la loupe forcés à 1 à chaque mise à jour, dimAmount 0, pas de couche matérielle.
- Capture déprémultipliée : les frames MediaProjection du S24 Ultra arrivent avec alpha ~50 % et RGB prémultipliés ; RGB restaurés avant alpha opaque, loupe non délavée à 100 %.
- Pastille minimisée revenue à 🔍 (diagnostic retiré), toast conservé.
- Vérification : le code GitHub BrightControl/vitRemote intégré ne contient aucun alpha/dim/fenêtre overlay, uniquement des gestes d'accessibilité.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

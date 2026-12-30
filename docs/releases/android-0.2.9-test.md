# Gaïa Translate Android 0.2.9-test — Opacité renforcée 40–200 % (passes multiples)

- **Date :** 30 décembre 2026
- **Statut :** version de test (APK hors Play Store), pas encore une Release publique.
- **Test réel :** Non testée sur téléphone réel avant livraison ; S24 Ultra juge, surtout volet minimisé à 200 %.

## Améliorations et corrections

- Échelle d’opacité de la loupe étendue à **40–200 %** par pas de 5 %, défaut **200 %**, à la demande de Mika après le fantôme persistant à 100 % en 0.2.8.
- Explication honnête : l’alpha Android ne dépasse pas **255**. Au-dessus de 100 %, ce n’est donc pas un alpha de 300 ou 510 : le groupe loupe est dessiné en **plusieurs passes** (2 passes jusqu’à 135 %, 3 jusqu’à 165 %, 4 jusqu’à 200 %), ce qui accumule l’alpha effectif si la capture/composition arrive semi-transparente. Disque de fond opaque direct dès 100 %, contraste très léger au-dessus de 100 % (×1,10 maximum) pour compenser sans dégrader le texte.
- Migration du réglage : ancien **100 % → 200 %** ; choix inférieur conservé ; nouveau choix ensuite respecté sans remigration.

## Installation

APK à installer par-dessus la version précédente (même signature). Play Protect peut bloquer les versions déclarant le service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`, réactiver Play Protect juste après l'installation. L'APK sera joint à la GitHub Release au passage en public, avec son SHA256.

# Gaïa Translate Android 0.3.0-test — 30 décembre 2026

Version de test hors Play Store, pas encore de Release publique. Installation par-dessus la 0.2.9 (versionCode 21, même signature). Play Protect peut bloquer à cause du service d'accessibilité : procédure dans `docs/INSTALLATION-ANDROID.md`, réactiver Play Protect juste après l'installation. APK + SHA256 joints à la Release au passage en public.

## Correction

- **Vraie cause du fantôme d'opacité** : depuis Android 12, une fenêtre `TYPE_APPLICATION_OVERLAY` avec `FLAG_NOT_TOUCHABLE` est plafonnée à 0,8 d'alpha par WindowManager (protection anti-tapjacking), quel que soit `LayoutParams.alpha`. La fenêtre loupe minimisée/interceptée et Scroll natif porte ce flag pour laisser passer le scroll : toute la loupe était composée à 80 %, page visible en fantôme à tous les réglages (100 % et 200 % compris). Volet ouvert, fenêtre tactile : aucun plafond, loupe opaque.
- Fenêtre loupe tactile pendant l'affichage de la loupe ou de l'aperçu, retour automatique au mode par défaut à la fermeture pour rescroller. Échelle d'opacité 40–200 % conservée ; 100 % = opaque réel.

## Statut de test

**Testée et validée sur Samsung Galaxy S24 Ultra le 30 décembre 2026** : Mika confirme « C'est bon ça fonctionne parfaitement » (loupe opaque volet minimisé, scroll repris après relâchement). 0.2.9, elle, gardait le fantôme.

# Contribuer à Gaïa Translate

Merci pour l'intérêt porté au projet. Gaïa Translate est une adaptation française, basée sur [SnapTranslate](https://github.com/ttamng97/SnapTranslate) de ttamng97 (licence MIT, voir [LICENSE](LICENSE)).

## Avant de commencer

- Lisez le [README](README.md), notamment les limites connues : Windows d'abord, Android expérimental et incomplet dans ce dépôt.
- Pour un bug, ouvrez une issue avec le modèle prévu, sans clé API ni capture personnelle.
- Pour une fonctionnalité, décrivez le besoin concret avant de coder une grosse modification.

## Règles simples

- Interface et documentation visibles : en français.
- Aucun secret dans le code, les tests, les captures ou les issues : pas de clé API, mot de passe, token ou donnée personnelle.
- Conservez le crédit SnapTranslate / ttamng97 et le fichier LICENSE.
- Gardez le badge moteur honnête : l'utilisateur doit toujours voir quel moteur a traduit, ou pourquoi il a échoué. Pas de repli silencieux.
- Alt+T reste une traduction rapide sans IA locale, sauf discussion préalable dans une issue.
- Testez ce que vous modifiez : au minimum la syntaxe Python (`python -m compileall app main.py tests`) et, si possible, le raccourci concerné sous Windows.

## Pull requests

- Une pull request = un sujet.
- Expliquez le problème, le changement, et comment vous l'avez testé.
- Signalez les limites restantes au lieu de les masquer.

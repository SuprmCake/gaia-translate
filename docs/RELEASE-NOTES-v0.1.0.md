# Gaïa Translate v0.1.0 — brouillon de notes de version

Première version publique envisagée. **Brouillon** : ne pas publier tant que la [checklist de publication](../RELEASE-CHECKLIST.md) n'est pas terminée.

## Nouveautés

- Traducteur d'écran Windows en français, basé sur SnapTranslate (licence MIT, crédit ttamng97).
- **Alt+X** : sélectionner une zone et traduire dans une bulle.
- **Alt+W** : cadre Live qui retraduit quand le texte change.
- **Alt+Z** : traduction par-dessus le texte d'origine.
- **Alt+C** : OCR, copie du texte reconnu.
- **Alt+T** : traduire sa propre réponse français → anglais sur place, sans IA locale.
- **IA vision locale** Ollama (`qwen2.5vl:7b`) pour Alt+X et Live, avec secours OCR + traduction classique.
- **Badge moteur** : on voit toujours quel moteur a réellement traduit, ou pourquoi il a échoué.
- Nettoyage Discord : pseudo, heure et dates seules retirés avant traduction.

## Installation

Windows 10/11, Python 3.10+ : `installer.bat`, puis `lancer.bat`. IA vision locale optionnelle via `installer-ia-locale.bat`.

## Limites connues

- Windows d'abord ; Android expérimental et incomplet dans ce dépôt.
- Exécutable local non signé : avertissement Defender/SmartScreen possible.
- Les moteurs de secours en ligne reçoivent le texte reconnu ; l'IA vision locale traite l'image sur la machine.

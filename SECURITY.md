# Sécurité

Gaïa Translate capture des zones d'écran, lit du texte (OCR ou IA vision locale) et peut envoyer du texte reconnu à des services de traduction tiers selon le moteur choisi. Merci de traiter les signalements de sécurité avec prudence.

## Signaler un problème de sécurité

- N'ouvrez pas d'issue publique contenant une clé API, un mot de passe, une capture d'écran personnelle ou des données privées.
- Si GitHub propose les *private vulnerability reports* sur ce dépôt, utilisez-les en priorité.
- Sinon, ouvrez une issue publique **sans détail sensible** (« problème de sécurité potentiel, merci de me contacter ») et attendez un canal privé avant d'envoyer les détails.
- Décrivez : version ou commit, Windows/Android, étapes de reproduction, impact estimé, et captures expurgées si nécessaire.

## Bonnes pratiques pour les utilisateurs

- Ne collez jamais votre clé API dans une issue, une capture ou un fichier du dépôt. La clé se renseigne uniquement localement dans les Réglages.
- Ne sélectionnez pas de zones contenant mots de passe, codes de validation, données bancaires ou documents confidentiels si vous utilisez un moteur de traduction en ligne.
- L'IA vision locale (Ollama, `localhost`) traite l'image sur votre machine ; les moteurs en ligne reçoivent le texte reconnu.
- Téléchargez Gaïa Translate uniquement depuis ce dépôt. Un exécutable fabriqué localement avec `creer-exe.bat` n'est pas signé : Windows Defender peut afficher un avertissement.

## Périmètre

Les problèmes dans les services tiers (Google Translate, MyMemory, Groq, Ollama, modèles téléchargés) relèvent de leurs éditeurs respectifs ; signalez ici uniquement ce qui concerne le code de Gaïa Translate.

# Checklist de publication — Gaïa Translate

> Le dépôt reste **privé** jusqu'au feu vert final du propriétaire. Ne pas passer en public automatiquement, ne pas créer de Release avant ce feu vert.

## 1. E-mail privé GitHub (réglé)

- [x] Options **Keep my email addresses private** et **Block command line pushes that expose my email** activées le 30 décembre 2026 ; commit test vérifié le 30 décembre 2026 : auteur et committer en `329238877+SuprmCake@users.noreply.github.com`.
- **Règle permanente (30 décembre 2026) : l'adresse GitHub noreply ci-dessus est utilisée pour tout** — identité Git locale/globale du workspace (`user.name = SuprmCake`, `user.email = 329238877+SuprmCake@users.noreply.github.com`) et tous les futurs pushes vers les dépôts SuprmCake. Ne jamais committer/pousser avec une adresse personnelle. L'historique existant n'est pas réécrit sans décision explicite du propriétaire (voir options ci-dessous).

- [x] **Historique réécrit le 30 décembre 2026** avec l'accord du propriétaire : auteur et committer de tous les commits en `SuprmCake / 329238877+SuprmCake@users.noreply.github.com`, arbre final identique, vérifié par API. Les anciens objets peuvent rester accessibles par SHA direct un temps côté GitHub ; l'historique de branche est propre.

## 2. Captures (optionnel, ajoutables plus tard)

Décision du propriétaire (30 décembre 2026) : les captures ne sont **pas obligatoires** avant publication et pourront être ajoutées après coup. Voir [`docs/captures/LISEZ-MOI.md`](docs/captures/LISEZ-MOI.md) pour les 5 captures réelles envisagées, expurgées, à insérer ensuite dans le README.

## 3. Android — testé sur S24 Ultra, APK en Releases au passage public

- [x] **Testé et fonctionnel sur Samsung Galaxy S24 Ultra** : `0.1.2-test` le 29 décembre 2026 (ouverture, bulle, zone, Live léger, appui long) et **loupe webtoon `0.3.0-test` validée le 30 décembre 2026** (« ça fonctionne parfaitement » : scroll, maintien loupe opaque au-dessus du pouce, relâchement, rescroll). Sans IA locale : OCR latin uniquement, Google Translate puis MyMemory, badge moteur.
- Code Android intégré au dépôt (`android/`, versionName `0.3.0-test`, versionCode 21). **L'APK binaire n'est pas stocké dans le dépôt.**
- **Décision du propriétaire (29 décembre 2026) : attendre la publication publique pour la Release APK.** Ne pas créer de Release tant que le dépôt est privé. Au passage en public : publier l'APK dans les **GitHub Releases** (application non référencée sur le Play Store), avec son empreinte **SHA256** dans les notes de la Release.
- Procédure d'installation hors Play Store rédigée : [`docs/INSTALLATION-ANDROID.md`](docs/INSTALLATION-ANDROID.md) (téléchargement depuis les Releases, autorisation « applications inconnues » par source, avertissement Play Protect, superposition/notifications/capture d'écran, vérification SHA256, retrait de l'autorisation après installation, désinstallation).
- `android/gradle/wrapper/gradle-wrapper.jar` (binaire) n'est pas inclus dans l'envoi texte du dépôt ; `gradlew` ne fonctionne donc pas tel quel depuis un clone. Restauration possible sans binaire dans le dépôt, au choix :
  1. Installer Gradle 8.11.1 localement, puis dans `android/` : `gradle wrapper --gradle-version 8.11.1` régénère `gradle-wrapper.jar`.
  2. Ou récupérer le jar depuis la distribution officielle Gradle 8.11.1 (`services.gradle.org`) et le placer dans `android/gradle/wrapper/`.
  3. Vérifier ensuite : `cd android && ./gradlew --version` (Windows : `gradlew.bat --version`).
- Avant la Release publique : recompiler proprement (Gradle), retester l'APK de release sur le S24 Ultra, publier le SHA256 correspondant au fichier exact déposé dans la Release.

## 4. Test d'installation fraîche Windows (non testé, noté tel quel)

**État au 30 décembre 2026 : installation fraîche Windows pas encore testée.** C'est indiqué dans le README. À valider un jour sur un Windows propre ou une session neuve, sans l'environnement de développement :

- [ ] Cloner/télécharger le dépôt, double-cliquer `installer.bat` : termine sans erreur.
- [ ] `lancer.bat` : icône près de l'horloge, menu en français.
- [ ] Alt+X sur un texte anglais : bulle + badge moteur.
- [ ] Alt+W Live sur des sous-titres : mise à jour quand le texte change.
- [ ] Alt+Z par-dessus, Alt+C OCR copier, Alt+T réponse FR → EN.
- [ ] Sans Ollama : secours OCR + traduction classique, badge explicite.
- [ ] Avec `installer-ia-locale.bat` : Ollama + `qwen2.5vl:7b`, badge « IA vision locale ».
- [ ] Réglages : aucune clé pré-remplie, langue cible français par défaut.
- [ ] `creer-exe.bat` (optionnel) : `.exe` fabriqué, avertissement Defender/SmartScreen noté tel quel.
- [ ] Fermeture propre, pas de processus fantôme, redémarrage OK.

## 5. Réglages GitHub (faits en privé quand l'API le permet)

- Description : « Traducteur d'écran Windows et Android en français : Alt+X, cadre Live, loupe webtoon, IA vision locale Ollama. Basé sur SnapTranslate (MIT). »
- Topics : `windows`, `android`, `ocr`, `translation`, `screen-translator`, `ollama`, `pyside6`, `french`, `manga`, `discord`.
- Issues : modèles présents dans `.github/ISSUE_TEMPLATE/` (bug, feature) et modèle de PR ; activation des issues et des *private vulnerability reports* à vérifier au passage public si l'API du jeton ne le permet pas en privé.
- Release `v0.1.0` : **pas avant le feu vert public du propriétaire** ; notes dans [`docs/RELEASE-NOTES-v0.1.0.md`](docs/RELEASE-NOTES-v0.1.0.md), y joindre l'APK Android 0.3.0-test et son SHA256.

## 6. Audit final avant public (fait le 30 décembre 2026, dépôt privé)

- [x] Aucun secret, clé, token, e-mail personnel, chemin local ou donnée personnelle détecté dans les fichiers du dépôt (scan motifs secrets/e-mails/chemins/téléphones ; seule l'adresse noreply GitHub apparaît).
- [x] Licence MIT et crédit SnapTranslate / ttamng97 présents (`LICENSE` conservée, README) ; licences tierces Android BrightControl et vitRemote dans `third_party_licenses/`.
- [x] README cohérent : raccourcis Alt+X/W/Z/C/T, moteurs et badge, confidentialité, limites, Android 0.3.0-test validée S24 Ultra, installation fraîche Windows notée non testée, captures optionnelles plus tard.
- [x] Décision e-mail/historique prise et appliquée : historique réécrit en noreply le 30 décembre 2026.
- [x] Captures : non obligatoires, ajoutables plus tard (décision propriétaire 30 décembre 2026).
- [ ] Feu vert final du propriétaire pour passage en public + Release APK/SHA256.

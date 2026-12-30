# Checklist de publication — Gaïa Translate

> Le dépôt reste **privé** tant que toutes les cases « bloquantes » ne sont pas cochées par le propriétaire. Ne pas passer en public automatiquement.

## 1. E-mail privé GitHub (bloquant)

- [x] Options **Keep my email addresses private** et **Block command line pushes that expose my email** activées le 30 décembre 2026 ; commit test vérifié le 30 décembre 2026 : auteur et committer en `329238877+SuprmCake@users.noreply.github.com`.
- **Règle permanente (30 décembre 2026) : l'adresse GitHub noreply ci-dessus est utilisée pour tout** — identité Git locale/globale du workspace (`user.name = SuprmCake`, `user.email = 329238877+SuprmCake@users.noreply.github.com`) et tous les futurs pushes vers les dépôts SuprmCake. Ne jamais committer/pousser avec une adresse personnelle. L'historique existant n'est pas réécrit sans décision explicite du propriétaire (voir options ci-dessous).

Les commits existants portent l'adresse e-mail du compte GitHub comme auteur. En public, elle devient visible dans l'historique.

1. GitHub → photo de profil → **Settings** → **Emails**.
2. Cocher **Keep my email addresses private**.
3. Cocher aussi **Block command line pushes that expose my email** (recommandé).
4. Copier l'adresse `…@users.noreply.github.com` affichée et l'utiliser pour les futurs commits locaux : `git config user.email "…@users.noreply.github.com"`.
5. Décision historique existant (à trancher par le propriétaire, **non faite ici**) :
   - **Option A — accepter** : l'adresse reste visible dans les anciens commits une fois public. Simple, irréversible après exposition.
   - **Option B — réécrire l'historique** avant passage public (nouveau dépôt propre ou `git filter-repo`), puis forcer la mise à jour. À faire uniquement en privé, avant toute exposition.
   - **Option C — repartir d'un dépôt neuf** avec un seul commit initial sous l'adresse noreply. Le plus propre si l'historique actuel n'a pas de valeur.

## 2. Captures (bloquant pour une vitrine propre)

Voir [`docs/captures/LISEZ-MOI.md`](docs/captures/LISEZ-MOI.md) : 5 captures réelles attendues, expurgées. Puis les insérer dans le README.

## 3. Android — testé sur S24 Ultra, APK en Releases au passage public

- [x] **Testé et fonctionnel sur Samsung Galaxy S24 Ultra** : `0.1.2-test` le 29 décembre 2026 (ouverture, bulle, zone, Live léger, appui long) et **loupe webtoon `0.3.0-test` validée le 30 décembre 2026** (« ça fonctionne parfaitement » : scroll, maintien loupe opaque au-dessus du pouce, relâchement, rescroll). Sans IA locale : OCR latin uniquement, Google Translate puis MyMemory, badge moteur.
- Code Android intégré au dépôt (`android/`, versionName `0.1.2-test`). **L'APK binaire n'est pas stocké dans le dépôt.**
- **Décision du propriétaire (29 décembre 2026) : attendre la publication publique pour la Release APK.** Ne pas créer de Release tant que le dépôt est privé. Au passage en public : publier l'APK dans les **GitHub Releases** (application non référencée sur le Play Store), avec son empreinte **SHA256** dans les notes de la Release.
- Procédure d'installation hors Play Store rédigée : [`docs/INSTALLATION-ANDROID.md`](docs/INSTALLATION-ANDROID.md) (téléchargement depuis les Releases, autorisation « applications inconnues » par source, avertissement Play Protect, superposition/notifications/capture d'écran, vérification SHA256, retrait de l'autorisation après installation, désinstallation).
- `android/gradle/wrapper/gradle-wrapper.jar` (binaire) n'est pas inclus dans l'envoi texte du dépôt ; `gradlew` ne fonctionne donc pas tel quel depuis un clone. Restauration possible sans binaire dans le dépôt, au choix :
  1. Installer Gradle 8.11.1 localement, puis dans `android/` : `gradle wrapper --gradle-version 8.11.1` régénère `gradle-wrapper.jar`.
  2. Ou récupérer le jar depuis la distribution officielle Gradle 8.11.1 (`services.gradle.org`) et le placer dans `android/gradle/wrapper/`.
  3. Vérifier ensuite : `cd android && ./gradlew --version` (Windows : `gradlew.bat --version`).
- Avant la Release publique : recompiler proprement (Gradle), retester l'APK de release sur le S24 Ultra, publier le SHA256 correspondant au fichier exact déposé dans la Release.

## 4. Test d'installation fraîche Windows (bloquant)

Sur un Windows propre ou une session neuve, sans l'environnement de développement :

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

## 5. Réglages GitHub au passage public

- Description suggérée : « Traducteur d'écran Windows en français : Alt+X, cadre Live, traduction par-dessus, IA vision locale Ollama. Basé sur SnapTranslate (MIT). »
- Topics suggérés : `windows`, `ocr`, `translation`, `screen-translator`, `ollama`, `pyside6`, `french`, `manga`, `discord`.
- Activer les *private vulnerability reports* si disponible (Settings → Security).
- Vérifier que les issues sont ouvertes et que les modèles d'issues s'affichent.
- Créer la release `v0.1.0` avec les notes de [`docs/RELEASE-NOTES-v0.1.0.md`](docs/RELEASE-NOTES-v0.1.0.md), y joindre l'APK Android et son SHA256 (voir section 3 ; pas de Release avant le passage en public).

## 6. Audit final avant public

- [ ] Aucun secret, clé, token, e-mail, chemin local, donnée personnelle dans les fichiers.
- [ ] Licence MIT et crédit SnapTranslate / ttamng97 présents.
- [ ] README cohérent : raccourcis, moteurs, confidentialité, limites.
- [ ] Décision e-mail/historique prise (section 1).
- [ ] Captures réelles en place (section 2).

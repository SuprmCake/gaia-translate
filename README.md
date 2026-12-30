# Gaïa Translate

**Gaïa Translate** est un traducteur d'écran en français, pour **Windows** et **Android**. Il permet de sélectionner une zone de l'écran — bulle de manga/manhwa, message Discord, sous-titres, texte dans un jeu ou une application — et d'afficher la traduction dans une petite bulle, sans enregistrer de capture d'écran sur le disque.

Il est **basé sur [SnapTranslate](https://github.com/ttamng97/SnapTranslate)**, créé par **ttamng97**, et distribué sous **licence MIT** (voir [LICENSE](LICENSE), conservée telle quelle). Merci à l'auteur d'origine pour la base : sélection de zone, cadre Live, traduction par-dessus, OCR et icône près de l'horloge Windows.

## Captures d'écran

Captures réelles à ajouter plus tard (aucune capture inventée ici) : bulle Alt+X avec badge moteur, cadre Live Alt+W, traduction par-dessus Alt+Z, réglages en français sans clé API visible, icône près de l'horloge Windows. Elles ne sont pas obligatoires pour publier le dépôt et pourront être ajoutées après coup, en masquant pseudos, messages privés et toute donnée personnelle. Consignes : [`docs/captures/LISEZ-MOI.md`](docs/captures/LISEZ-MOI.md).

## Raccourcis clavier

| Raccourci | Fonction |
|---|---|
| **Alt+X** | Sélectionner une zone et traduire (bulle de résultat) |
| **Alt+W** | Cadre **Live** : placer un cadre sur le texte, la traduction se met à jour quand le texte change |
| **Alt+Z** | Traduire **par-dessus** le texte d'origine, directement à l'écran |
| **Alt+C** | OCR : copier le texte reconnu dans le presse-papiers, sans traduire |
| **Alt+T** | Traduire sa propre réponse : écrire en français, sélectionner le texte, **Alt+T** le traduit en anglais et le remplace sur place |

Pendant une sélection, **Espace** gèle l'écran pour capturer un texte qui défile (sous-titres, par exemple).

## Moteurs de traduction et badge moteur

La bulle et le cadre Live affichent toujours un **badge moteur** indiquant ce qui a réellement traduit, par exemple `IA vision locale`, `RapidOCR · Google Translate`, ou la raison de l'échec si un moteur n'a pas répondu. Pas de repli silencieux : on voit quel moteur a travaillé.

- **Alt+X et Live (Alt+W)** : **IA vision locale** via [Ollama](https://ollama.com) avec le modèle **`qwen2.5vl:7b`**, qui lit directement l'image de la zone sélectionnée (utile pour les bulles de manga/manhwa et les messages Discord, où il ignore pseudos, horaires et décor). Si la vision locale échoue, secours OCR local + traduction classique, avec le badge qui l'indique.
- **Alt+T (écriture)** : traduction rapide **sans IA locale**, français → anglais forcé, pour répondre vite dans un chat.
- Une clé API IA gratuite peut être renseignée **localement dans les Réglages** pour la traduction de texte ; elle reste sur la machine de l'utilisateur. **Aucune clé n'est présente dans ce dépôt.**

Le nettoyage Discord retire le pseudo et l'heure en début de ligne ainsi que les dates seules avant traduction. Pour un meilleur résultat, cadrer surtout le texte, sans les avatars.


## Version Android

Bulle flottante par-dessus les autres applications, traduction d'une zone et **mode Live léger** (le cadre retraduit quand le texte change), **sans IA locale** pour rester léger sur téléphone : OCR local **latin uniquement**, traduction en ligne **Google Translate** puis **MyMemory** en secours, badge moteur affiché. Appui long sur la bulle (~0,6 s) pour l'éteindre sans retourner dans l'application.

- **Testée et fonctionnelle sur un Samsung Galaxy S24 Ultra** : `0.1.2-test` le 29 décembre 2026, puis **loupe webtoon `0.3.0-test` validée le 30 décembre 2026** (« ça fonctionne parfaitement »).
- L'application n'est **pas référencée sur le Google Play Store**. L'APK officiel sera publié dans les **GitHub Releases** de ce dépôt au passage en public ; il n'est pas stocké dans l'arborescence du dépôt.
- Procédure complète d'installation hors Play Store (autorisation par source, avertissement Play Protect, superposition/notifications/capture d'écran, vérification SHA256, retrait de l'autorisation, désinstallation) : [`docs/INSTALLATION-ANDROID.md`](docs/INSTALLATION-ANDROID.md).
- Limites Android : OCR latin uniquement, réseau requis, qualité Google/MyMemory (pas l'IA vision Windows), cadre Live fixe si la page défile.

## Installation (Windows)

> **État de test : l'installation fraîche Windows n'a pas encore été testée** sur un Windows propre ou une session neuve. La version Windows est utilisée et fonctionnelle sur la machine de développement ; le parcours d'installation depuis zéro (avec et sans Ollama) reste à valider.

Prérequis : Windows 10/11 et Python 3.10 ou plus récent.

1. Double-cliquer **`installer.bat`** (crée l'environnement Python local et installe les dépendances).
2. Pour l'IA vision locale : double-cliquer **`installer-ia-locale.bat`** (installe Ollama et télécharge le modèle `qwen2.5vl:7b`).
3. Double-cliquer **`lancer.bat`** : Gaïa Translate démarre discrètement, avec son icône près de l'horloge Windows.

Langue cible par défaut : **français** ; langue source par défaut : **anglais** (détection possible dans les Réglages).

## Créer un exécutable

Double-cliquer **`creer-exe.bat`** : il fabrique `dist\GaiaTranslate.exe` avec PyInstaller. C'est un confort de lancement, pas une amélioration de la traduction. Ollama et le modèle `qwen2.5vl:7b` restent installés séparément sur la machine.

## Confidentialité

- Les zones sélectionnées sont traitées en mémoire vive et ne sont pas enregistrées comme images sur le disque.
- L'IA vision locale tourne sur la machine (Ollama, `localhost`) : l'image ne part pas sur Internet pour ce moteur.
- Les moteurs de secours en ligne (traduction classique, ou IA texte si une clé est renseignée) ne reçoivent que le texte reconnu.
- Les fenêtres protégées contre la capture (DRM, applications bancaires, etc.) apparaissent en noir : Gaïa Translate le signale et ne contourne aucune protection.

## Limites connues

- **Windows d'abord** : c'est la version utilisée et testée au quotidien.
- **Android testé sur un seul appareil** : fonctionnel sur Samsung Galaxy S24 Ultra (`0.1.2-test` le 29 décembre 2026, loupe `0.3.0-test` validée le 30 décembre 2026) ; autres téléphones non testés. Le fichier binaire `android/gradle/wrapper/gradle-wrapper.jar` n'est pas inclus dans ce dépôt ; le régénérer avec Gradle 8.11.1 pour compiler depuis un clone (voir `RELEASE-CHECKLIST.md`).
- **Ollama optionnel** : l'IA vision locale demande l'installation d'Ollama et le téléchargement du modèle `qwen2.5vl:7b` (plusieurs gigaoctets, carte graphique recommandée). Sans elle, le secours OCR + traduction classique reste disponible.
- **Alt+T sans IA locale** : volontairement rapide, français → anglais, via traduction classique.
- **Exécutable non signé** : `creer-exe.bat` fabrique un `.exe` local non signé ; Windows Defender / SmartScreen peuvent afficher un avertissement. Ne lancez un exécutable que si vous l'avez fabriqué vous-même depuis ce code ou téléchargé depuis ce dépôt officiel.
- **Qualité variable** : OCR et traduction dépendent de la netteté du texte, de la police, du contraste et du moteur. Cadrer surtout le texte, sans avatars ni décor, améliore le résultat.
- **Noms internes hérités** : certains noms de classes, packages Android et anciens lanceurs `Run_SnapTranslate*` conservent le nom SnapTranslate pour ne pas casser le code d'origine ; le nom affiché à l'utilisateur est Gaïa Translate.

## Services tiers et confidentialité des captures

- **IA vision locale (Ollama, `localhost`)** : l'image de la zone sélectionnée est traitée sur votre machine.
- **Traduction classique en ligne** (secours et Alt+T) : le **texte reconnu** peut être envoyé à Google Translate ou MyMemory selon disponibilité. N'y envoyez pas de texte confidentiel.
- **IA texte optionnelle** : si vous renseignez une clé API dans les Réglages, le texte reconnu peut être envoyé au fournisseur configuré (par défaut une API compatible Groq). La clé reste stockée localement ; ne la partagez jamais.
- **Synthèse vocale** : la lecture à voix haute peut utiliser un service en ligne selon la langue.
- Les captures de zone sont traitées en mémoire vive et ne sont pas enregistrées comme images sur le disque par Gaïa Translate. L'historique local, s'il est activé, ne conserve que du texte sur votre machine.

Voir aussi [SECURITY.md](SECURITY.md) pour signaler un problème sans exposer de données sensibles.

## Structure du dépôt

- `app/` : application Windows (interface PySide6/Qt, OCR, traduction, raccourcis).
- `main.py` : point d'entrée.
- `installer.bat`, `lancer.bat`, `installer-ia-locale.bat`, `creer-exe.bat` : installation, lancement et fabrication de l'exécutable.
- `android/` : application Android (bulle flottante, mode Live léger sans IA, appui long pour éteindre la bulle), testée sur Galaxy S24 Ultra ; le binaire `gradle-wrapper.jar` n'est pas inclus, le régénérer avec Gradle 8.11.1. Installation hors Play Store : [`docs/INSTALLATION-ANDROID.md`](docs/INSTALLATION-ANDROID.md).
- `tests/` : tests automatisés.
- `SECURITY.md`, `CONTRIBUTING.md`, `CHANGELOG.md` : sécurité, contribution et journal des changements.
- `RELEASE-CHECKLIST.md` et `docs/` : checklist de publication, captures attendues et brouillon de notes de version.
- `LISEZ-MOI-GAIA.txt` et `LISEZ-MOI-IA-LOCALE.txt` : aide-mémoire d'installation.

## Licence et crédit

Basé sur **SnapTranslate** de **ttamng97**, sous licence **MIT**. Le fichier [LICENSE](LICENSE) d'origine est conservé, comme l'exige la licence. Les adaptations Gaïa Translate (interface française, IA vision locale Ollama, Alt+T, badge moteur, nettoyage Discord) sont ajoutées par-dessus cette base.

# Gaïa Translate

**Gaïa Translate** est un traducteur d'écran pour Windows, en français. Il permet de sélectionner une zone de l'écran — bulle de manga/manhwa, message Discord, sous-titres, texte dans un jeu ou une application — et d'afficher la traduction dans une petite bulle, sans enregistrer de capture d'écran sur le disque.

Il est **basé sur [SnapTranslate](https://github.com/ttamng97/SnapTranslate)**, créé par **ttamng97**, et distribué sous **licence MIT** (voir [LICENSE](LICENSE), conservée telle quelle). Merci à l'auteur d'origine pour la base : sélection de zone, cadre Live, traduction par-dessus, OCR et icône près de l'horloge Windows.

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

## Installation (Windows)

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

## Structure du dépôt

- `app/` : application Windows (interface PySide6/Qt, OCR, traduction, raccourcis).
- `main.py` : point d'entrée.
- `installer.bat`, `lancer.bat`, `installer-ia-locale.bat`, `creer-exe.bat` : installation, lancement et fabrication de l'exécutable.
- `android/` : code Android hérité de SnapTranslate, interface traduite en français ; ce n'est pas la version utilisée au quotidien (le fichier binaire `gradle-wrapper.jar` n'est pas inclus dans ce dépôt, la compilation Android n'y est donc pas complète telle quelle).
- `tests/` : tests automatisés.
- `LISEZ-MOI-GAIA.txt` et `LISEZ-MOI-IA-LOCALE.txt` : aide-mémoire d'installation.

## Licence et crédit

Basé sur **SnapTranslate** de **ttamng97**, sous licence **MIT**. Le fichier [LICENSE](LICENSE) d'origine est conservé, comme l'exige la licence. Les adaptations Gaïa Translate (interface française, IA vision locale Ollama, Alt+T, badge moteur, nettoyage Discord) sont ajoutées par-dessus cette base.

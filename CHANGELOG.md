# Journal des changements

## Non publié — préparation publique

- README vitrine en français : présentation, raccourcis, moteurs, confidentialité, limites connues et captures à ajouter.
- Ajout de `SECURITY.md`, `CONTRIBUTING.md`, modèles d'issues et de pull request.
- `.gitignore` renforcé (environnements, builds, exécutables, bases locales, fichiers d'environnement).
- Audit de publication : aucun secret, e-mail, chemin local ou donnée personnelle détecté dans les fichiers du dépôt.
- Finitions avant publication : `RELEASE-CHECKLIST.md` (e-mail privé GitHub, décision historique, Android expérimental, test d'installation fraîche), `docs/captures/` (captures réelles attendues, aucune fausse capture) et brouillon de notes `v0.1.0`. Dépôt toujours privé.

## Version française Gaïa Translate

- Interface Windows traduite en français, langue cible français et source anglais par défaut.
- IA vision locale Ollama (`qwen2.5vl:7b`) pour Alt+X et le cadre Live, avec secours OCR + traduction classique.
- Badge moteur dans la bulle et le cadre Live : moteur réellement utilisé ou raison de l'échec, sans repli silencieux.
- Alt+T : traduction rapide de sa propre réponse, français → anglais, sans IA locale.
- Nettoyage Discord : pseudo, heure et dates seules retirés avant traduction.
- Scripts `installer.bat`, `installer-ia-locale.bat`, `lancer.bat` et `creer-exe.bat`.

## Base

- Basé sur SnapTranslate 2.0.0 de ttamng97, licence MIT conservée (voir [LICENSE](LICENSE)).

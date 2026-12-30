# Journal des changements

Chaque version : numéro, date, améliorations, corrections et statut de test réel. Notes détaillées prêtes pour les GitHub Releases dans [`docs/releases/`](docs/releases/README.md). Les versions Android `-test` sont des APK de test hors Play Store ; aucune Release publique n'existe encore.

## Android

### Android 0.2.7-test — 30 décembre 2026 — Opacité : fenêtre forcée + capture déprémultipliée

- Alpha fenêtre/vue de la loupe forcés à 1 à chaque mise à jour, dimAmount 0, pas de couche matérielle.
- Capture déprémultipliée : les frames MediaProjection du S24 Ultra arrivent avec alpha ~50 % et RGB prémultipliés ; RGB restaurés avant alpha opaque, loupe non délavée à 100 %.
- Pastille minimisée revenue à 🔍 (diagnostic retiré), toast conservé.
- Vérification : le code GitHub BrightControl/vitRemote intégré ne contient aucun alpha/dim/fenêtre overlay, uniquement des gestes d'accessibilité.
- Test réel : Non testée sur téléphone réel avant livraison ; test en cours.
- Note Release : [`docs/releases/android-0.2.7-test.md`](docs/releases/android-0.2.7-test.md)

### Android 0.2.6-test — 30 décembre 2026 — Opacité : composition SRC_OVER

- Suppression du xfermode SRC (il remplaçait le fond opaque par l'alpha ~50 % des frames MediaProjection du S24 Ultra) ; composition SRC_OVER, disque de fond + image à la même opacité.
- Diagnostic temporaire sur la pastille minimisée (🔍100) et toast d'opacité.
- Test réel : Testée : diagnostic 100 affiché, loupe toujours semi-transparente volet minimisé.
- Note Release : [`docs/releases/android-0.2.6-test.md`](docs/releases/android-0.2.6-test.md)

### Android 0.2.5-test — 30 décembre 2026 — Opacité : audit + diagnostic

- Suppression de saveLayerAlpha, disque opaque puis bitmap SRC avec paint alpha = opacité choisie.
- Diagnostic visible dans le volet : version + opacité lue.
- Test réel : Testée : volet ouvert 100 %, volet minimisé environ 50 % visuellement.
- Note Release : [`docs/releases/android-0.2.5-test.md`](docs/releases/android-0.2.5-test.md)

### Android 0.2.4-test — 30 décembre 2026 — Opacité : groupe opaque unique

- Loupe dessinée en groupe opaque unique (disque blanc + image SRC dans saveLayerAlpha), alpha des pixels capturés forcé à 255, alpha vue/fenêtre forcés à 1.
- Test réel : Testée : toujours transparente volet minimisé.
- Note Release : [`docs/releases/android-0.2.4-test.md`](docs/releases/android-0.2.4-test.md)

### Android 0.2.3-test — 30 décembre 2026 — Opacité relue à chaque affichage

- Opacité relue depuis le réglage persistant à chaque affichage de la loupe/aperçu, synchronisation à la minimisation/réouverture et autour des captures.
- Test réel : Testée : toujours transparente volet minimisé.
- Note Release : [`docs/releases/android-0.2.3-test.md`](docs/releases/android-0.2.3-test.md)

### Android 0.2.2-test — 30 décembre 2026 — Opacité de la loupe

- Nouveau réglage « Opacité de la loupe » 40–100 % par pas de 5 %, défaut 100 % opaque, aperçu, persistant.
- Test réel : Testée : l'opacité fonctionne volet ouvert, pas volet minimisé.
- Note Release : [`docs/releases/android-0.2.2-test.md`](docs/releases/android-0.2.2-test.md)

### Android 0.2.1-test — 30 décembre 2026 — Scroll volet minimisé corrigé

- Cause 0.2.0 : setMotionEventSources(SOURCE_TOUCHSCREEN) consommait le tactile et pouvait avaler le geste rejoué ; source remise à 0.
- Glisser délégué au pipeline tactile natif (TouchInteractionController), maintien = loupe au-dessus du pouce, pincement zoom conservé.
- Moteur GitHub en secours si délégation non confirmée sous 150 ms ; repli automatique ancien chemin si interception impossible ; diagnostic discret dans le volet.
- Test réel : Testée : fonctionne très bien.
- Note Release : [`docs/releases/android-0.2.1-test.md`](docs/releases/android-0.2.1-test.md)

### Android 0.2.0-test — 30 décembre 2026 — Moteur de gestes GitHub intégré

- Code GitHub réellement intégré et adapté (licences MIT conservées) : BrightControl (Giovanni Lupo) pour le doigt synthétique continu, vitRemote (Vũ Đình Việt) pour la pompe tactile temps réel.
- Architecture Appui partout volet minimisé : interception du vrai flux tactile, overlay non tactile, rejeu en doigt synthétique continu.
- Test réel : Testée : « mille fois mieux », mais scroll impossible dès le volet minimisé.
- Note Release : [`docs/releases/android-0.2.0-test.md`](docs/releases/android-0.2.0-test.md)

### Android 0.1.9-test — 30 décembre 2026 — Loupe au-dessus du pouce + scroll synthétique

- Loupe toujours entièrement au-dessus du pouce dans les deux modes ; réglage « Hauteur loupe au-dessus du pouce » 84–196 (défaut 132), persistant.
- Doigt en haut d'écran : cercle rétrécit et se décale latéralement au lieu de passer sous le doigt.
- Scroll synthétique amélioré (échantillons historiques, prédiction, fling extrapolé). Idées BrightControl/vitRemote consultées et réimplémentées, aucun code copié.
- Test réel : Testée : scroll synthétique toujours pas satisfaisant.
- Note Release : [`docs/releases/android-0.1.9-test.md`](docs/releases/android-0.1.9-test.md)

### Android 0.1.8-test — 30 décembre 2026 — Correction maintien pastille Scroll natif

- Cause du bug 0.1.7 : la capture masquait la pastille sous le doigt, Android envoyait ACTION_CANCEL et fermait la loupe. Pastille visible pendant la capture.
- Retour visuel immédiat, anneau vert quand la loupe est active, tolérance de glissement élargie, pastille au premier plan.
- Test réel : Testée : un peu mieux, mais loupe sous le pouce.
- Note Release : [`docs/releases/android-0.1.8-test.md`](docs/releases/android-0.1.8-test.md)

### Android 0.1.7-test — 30 décembre 2026 — Scroll natif zéro latence + Appui partout

- Nouveau mode par défaut « Scroll natif » : overlay non tactile, scroll de la page 100 % natif, loupe par maintien de la pastille puis glisser.
- Mode « Appui partout » synthétique conservé, choix persistant.
- Test réel : Testée : bug — rester appuyé sur la pastille ne déclenchait rien.
- Note Release : [`docs/releases/android-0.1.7-test.md`](docs/releases/android-0.1.7-test.md)

### Android 0.1.6-test — 30 décembre 2026 — Volet minimisable + taille du cercle + fluidité

- Volet du haut minimisable en pastille 🔍 déplaçable, état mémorisé.
- Diamètre du cercle loupe réglable Ø180–420 (défaut 320), aperçu, persistant.
- Optimisations du scroll synthétique (segments continus, coalescence ~16 ms, prédiction).
- Test réel : Testée : aucun gain tactile ressenti sur le scroll synthétique.
- Note Release : [`docs/releases/android-0.1.6-test.md`](docs/releases/android-0.1.6-test.md)

### Android 0.1.5-test — 30 décembre 2026 — Loupe sans accessibilité, poignée latérale

- Service d'accessibilité entièrement retiré pour éviter le blocage Play Protect.
- Poignée latérale 🔍 : maintien puis glisser, scroll normal conservé.
- Test réel : Testée : ne fonctionne pas de façon satisfaisante ; retour à la version avec accessibilité.
- Note Release : [`docs/releases/android-0.1.5-test.md`](docs/releases/android-0.1.5-test.md)

### Android 0.1.4-test — 30 décembre 2026 — Loupe : scroll + maintien, sans viseur

- Viseur central retiré.
- Workflow : glisser = défiler le webtoon, rester appuyé le délai choisi (défaut 0,6 s) = loupe, relâcher = re-défiler.
- Scroll transmis par service d'accessibilité (gestes uniquement, ne lit pas le contenu des applications).
- Test réel : Testée : « très bien ». Play Protect bloque l'installation à cause du service d'accessibilité.
- Note Release : [`docs/releases/android-0.1.4-test.md`](docs/releases/android-0.1.4-test.md)

### Android 0.1.3-test — 30 décembre 2026 — Loupe webtoon

- Loupe circulaire suivant le doigt, zoom ×1,5 à ×4 (défaut ×2,5), boutons −/+ ou pincement.
- Délai d'activation réglable : Immédiat, 0,3 s, 0,6 s, 1 s ou curseur 0–2 s, persistant.
- Capture plein écran unique à l'entrée, déplacement par recadrage local (fluidité).
- Test réel : Testée : pas mal, mais viseur central jugé « bof » et scroll impossible pendant la loupe.
- Note Release : [`docs/releases/android-0.1.3-test.md`](docs/releases/android-0.1.3-test.md)

### Android 0.1.2-test — 29 décembre 2026 — Mode Live + appui long bulle

- Mode Live léger sans IA locale : cadre non tactile, capture toutes les 1,5 s, OCR seulement si l'image change, traduction seulement si le texte change, arrêt auto après 15 min.
- Menu bulle : Traduire une zone / Mode Live / Éteindre la bulle ; appui long sur la bulle = éteindre.
- Badge moteur affiché (ex. EN → FR · Google Translate).
- Limites : OCR latin uniquement, traduction en ligne (réseau requis).
- Test réel : Testée et fonctionnelle sur Galaxy S24 Ultra le 29 décembre 2026.
- Note Release : [`docs/releases/android-0.1.2-test.md`](docs/releases/android-0.1.2-test.md)

### Android 0.1.1-test — 29 décembre 2026 — Correction du crash au lancement

- Dépendances runtime et manifeste corrigés ; l'application s'ouvre et traduit.
- Test réel : Testée sur S24 Ultra : fonctionne, mais pas encore de mode Live.
- Note Release : [`docs/releases/android-0.1.1-test.md`](docs/releases/android-0.1.1-test.md)

### Android 0.1.0-test — 29 décembre 2026 — Première version Android

- Bulle flottante, traduction de zone, OCR local léger sans IA locale, Google Translate puis MyMemory.
- Test réel : Testée : crash immédiat à l'ouverture sur Galaxy S24 Ultra (dépendances runtime manquantes, manifeste fusionné défectueux). Ne pas utiliser.
- Note Release : [`docs/releases/android-0.1.0-test.md`](docs/releases/android-0.1.0-test.md)

## Windows

### Windows v0.1.0 — brouillon, non publié

- Traducteur d'écran Windows en français, basé sur SnapTranslate 2.0.0 (licence MIT, crédit ttamng97).
- **Alt+X** sélectionner une zone et traduire ; **Alt+W** cadre Live ; **Alt+Z** traduction par-dessus ; **Alt+C** OCR copier ; **Alt+T** écrire en français, traduire en anglais sur place, sans IA locale.
- IA vision locale Ollama (`qwen2.5vl:7b`) pour Alt+X et Live, secours OCR + traduction classique ; badge moteur toujours affiché, aucun repli silencieux.
- Nettoyage Discord (pseudo, heure, dates seules retirés) ; scripts `installer.bat`, `installer-ia-locale.bat`, `lancer.bat`, `creer-exe.bat`.
- État confirmé : Alt+X/Live en IA vision locale et Alt+T sans IA locale fonctionnels. Exécutable local non signé : avertissement Defender/SmartScreen possible.
- Note Release : [`docs/RELEASE-NOTES-v0.1.0.md`](docs/RELEASE-NOTES-v0.1.0.md) — ne pas publier tant que `RELEASE-CHECKLIST.md` n'est pas terminée.

## Préparation publique (dépôt toujours privé)

- README vitrine en français, `SECURITY.md`, `CONTRIBUTING.md`, modèles d'issues et de pull request, `.gitignore` renforcé.
- Procédure d'installation Android hors Play Store : `docs/INSTALLATION-ANDROID.md`.
- Audit de publication : aucun secret, e-mail, chemin local ou donnée personnelle détecté dans les fichiers du dépôt.

## Base

- Basé sur SnapTranslate 2.0.0 de ttamng97, licence MIT conservée (voir [LICENSE](LICENSE)).

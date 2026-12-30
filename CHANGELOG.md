# Journal des changements

Chaque version : numéro, date, améliorations, corrections et statut de test réel. Notes détaillées prêtes pour les GitHub Releases dans [`docs/releases/`](docs/releases/README.md). Les versions Android `-test` sont des APK de test hors Play Store ; aucune Release publique n'existe encore.

## Android

### Android 0.3.0-test — 30 décembre 2026 — Opacité : vraie cause, plafond Android 0,8 des fenêtres non tactiles

- Audit complet (fenêtres overlay, capture MediaProjection, dessin, réglages, services) : le dessin était correct depuis la 0.2.8 (groupe opaque, alpha 255 à 100 %), mais la fenêtre loupe plein écran est `TYPE_APPLICATION_OVERLAY` + `FLAG_NOT_TOUCHABLE` en mode minimisé/intercepté et en Scroll natif, pour laisser passer le scroll. Depuis Android 12, WindowManager plafonne l'alpha d'une telle fenêtre à **0,8** (protection anti-tapjacking / touches non fiables), quoi que dise `LayoutParams.alpha`. Toute la surface loupe était donc composée à 80 % : fantôme de la page à tous les réglages, passes multiples comprises. Volet ouvert, le chemin legacy rend la fenêtre tactile : pas de plafond, loupe opaque — d'où la différence observée.
- Correction : fenêtre loupe **tactile pendant que la loupe ou l'aperçu est visible** (plus de plafond), retour automatique au mode par défaut (non tactile en natif/intercepté) dès la fermeture, pour rescroller normalement. Deuxième doigt sur la fenêtre loupe ignoré proprement (pincement toujours géré par l'interception).
- Erreurs passées reconnues : 0.2.2–0.2.9 ont corrigé le dessin, la capture et le mapping, jamais le type/flags de la fenêtre ; l'échelle 200 % ne pouvait pas dépasser un plafond appliqué à la fenêtre entière. Échelle 40–200 % conservée, 100 % redevient un vrai opaque.
- Test réel : 0.2.9 testée par Mika, fantôme toujours présent volet minimisé (capture chapitre 16). **0.3.0-test testée et validée par Mika sur Samsung Galaxy S24 Ultra le 30 décembre 2026 : « C'est bon ça fonctionne parfaitement »** (loupe opaque volet minimisé, scroll repris après relâchement).
- Note Release : [`docs/releases/android-0.3.0-test.md`](docs/releases/android-0.3.0-test.md)

### Android 0.2.9-test — 30 décembre 2026 — Opacité renforcée 40–200 % (passes multiples)

- Idée de Mika : échelle d’opacité jusqu’à 200 %. L’alpha Android reste plafonné à 255 (100 % = maximum d’une passe), donc 100–200 % ne crée pas un alpha impossible : le groupe loupe est dessiné en plusieurs passes SRC_OVER (105–135 % : 2 passes, 140–165 % : 3, 170–200 % : 4), avec disque de fond opaque direct dès 100 % et contraste très léger au-dessus de 100 % (×1,10 maximum à 200 %, texte préservé).
- Curseur 40–200 % par pas de 5 %, défaut 200 %. Migration : ancien réglage 100 % (ancien maximum) devient 200 % ; un choix inférieur délibéré (40–95 %) est conservé ; un 100 % choisi ensuite n’est pas remigré.
- Aperçu, vraie loupe, volet ouvert/minimisé, natif et synthétique utilisent la même échelle ; diagnostic v0.2.9.
- Test réel : Testée par Mika : fantôme toujours présent volet minimisé à 200 % (capture chapitre 16) ; cause réelle trouvée en 0.3.0 (plafond fenêtre 0,8).
- Note Release : [`docs/releases/android-0.2.9-test.md`](docs/releases/android-0.2.9-test.md)

### Android 0.2.8-test — 30 décembre 2026 — Opacité : alpha appliqué une seule fois (groupe opaque)

- Audit du mapping % → alpha : la formule était exacte (100 % → 255, 40 % → 102), mais l'alpha était appliqué deux fois dans la vraie loupe (disque de fond à alpha A, puis image SRC_OVER à alpha A), soit un alpha effectif de 2A−A² au lieu de A. Baisser le réglage au maximum montrait bien une différence et 100 % était mieux, mais le groupe n'était pas opaque d'un bloc.
- Correction : la loupe est composée comme un groupe opaque unique hors écran (fond blanc alpha 255 + image capturée paint alpha 255, bitmap `hasAlpha=false`), puis l'alpha utilisateur est appliqué exactement une fois au dessin du groupe. À 100 %, paint alpha = 255 et chaque pixel du groupe est opaque : aucun fantôme, volet minimisé compris.
- Capture : suppression de la déprémultiplication 0.2.7 (risque de double prémultiplication / couleurs lavées) ; RGB conservés tels que capturés, alpha forcé à 255.
- Test interne du mapping (`LensOpacity` + `LensOpacityTest`) : 40 % → 102, 50 % → 128, 100 % → 255, monotonie et bornes vérifiées ; double application à 40 % = 163 (64 %) documentée.
- Test réel : Testée : toujours transparente volet minimisé ; Mika propose une échelle jusqu’à 200 %.
- Note Release : [`docs/releases/android-0.2.8-test.md`](docs/releases/android-0.2.8-test.md)

### Android 0.2.7-test — 30 décembre 2026 — Opacité : fenêtre forcée + capture déprémultipliée

- Alpha fenêtre/vue de la loupe forcés à 1 à chaque mise à jour, dimAmount 0, pas de couche matérielle.
- Capture déprémultipliée : les frames MediaProjection du S24 Ultra arrivent avec alpha ~50 % et RGB prémultipliés ; RGB restaurés avant alpha opaque, loupe non délavée à 100 %.
- Pastille minimisée revenue à 🔍 (diagnostic retiré), toast conservé.
- Vérification : le code GitHub BrightControl/vitRemote intégré ne contient aucun alpha/dim/fenêtre overlay, uniquement des gestes d'accessibilité.
- Test réel : Testée : baisser l'opacité au maximum montre une différence, 100 % est mieux mais toujours un fantôme volet minimisé.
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

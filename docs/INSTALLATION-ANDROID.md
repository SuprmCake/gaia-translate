# Installation Android — Gaïa Translate (APK hors Play Store)

Gaïa Translate Android n'est **pas référencée sur le Google Play Store**. L'APK officiel sera publié dans les **GitHub Releases** de ce dépôt au moment du passage en public. Il n'est **pas** stocké dans l'arborescence du dépôt : ne téléchargez l'APK que depuis la page Releases officielle du dépôt, jamais depuis un site tiers ou un lien reçu par message.

> État au 30 décembre 2026 : version `0.3.0-test` (loupe webtoon) **testée et validée sur un Samsung Galaxy S24 Ultra** ; `0.1.2-test` l'avait été le 29 décembre 2026. Le dépôt est encore privé ; la Release publique viendra avec la publication du dépôt.

## Ce que fait la version Android

- Bulle flottante par-dessus les autres applications : toucher pour ouvrir le menu (**Traduire une zone / Mode Live / Éteindre la bulle**), glisser pour déplacer, **appui long (~0,6 s sans bouger) pour éteindre la bulle** sans retourner dans l'application.
- **Mode Live léger** : cadrer une zone, la traduction se met à jour quand le texte change (capture toutes les 1,5 s, OCR seulement si l'image change, appel réseau seulement si le texte reconnu change). Boutons Pause/Reprendre, Arrêter, taille du texte, recadrage. Arrêt automatique après 15 minutes et pause écran éteint pour la batterie.
- **Sans IA locale** : aucun modèle embarqué, l'application reste légère (~12,7 Mio pour la 0.1.2-test). OCR local **latin uniquement** (ML Kit), traduction en ligne **Google Translate**, puis **MyMemory** en secours. Le badge affiche le moteur réellement utilisé.
- Langue cible par défaut : **français**.

Limites : OCR latin uniquement (pas de chinois/japonais/coréen), réseau requis pour traduire, qualité Google/MyMemory (pas l'IA vision de la version Windows), cadre Live fixe à l'écran si la page défile.

## 1. Télécharger l'APK

1. Ouvrir la page **Releases** du dépôt GitHub officiel de Gaïa Translate (disponible au passage en public).
2. Télécharger le fichier `Gaia-Translate-Android-<version>.apk` de la dernière version, ainsi que son empreinte **SHA256** publiée dans les notes de la Release.
3. Ne pas télécharger d'APK Gaïa Translate depuis un autre site : aucun miroir n'est officiel.

## 2. Vérifier l'empreinte SHA256 (recommandé)

Comparer l'empreinte du fichier téléchargé avec celle publiée dans la Release. Si elles diffèrent, supprimer le fichier et le retélécharger depuis la Release officielle.

- Sur Windows (PowerShell) : `Get-FileHash .\Gaia-Translate-Android-<version>.apk -Algorithm SHA256`
- Sur macOS/Linux : `shasum -a 256 Gaia-Translate-Android-<version>.apk`
- Sur Android : une application de gestion de fichiers affichant les sommes de contrôle, ou transférer le fichier sur un ordinateur pour la vérification.

## 3. Autoriser l'installation depuis cette source

Android bloque par défaut l'installation d'applications hors Play Store. L'autorisation se donne **par application source** (le navigateur ou le gestionnaire de fichiers qui ouvre l'APK), pas globalement :

1. Ouvrir le fichier `.apk` téléchargé.
2. Android affiche « Pour votre sécurité, votre téléphone n'est pas autorisé à installer des applications inconnues provenant de cette source » : toucher **Paramètres**.
3. Activer **Autoriser depuis cette source** (libellé selon la version d'Android / One UI).
4. Revenir en arrière et toucher **Installer**.

Chemin manuel équivalent : **Paramètres → Applications → Accès spécial → Installer des applications inconnues** → choisir l'application source (navigateur, Mes fichiers…) → activer **Autoriser depuis cette source**.

## 4. Avertissement Play Protect

Google Play Protect peut afficher un avertissement du type « Application non reconnue » ou « Play Protect n'a pas pu vérifier le développeur », simplement parce que l'application ne vient pas du Play Store. Si l'APK vient bien de la Release officielle et que le SHA256 correspond :

1. Toucher **Plus de détails** / **Installer quand même**.
2. Ne jamais désactiver Play Protect entièrement pour installer cette application ; l'option « Installer quand même » suffit.
3. Si Play Protect signale un **danger précis** (et pas seulement une application inconnue), annuler et signaler le fichier via les issues du dépôt.

## 5. Premier lancement et autorisations

1. Ouvrir **Gaïa Translate**.
2. Autoriser l'affichage **par-dessus les autres applications** (superposition) : nécessaire pour la bulle flottante. Android peut ouvrir l'écran **Paramètres → Applications → Accès spécial → Afficher par-dessus les autres applis**.
3. Autoriser les **notifications** si Android le demande : le service de bulle/capture affiche une notification persistante tant qu'il tourne.
4. Au premier usage de la bulle ou du Live, Android demande l'autorisation de **capture d'écran** (MediaProjection) : toucher **Démarrer maintenant** / **Autoriser**. Cette autorisation peut être redemandée à chaque nouvelle session de capture, c'est le comportement normal d'Android.
5. Choisir les langues si besoin (français par défaut en cible), puis démarrer la bulle.

Aucune autorisation d'accessibilité, de contacts, de SMS ou de localisation n'est demandée. Les autorisations utilisées : Internet, superposition, service de premier plan de capture d'écran, notifications, état du réseau.

## 6. Retirer l'autorisation d'installation après coup (recommandé)

Une fois l'application installée, retirer le droit d'installer des APK à l'application source :

**Paramètres → Applications → Accès spécial → Installer des applications inconnues** → application source → désactiver **Autoriser depuis cette source**.

Gaïa Translate continuera de fonctionner ; il faudra réautoriser temporairement lors d'une mise à jour manuelle par APK.

## 7. Mettre à jour

Télécharger le nouvel APK depuis les Releases et l'installer par-dessus l'ancienne version (même signature) : les réglages sont conservés. Vérifier le SHA256 à chaque fois.

## 8. Désinstaller

1. Éteindre la bulle (appui long sur la bulle, ou menu de la bulle → **Éteindre la bulle**).
2. **Paramètres → Applications → Gaïa Translate → Désinstaller**, ou appui long sur l'icône → **Désinstaller**.
3. Retirer au passage, si ce n'est pas déjà fait, l'autorisation « Installer des applications inconnues » de l'application source (étape 6).

## Confidentialité Android

- La capture d'écran ne sert qu'à lire la zone cadrée, en mémoire vive ; aucune image n'est enregistrée sur le disque ni envoyée sur Internet.
- Seul le **texte reconnu** est envoyé au service de traduction en ligne (Google Translate, puis MyMemory en secours). N'y traduisez pas de texte confidentiel.
- Aucune clé API, aucun compte, aucun modèle d'IA dans l'APK.

# APTV Ultimate

**APTV Ultimate** est une application Android personnelle qui réunit un navigateur Web et un lecteur vidéo basé sur AndroidX Media3 / ExoPlayer.

> Version de travail : **2.8.0** — application en développement.

## Fonctionnalités présentes

- Navigateur intégré basé sur Android WebView.
- Détection de sources vidéo courantes (HLS, DASH, MP4, WebM et formats associés) lorsqu'elles sont exposées par la page.
- Lecture des flux compatibles avec Media3 / ExoPlayer.
- Historique de navigation et favoris stockés localement.
- Profils de mise en mémoire tampon et diagnostics de lecture.
- Modes d’image Standard et Amélioré avec effets GPU Media3 (luminosité, contraste, saturation et rééchantillonnage Lanczos).
- Détection des capacités mémoire, processeur et OpenGL pour désactiver les filtres sur les appareils modestes.
- Reprise de lecture et mode Picture-in-Picture.
- Interface Android TV / Google TV dédiée : lancement Leanback, bannière TV, mode paysage immersif, navigation télécommande avec focus visible et raccourcis grand format sur l’accueil.
- Interface multilingue : français, anglais, portugais, espagnol et arabe, choix persistant dans les réglages, détection initiale de la langue Android et disposition RTL pour l’arabe.
- Accueil, navigation principale, paramètres, page d’accueil du navigateur et principaux libellés TV Direct localisés selon la langue choisie.
- Interface Compose adaptée aux téléphones et aux grands écrans Android TV / Google TV.
- Sélecteur d’amélioration d’image accessible depuis le lecteur et ses commandes plein écran.
- Google Cast / Chromecast via Media3 CastPlayer, avec transfert de lecture depuis le lecteur.
- Découverte DLNA / UPnP sur le réseau local, sélection d’un téléviseur et envoi d’un flux vidéo direct avec commandes de lecture prises en charge.
- Rubrique TV Direct : import de playlists M3U/M3U8, listes publiques IPTV-ORG par pays/région, recherche, filtrage par catégories et lecture via Media3.
- Import des bouquets d’un récepteur Enigma2/OpenWebif accessible sur le réseau local.
- Guide TV électronique EPG XMLTV : chargement XML/XML.GZ, émissions en cours et suivantes, descriptions, progression et association par `tvg-id` ou nom.
- Bibliothèque TV personnelle : playlists M3U enregistrées, chaînes favorites et historique des 50 dernières lectures, conservés localement sur l’appareil.

## Sécurité et limites

- Les flux HTTP peuvent être utilisés (cleartext activé pour la compatibilité avec certaines sources) ; privilégiez HTTPS lorsque disponible.
- Google Safe Browsing est activé lorsque la version Android le permet.
- Les effets GPU Media3 ne s’appliquent pas aux flux protégés par DRM et peuvent être indisponibles selon le décodeur ou le GPU.
- Le rééchantillonnage Lanczos améliore la mise à l’échelle, mais ne crée pas les détails d’un véritable upscaler neuronal.
- Le mode IA temps réel, la réduction de bruit et l’accentuation spatiale avancée ne sont pas encore intégrés ; ils ne sont pas annoncés comme disponibles.
- La détection matérielle est un filtre de compatibilité prudent, pas une garantie de performances identiques sur tous les appareils.
- La détection dépend de la manière dont le site diffuse sa vidéo. Les flux chiffrés, DRM, authentifications et restrictions d'accès ne sont pas contournés.
- Le guide EPG doit être fourni par l’utilisateur ou son opérateur ; APTV ne fournit pas de flux de programmes propriétaire. Le fichier XMLTV est limité en taille et en nombre de programmes analysés.
- Les playlists M3U sont téléchargées avec une limite de 12 Mo et 10 000 chaînes analysées au maximum ; une playlist publique n'est pas une garantie de disponibilité, de droits de diffusion ou d'absence de géoblocage.
- La rubrique TV Direct utilise des flux Internet : le téléphone ne reçoit pas directement le DVB-S/S2 et ne remplace pas une parabole ou un tuner satellite.
- Utilisez uniquement des sites, flux et contenus auxquels vous êtes autorisé à accéder.

## Diffusion vers un téléviseur

- Chromecast / Google Cast nécessite un appareil Cast compatible et le téléphone sur le même réseau Wi-Fi. Le récepteur doit pouvoir accéder directement à l’URL du média.
- DLNA nécessite un téléviseur ou lecteur UPnP/DLNA sur le même réseau local ; la découverte SSDP peut être bloquée par l’isolation Wi-Fi, un VPN, un pare-feu ou le routeur.
- La diffusion DLNA transmet l’URL du média au téléviseur : les flux exigeant des en-têtes privés, des cookies propres au téléphone, DRM ou une authentification liée à l’application peuvent ne pas être lisibles. Les flux HLS/DASH dépendent aussi du support du téléviseur.
- Le module DLNA utilise UPnPCast (MIT) et requiert Android 7.0 / API 24 minimum.

## Technologies

- Kotlin
- Jetpack Compose / Material 3
- Android WebView
- AndroidX Media3 / ExoPlayer (HLS, DASH)
- Gradle Kotlin DSL
- GitHub Actions pour la compilation Android

## Compatibilité

- Android 7.0 (API 24) et versions ultérieures, sous réserve des capacités de l'appareil et du fournisseur WebView.
- Smartphone et appareils Android TV compatibles.

## Compiler l'application

Le workflow **APTV Android Build** se lance automatiquement lors d'un push sur la branche principale. Il peut également être lancé manuellement depuis l'onglet **Actions** de GitHub.

La compilation produit un APK de débogage téléchargeable dans les artefacts du workflow. Si les secrets de signature APTV sont configurés, le workflow utilise le keystore fourni ; sinon, il utilise la signature de débogage Android.

Pour compiler localement avec Android SDK et Java 21 :

```bash
gradle --no-daemon :app:assembleDebug
```

APK généré :

```
app/build/outputs/apk/debug/app-debug.apk
```

## Configuration de signature

La clé de signature ne doit jamais être ajoutée au dépôt. La CI utilise les secrets GitHub dédiés lorsqu'ils sont configurés. Ne publiez jamais un keystore, un mot de passe ou un jeton dans le code source ou dans les journaux.

## État du développement

Consultez [docs/PROJECT_STATUS.md](docs/PROJECT_STATUS.md) pour distinguer les fonctionnalités présentes des évolutions encore prévues.
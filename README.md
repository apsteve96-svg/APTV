# APTV Ultimate

**APTV Ultimate** est une application Android personnelle qui réunit un navigateur Web et un lecteur vidéo basé sur AndroidX Media3 / ExoPlayer.

> Version de travail : **2.2.0** — application en développement.

## Fonctionnalités présentes

- Navigateur intégré basé sur Android WebView.
- Détection de sources vidéo courantes (HLS, DASH, MP4, WebM et formats associés) lorsqu'elles sont exposées par la page.
- Lecture des flux compatibles avec Media3 / ExoPlayer.
- Historique de navigation et favoris stockés localement.
- Profils de mise en mémoire tampon et diagnostics de lecture.
- Modes d’image Standard et Amélioré avec effets GPU Media3 (luminosité, contraste, saturation et rééchantillonnage Lanczos).
- Détection des capacités mémoire, processeur et OpenGL pour désactiver les filtres sur les appareils modestes.
- Reprise de lecture et mode Picture-in-Picture.
- Interface Compose adaptée aux téléphones et aux grands écrans Android TV / Google TV.
- Sélecteur d’amélioration d’image accessible depuis le lecteur et ses commandes plein écran.

## Sécurité et limites

- Le trafic HTTP en clair est désactivé au niveau de l'application.
- Le contenu mixte HTTP chargé depuis une page HTTPS est bloqué.
- Google Safe Browsing est activé lorsque la version Android le permet.
- Les effets GPU Media3 ne s’appliquent pas aux flux protégés par DRM et peuvent être indisponibles selon le décodeur ou le GPU.
- Le rééchantillonnage Lanczos améliore la mise à l’échelle, mais ne crée pas les détails d’un véritable upscaler neuronal.
- Le mode IA temps réel, la réduction de bruit et l’accentuation spatiale avancée ne sont pas encore intégrés ; ils ne sont pas annoncés comme disponibles.
- La détection matérielle est un filtre de compatibilité prudent, pas une garantie de performances identiques sur tous les appareils.
- La détection dépend de la manière dont le site diffuse sa vidéo. Les flux chiffrés, DRM, authentifications et restrictions d'accès ne sont pas contournés.
- Utilisez uniquement des sites, flux et contenus auxquels vous êtes autorisé à accéder.

## Technologies

- Kotlin
- Jetpack Compose / Material 3
- Android WebView
- AndroidX Media3 / ExoPlayer (HLS, DASH)
- Gradle Kotlin DSL
- GitHub Actions pour la compilation Android

## Compatibilité

- Android 6.0 (API 23) et versions ultérieures, sous réserve des capacités de l'appareil et du fournisseur WebView.
- Smartphone et appareils Android TV compatibles.

## Compiler l'application

Le workflow **APTV Android Build** se lance automatiquement lors d'un push sur la branche principale. Il peut également être lancé manuellement depuis l'onglet **Actions** de GitHub.

La compilation produit un APK de débogage téléchargeable dans les artefacts du workflow.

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
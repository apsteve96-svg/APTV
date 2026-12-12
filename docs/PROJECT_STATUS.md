# APTV Ultimate — État du projet

- Application ID : `com.aptv.app`
- Version du code : `2.8.0` (versionCode 10)
- Branche principale : `main`
- Android minimum : API 24
- Android cible : API 36
- Compile SDK : 37

## Fonctionnalités présentes dans le dépôt

- Application Kotlin avec Jetpack Compose et Material 3.
- Langues disponibles : français, anglais, portugais, espagnol et arabe ; choix utilisateur conservé localement, détection de la langue du système au premier lancement et direction RTL pour l’arabe.
- Localisation active de l’accueil, de la navigation, des réglages, de la page d’accueil Web intégrée et des principaux éléments de TV Direct.
- Navigateur WebView intégré : navigation, historique, favoris et fenêtres secondaires.
- Détection des URL vidéo exposées par les pages : HLS, DASH, MP4, WebM, M4V et MOV.
- Lecture locale via AndroidX Media3 / ExoPlayer.
- Service MediaSession pour la lecture en arrière-plan et les commandes système.
- Profils de tampon : automatique, stable, démarrage rapide, faible latence et économie.
- Reprise de lecture locale et Picture-in-Picture.
- Sélection des pistes audio, sous-titres et qualités disponibles dans les flux.
- Filtres GPU Media3 sur les appareils compatibles ; aucun upscaler IA neuronal n'est livré.
- Google Cast / Chromecast via Media3 CastPlayer.
- Découverte DLNA / UPnP et transfert d'URL média vers un appareil compatible.
- TV Direct : import M3U/M3U8, catalogues publics IPTV-ORG par pays/région, recherche, catégories et lecture Media3.
- Import des bouquets d'un récepteur Enigma2/OpenWebif sur le même réseau local.
- Guide EPG XMLTV : import XML et XML.GZ, association des programmes aux chaînes par `tvg-id` puis nom, émissions en cours / suivantes, descriptions et progression.
- Bibliothèque TV personnelle : sauvegarde locale de 30 playlists, 500 favoris et 50 chaînes récemment regardées ; filtres Toutes / Favoris / Historique.
- Compilation APK automatisée par GitHub Actions.

## Limites à connaître

- La détection WebView ne peut extraire que les médias exposés par la page ; DRM, authentification, jetons expirés et protections des fournisseurs ne sont pas contournés.
- Cast et DLNA dépendent du réseau, du format et de la capacité du téléviseur à accéder directement à l'URL du flux.
- Le mode TV Direct lit des flux Internet. Le téléphone seul ne possède pas de tuner DVB-S/S2 et ne reçoit pas directement les satellites.
- L'import Enigma2 nécessite un véritable récepteur compatible, accessible sur le réseau local.
- Les listes IPTV publiques peuvent contenir des chaînes hors ligne, géobloquées, déplacées ou non autorisées dans certains territoires ; leur référencement ne garantit aucun droit de diffusion.
- La compatibilité Android TV est prévue dans l'interface et le manifeste, mais nécessite des essais avec télécommande et matériel réel.
- La réussite de compilation ne remplace pas les essais de lecture sur appareil physique.

## Contrôles automatisés et validation

- Le workflow GitHub Actions compile `:app:assembleDebug` et publie l'APK comme artefact.
- Vérifier à chaque version : installation, lancement, navigation, lecture HLS/DASH/MP4, changement de piste, reprise, PiP, Cast, DLNA et import M3U.
- Tester les listes volumineuses, URL invalides, serveurs indisponibles et flux géobloqués.
- Vérifier l'upgrade sur une installation précédente lorsque la même clé de signature est disponible.
- Publier une release versionnée après validation sur téléphone et Android TV.

## Améliorations recommandées

1. Ajouter des tests unitaires du parseur M3U et des tests d'intégration du lecteur.
2. Ajouter une base locale Room pour les chaînes favorites, playlists et historique TV.
3. Ajouter un contrôle de disponibilité des chaînes avec cache et sans bloquer l'interface.
4. Ajouter le rafraîchissement planifié et le cache local du guide EPG, avec une gestion des sources XMLTV multiples.
5. Ajouter une interface Android TV complète, navigable à la télécommande.
6. Ajouter une page de diagnostic réseau : débit, latence, erreurs HTTP et état du lecteur.
7. Ajouter une gestion explicite des permissions et de la confidentialité pour l'historique et les données locales.

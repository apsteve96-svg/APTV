# APTV Ultimate — plan de non-régression

Ce plan couvre les fonctions historiques et les changements de catalogue, de lecture et d'interface. Les tests marqués « appareil requis » ne peuvent pas être déclarés réussis par une compilation ou un test JVM.

## Tests automatisés JVM / Robolectric

- Historique navigateur : refus des URL non Web, déduplication, ordre récent, limite à 100, effacement.
- Favoris navigateur : validation URL, déduplication, mise à jour et suppression.
- Réglages : valeurs par défaut, migration de l'ancien profil `DIRECT`, profil inconnu, bornes du délai Live, sauvegarde/restauration.
- Langues : français, anglais, portugais, espagnol, arabe, fallback et traduction manquante.
- Détection vidéo : HLS, DASH, MP4, WebM, détection MIME, exclusion des publicités, schémas non pris en charge, URL signées et déduplication.
- Profils de tampon : cohérence des durées et compromis Stable / Fast Start / Low Latency / Économie.
- TV Direct : parsing M3U, conservation du nom/groupe/tvg-id, déduplication des URL, stockage des métadonnées, migration de l'ancien stockage et playlists enregistrées.

## Parcours manuels obligatoires sur téléphone Android

| Zone | Scénarios à vérifier |
|---|---|
| Accueil | Ouverture, raccourcis, reprise du navigateur, accès TV Direct et lecteur |
| Navigation globale | Les 5 onglets, retour Android, état conservé lors des changements d'écran |
| Navigateur | Chargement HTTP/HTTPS, navigation, retour/avance, favoris, historique, reprise et sites existants dont FawaNews |
| Détection vidéo | Détection depuis une page, sélection du flux détecté et transfert vers le lecteur |
| Lecteur | Lecture, pause, reprise, seek, plein écran, changement de vidéo, erreurs réseau et reprise |
| Mini-lecteur / PiP | Continuer la lecture en changeant d'écran, ouvrir le lecteur, PiP si pris en charge |
| TV Direct | Sources IPTV-ORG, Famelack et Free-TV ; pays et monde ; import M3U ; chaînes préexistantes ; favoris ; historique ; recherche ; filtres ; pagination |
| Persistance Room | Migration depuis JSON/SharedPreferences ; écriture simultanée de deux imports ; vérifier qu'une ancienne sauvegarde ne remplace jamais la plus récente ; transaction de remplacement sans bibliothèque partielle |
| Métadonnées | Réimporter la même URL avec pays/catégories/langues modifiés ; vérifier l'actualisation des champs reçus et la conservation des champs absents |
| Sauvegarde TV | Exporter JSON vers Documents ; vérifier chaînes, favoris, historique et playlists ; restaurer sur une bibliothèque différente ; rejeter un JSON invalide ou une URL non HTTP(S) |
| Lecture TV | Flux HLS/DASH, chaîne hors ligne, URL invalide, timeout, géoblocage, changement rapide de chaîne |
| EPG | Guide visible, données absentes et catalogue volumineux |
| Récepteur réseau | Adresse mémorisée, import bouquets Enigma2/OpenWebif sur le même réseau |
| Google Cast | Bouton MediaRoute dans TV Direct et lecteur ; découverte Chromecast/Android TV sur le même réseau ; transfert d'un flux en cours ; pause/reprise et déconnexion ; retour au lecteur local si échec |
| DLNA / UPnP | Recherche SSDP, liste des téléviseurs, sélection explicite, envoi HLS/MP4 si accepté par le renderer, pause/lecture/arrêt, appareil absent, perte Wi-Fi et erreur du renderer |
| Compatibilité réseau Cast | Téléphone et TV sur le même LAN ; vérifier le comportement avec hotspot mobile, isolation client Wi-Fi et filtrage multicast |
| Réglages | Tous les profils, accélération matérielle, écran actif, reconnexion, délai live, amélioration vidéo, langue |
| Langue / RTL | Contrôle de l'interface en français/anglais/portugais/espagnol/arabe et alignement RTL |
| Robustesse | Rotation, arrière-plan/retour, perte réseau, mémoire limitée, fermeture/réouverture et absence de crash |

## Tests sur Smart TV / télécommande

- Démarrage via l'entrée Leanback et affichage paysage immersif.
- Navigation complète au D-pad : focus visible, ordre logique, activation et retour.
- Défilement de catalogue, sélection de pays, changement de source et ouverture d'une chaîne.
- Lecture, commandes Media3, erreur de flux et nouvelle tentative.
- Vérifier que les parcours TV ne régressent pas après les changements de présentation mobile.

## Critères de validation

- Tous les tests automatisés passent sur le commit candidat.
- L'APK Debug est généré et téléchargeable.
- Chaque scénario appareil requis est exécuté sur le téléphone et, séparément, sur une Smart TV.
- Aucun scénario ne provoque fermeture forcée, perte de favoris/historique/chaînes, blocage permanent ou régression de navigation.
- Toute fonction impossible à tester sur l'appareil est explicitement marquée « non testée », jamais « réussie ».


## Guide TV XMLTV — persistance et charge
- Associer l'EPG à une bibliothèque de plus de 100 chaînes ; vérifier les chaînes au-delà du premier lot.
- Ajouter deux URL XMLTV distinctes ; vérifier la coexistence des deux sources et l'affichage combiné.
- Fermer complètement l'application puis la rouvrir ; vérifier que sources et programmes sont toujours présents sans nouvel import.
- Réimporter une source : l'ancien guide reste consultable pendant le téléchargement ; après validation, le nouvel import devient actif atomiquement.
- Simuler un XML mal formé ou une interruption réseau ; vérifier que l'import temporaire est supprimé et que le guide précédent reste intact.
- Importer un XML.GZ volumineux ; vérifier le traitement en flux, les lots Room, les limites de taille et l'absence de chargement du fichier entier en mémoire.
- Rechercher un titre et une description ; filtrer par nom de chaîne ; vérifier la réactivité sur un guide volumineux.
- Supprimer une source ; vérifier que ses programmes disparaissent sans affecter les autres sources.
- Vérifier les associations par tvg-id et par nom normalisé, y compris les chaînes sans tvg-id.


## Navigateur — sécurité WebView, messages et compatibilité
- Vérifier que l'application n'enregistre plus `APTVBridge` via `addJavascriptInterface`.
- Sur WebView compatible, envoyer un message depuis le cadre principal de la page courante : une vidéo valide doit être détectée.
- Envoyer le même message depuis une origine différente, un iframe tiers, une origine avec port différent, `file:` ou `about:` : aucun résultat ne doit être ajouté.
- Rediriger HTTP vers HTTPS puis vers un autre domaine ; vérifier que seul le document final courant peut envoyer un message accepté.
- Vérifier qu'un changement de page réinitialise les détections, et que les URLs signées renouvelées sont dédupliquées sans supprimer les paramètres nécessaires au flux.
- Déclencher des mutations DOM répétées et charger une page contenant beaucoup de ressources ; vérifier que le scan est temporisé, plafonné et que les détections restent réactives.
- Ouvrir des fenêtres secondaires par clic utilisateur, les sélectionner, revenir à la fenêtre principale et les fermer ; vérifier que les popups sans geste utilisateur et au-delà de quatre fenêtres sont refusées proprement.
- Tester les redirections et liens externes dans la fenêtre principale et les fenêtres secondaires.
- Télécharger un fichier depuis FawaNews et depuis un site tiers ; vérifier le comportement du navigateur, les permissions et l'absence de crash.
- Rejouer les scénarios FawaNews : lecteur intégré, flux HLS/DASH, lecteur avec iframe, changement de source, publicité/popup, retour arrière et navigation.
- Sur une version Android System WebView sans `WEB_MESSAGE_LISTENER`, vérifier que l'application ne réexpose pas une interface JavaScript moins sûre ; la détection réseau native doit rester opérationnelle.

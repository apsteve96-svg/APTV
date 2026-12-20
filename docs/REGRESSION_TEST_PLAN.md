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


## Lecteur Media3 — matrice de résistance

### Tests automatisés
- Profils de tampon : bornes positives, ordre min/max, délais de démarrage et reprise cohérents.
- Reprise VOD : position sauvegardée, relue depuis les préférences persistantes et indépendante par URL.
- Changements rapides : les positions de deux médias VOD restent indépendantes.
- Flux en direct : aucune position VOD n'est sauvegardée.
- Vidéo courte ou presque terminée : aucune reprise inutile.
- Identité média : chaque élément chargé reçoit un `mediaId` stable correspondant à son URL.

### Tests réels obligatoires sur téléphone
1. **Changements rapides de chaîne**
   - Enchaîner 30 changements rapides, puis 100 changements en navigation continue.
   - Alterner flux HLS, DASH et MP4 ; vérifier absence d'image/son de l'ancienne chaîne après transition.
   - Vérifier que les événements tardifs d'une ancienne lecture ne remplacent pas le titre, l'état ou le diagnostic du média courant.
   - Répéter avec réseau faible et télécommande/clavier sur Android TV.

2. **HLS et DASH instables**
   - Tester manifeste valide, segments lents, segment 404, manifeste invalide, flux interrompu et flux géobloqué.
   - Vérifier BUFFERING/READY/ERROR, absence de boucle de chargement infinie et possibilité de relancer.
   - Comparer les profils STABLE, FAST_START, LOW_LATENCY et ECONOMY.
   - Tester une résolution adaptative avec variation du débit et vérifier que le mode Auto change de qualité sans figer le lecteur.

3. **Réseau et reconnexion**
   - Couper/rétablir Wi-Fi, basculer Wi-Fi/données mobiles et activer/désactiver le mode avion pendant la lecture.
   - Tester perte DNS, serveur hors ligne, timeout, HTTP 403/404/500 et coupure pendant un segment.
   - Vérifier le retour à READY après reconnexion, sinon afficher une erreur exploitable et permettre une nouvelle tentative manuelle.
   - Vérifier que le paramètre de reconnexion automatique est réellement appliqué ; ne pas le considérer comme validé par la seule présence du réglage.

4. **Fermeture et redémarrage**
   - Lire une VOD plus de 2 minutes, attendre une sauvegarde, fermer l'application normalement, puis la relancer.
   - Vérifier la reprise à la dernière position enregistrée, et non au début.
   - Répéter après arrêt forcé et redémarrage du téléphone ; noter que l'arrêt forcé peut empêcher le dernier événement de sauvegarde.
   - Vérifier qu'un flux live repart au début/à sa position live et qu'une vidéo terminée ne reprend pas près de la fin.

5. **Qualité, audio et sous-titres**
   - Tester Auto et chaque résolution disponible sur HLS/DASH adaptatif.
   - Changer plusieurs fois de qualité pendant la lecture et vérifier la reprise sans écran noir.
   - Sélectionner chaque piste audio disponible, revenir à Auto, puis tester une piste audio absente/incompatible.
   - Activer, changer et désactiver les sous-titres ; vérifier les pistes WebVTT/TTML/CEA si proposées par la source.
   - Changer de chaîne et confirmer que les choix précédents ne s'appliquent pas à tort à une piste incompatible.

6. **Téléphone ↔ Cast ↔ téléphone**
   - Démarrer en local, transférer vers Google Cast, vérifier le son/l'image et l'état distant.
   - Reprendre la lecture sur le téléphone, puis transférer de nouveau.
   - Répéter pendant pause, buffering et changement de chaîne.
   - Tester perte du Wi-Fi, déconnexion du récepteur et récepteur indisponible ; le lecteur local doit rester récupérable.
   - Tester DLNA séparément : son comportement et ses capacités ne sont pas identiques à Google Cast.

**Critère de validation :** aucune régression bloquante, aucun crash, état de lecture cohérent, reprise VOD vérifiée et retour local/Cast fonctionnel. Les essais de réseau, codecs, pistes et récepteurs doivent être réalisés sur des appareils physiques avec des flux de test autorisés.


## Bibliothèque TV — import progressif, favoris, recherche et disponibilité

### Import M3U progressif et reprise
- Importer une playlist de plusieurs milliers de lignes : le téléchargement écrit dans un fichier privé persistant, sans charger le corps complet en mémoire.
- Vérifier l'incrément de progression du téléchargement et l'ajout/persistance des lots de 250 chaînes.
- Interrompre volontairement la connexion après quelques centaines de kilo-octets, relancer la même URL et vérifier l'envoi HTTP Range/If-Range quand le serveur le prend en charge.
- Tester un serveur qui ignore Range (HTTP 200) : l'import doit recommencer proprement sans concaténer deux versions.
- Tester un serveur sans ETag/Last-Modified, une réponse 206 cohérente, une réponse 416 et un changement d'ETag.
- Fermer l'application pendant le téléchargement : au prochain démarrage, APTV doit reprendre automatiquement l'URL en attente avec HTTP Range/If-Range si le serveur le permet.
- Fermer l'application après téléchargement complet mais avant la fin de l'import ; au prochain démarrage, l'URL et le fichier complet doivent être réutilisés, puis les lots déjà importés dédupliqués.
- Vérifier qu'un échec ne supprime pas les chaînes déjà présentes et que la reprise ne remplace jamais la bibliothèque entière.
- Limites actuelles de l'import M3U : 12 Mo et 10 000 chaînes par source. Les sources JSON Famelack conservent leur chemin d'import distinct.

### Favoris et sauvegarde
- Ajouter/retirer plusieurs favoris très rapidement ; simuler des écritures asynchrones dans le désordre et vérifier que l'ancienne photographie ne remplace pas la plus récente.
- Fermer/relancer l'application et vérifier la persistance Room.
- Exporter puis restaurer une sauvegarde contenant bibliothèque, favoris, historique et playlists ; vérifier que les favoris sont bien conservés.
- La synchronisation couverte ici est celle de l'état UI vers le stockage local Room ; une synchronisation cloud multi-appareils n'est pas implémentée par ce changement.

### Recherche
- Vérifier recherche insensible à la casse sur nom, groupe, identifiant TVG, source, pays, région, catégorie et langue.
- Vérifier que les champs normalisés sont indexés une seule fois par version de bibliothèque, et que les frappes successives ne reconstruisent pas les chaînes normalisées.
- Tester 10 000 chaînes, filtre de catégorie, favoris et historique.

### Disponibilité facultative
- Le contrôle est manuel et limité aux 20 premiers résultats filtrés ; il ne lance aucun scan automatique du catalogue.
- Vérifier HEAD puis GET Range pour les serveurs qui refusent HEAD.
- Distinguer accessible, hors ligne (404/410), protégé (401/403) et état à vérifier ; un 403 ne doit jamais être annoncé comme chaîne hors ligne.
- Comparer le résultat avec la lecture réelle : une réponse HTTP positive ne garantit pas que le manifeste, les segments ou le codec fonctionneront.
- Vérifier que le contrôle reste borné à quatre requêtes simultanées et que l'annulation/quitter l'écran ne bloque pas l'interface.

### Sources et non-régression
- Importer IPTV-ORG, Famelack, Free-TV et une playlist personnelle dans n'importe quel ordre.
- Vérifier qu'une nouvelle source ajoute les nouvelles URL, actualise les doublons par URL et ne supprime aucune autre chaîne déjà stockée.
- Vérifier que les chaînes personnelles restent lisibles même si Famelack est inaccessible.


## Interface, accessibilité et langues — Mobile / Smart TV

### Défilement et écrans mobiles
- Parcourir TV Direct sur téléphone : le geste vertical doit faire défiler une seule surface, sans liste de chaînes ou EPG qui capture le geste dans un second conteneur.
- Afficher 100 chaînes, puis demander 100 de plus ; vérifier que l'écran reste fluide et que la bibliothèque complète demeure consultable par pagination.
- Répéter avec 320 dp de largeur, 360 dp, écran en paysage, clavier affiché, police système à 1,3× et 2,0×.
- Vérifier les URL longues, noms de chaînes très longs, descriptions EPG multilignes, noms de sources XMLTV et messages d'erreur : aucun bouton ne doit être masqué ni rendre la page inutilisable.
- Tester sur appareil pliable en position fermée, ouverte et multi-fenêtre ; vérifier que les largeurs recalculent la mise en page sans perdre les champs saisis ou l'état de navigation.

### Accessibilité
- Utiliser TalkBack : les boutons favoris doivent annoncer « Ajouter aux favoris » / « Retirer des favoris », la lecture doit annoncer le nom de la chaîne et le Cast son action.
- Parcourir tous les champs et actions avec le clavier externe ; aucun contrôle ne doit être inaccessible au focus.
- Vérifier les cibles de toucher, l'ordre de focus, le contraste du focus et les états sélectionnés.
- Vérifier les contrôles RadioButton / Switch des réglages avec TalkBack, y compris leur état activé/désactivé.

### Cinq langues et RTL
- Parcourir Accueil, TV Direct, EPG et chaque catégorie Réglages en français, anglais, portugais, espagnol et arabe.
- Confirmer que les libellés visibles ne retombent pas sur des clés techniques et que les textes longs se replient sans couper les boutons.
- En arabe, vérifier le sens de lecture, l'alignement, les champs, les onglets horizontaux, les cartes, les listes, les flèches et l'ordre logique du focus.
- Vérifier que les URLs, identifiants TVG et codes ISO restent lisibles de gauche à droite dans le contexte RTL.

### Expériences Mobile et Smart TV
- Sur Mobile : interactions tactiles, champs adaptés au clavier, défilement vertical, cibles accessibles.
- Sur Smart TV : navigation D-pad, focus visible, activation par OK/Entrée, retour système, sélection de chaînes et réglages sans écran tactile.
- Vérifier que les fonctionnalités essentielles restent communes : catalogue, sources personnelles, favoris, historique, EPG, lecture, Cast/DLNA et sauvegarde.
- Ne pas fusionner la branche tant que les tests TalkBack, clavier, télécommande, appareils pliables et tests physiques ne sont pas exécutés.

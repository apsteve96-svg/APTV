package com.aptv.app.i18n

import android.content.Context
import java.util.Locale

fun AppLanguage.isRightToLeft(): Boolean = this == AppLanguage.ARABIC

enum class AppLanguage(val code: String, val nativeName: String) {
    FRENCH("fr", "Français"),
    ENGLISH("en", "English"),
    PORTUGUESE("pt", "Português"),
    SPANISH("es", "Español"),
    ARABIC("ar", "العربية");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            values().firstOrNull { it.code == code } ?: FRENCH
    }
}

object AppLanguageRepository {
    private const val PREFS = "aptv_language"
    private const val KEY = "selected_language"

    fun load(context: Context): AppLanguage {
        val saved = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        if (saved != null) return AppLanguage.fromCode(saved)
        return AppLanguage.fromCode(Locale.getDefault().language)
    }

    fun save(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY, language.code).apply()
    }
}

fun tr(language: AppLanguage, key: String): String {
    val translations = mapOf(
        "home" to listOf("Accueil", "Home", "Início", "Inicio", "الرئيسية"),
        "browser" to listOf("Navigateur", "Browser", "Navegador", "Navegador", "المتصفح"),
        "player" to listOf("Lecteur", "Player", "Reprodutor", "Reproductor", "المشغل"),
        "live_tv" to listOf("TV Direct", "Live TV", "TV ao vivo", "TV en directo", "البث التلفزيوني"),
        "settings" to listOf("Réglages", "Settings", "Definições", "Ajustes", "الإعدادات"),
        "welcome" to listOf("Bienvenue sur APTV !", "Welcome to APTV!", "Bem-vindo ao APTV!", "¡Bienvenido a APTV!", "مرحباً بك في APTV!"),
        "tagline" to listOf("Votre monde de divertissement à portée de main.", "Your entertainment world at your fingertips.", "O seu mundo de entretenimento ao seu alcance.", "Tu mundo de entretenimiento al alcance de tu mano.", "عالم الترفيه بين يديك."),
        "quick_access" to listOf("Accès rapide", "Quick access", "Acesso rápido", "Acceso rápido", "وصول سريع"),
        "channels_guide" to listOf("Chaînes et guide TV", "Channels and TV guide", "Canais e guia de TV", "Canales y guía de TV", "القنوات ودليل التلفاز"),
        "free_films" to listOf("Films gratuits", "Free movies", "Filmes gratuitos", "Películas gratis", "أفلام مجانية"),
        "explore_web" to listOf("Explorer le Web", "Browse the web", "Explorar a Web", "Explorar la web", "تصفح الإنترنت"),
        "play_video" to listOf("Lire une vidéo", "Play a video", "Reproduzir vídeo", "Reproducir vídeo", "تشغيل فيديو"),
        "enter_web" to listOf("Entrez une adresse web...", "Enter a web address...", "Introduza um endereço web...", "Introduce una dirección web...", "أدخل عنوان موقع..."),
        "open" to listOf("Ouvrir", "Open", "Abrir", "Abrir", "فتح"),
        "resume_browsing" to listOf("Reprendre la navigation", "Resume browsing", "Continuar a navegação", "Continuar navegando", "متابعة التصفح"),
        "open_player" to listOf("Accéder au lecteur", "Open player", "Abrir reprodutor", "Abrir reproductor", "فتح المشغل"),
        "free_series" to listOf("Films et séries gratuits", "Free movies and series", "Filmes e séries gratuitos", "Películas y series gratis", "أفلام ومسلسلات مجانية"),
        "favorites" to listOf("Sites favoris", "Favorite sites", "Sites favoritos", "Sitios favoritos", "المواقع المفضلة"),
        "recent_sites" to listOf("Derniers sites visités", "Recently visited sites", "Sites visitados recentemente", "Sitios visitados recientemente", "المواقع التي زرتها مؤخراً"),
        "recent_videos" to listOf("Dernières vidéos", "Recent videos", "Vídeos recentes", "Vídeos recientes", "الفيديوهات الأخيرة"),
        "no_site_history" to listOf("Aucun site visité pour le moment.", "No websites visited yet.", "Ainda não visitou nenhum site.", "Todavía no has visitado ningún sitio.", "لم تتم زيارة أي موقع بعد."),
        "no_video_history" to listOf("Aucune vidéo lue pour le moment.", "No videos played yet.", "Ainda não reproduziu nenhum vídeo.", "Todavía no has reproducido ningún vídeo.", "لم يتم تشغيل أي فيديو بعد."),
        "language" to listOf("Langue de l’application", "App language", "Idioma da aplicação", "Idioma de la aplicación", "لغة التطبيق"),
        "language_help" to listOf("Choisissez la langue de toute l’interface APTV.", "Choose the language for the APTV interface.", "Escolha o idioma de toda a interface APTV.", "Elige el idioma de toda la interfaz APTV.", "اختر لغة واجهة APTV."),
        "language_saved" to listOf("La langue est appliquée immédiatement.", "Language changes apply immediately.", "O idioma é aplicado imediatamente.", "El idioma se aplica inmediatamente.", "يتم تطبيق اللغة فوراً."),
        "playback" to listOf("Lecture", "Playback", "Reprodução", "Reproducción", "التشغيل"),
        "buffer_network" to listOf("Buffer & Réseau", "Buffer & Network", "Buffer e Rede", "Buffer y red", "التخزين المؤقت والشبكة"),
        "app" to listOf("Application", "App", "Aplicação", "Aplicación", "التطبيق"),
        "browser_settings" to listOf("Navigateur", "Browser", "Navegador", "Navegador", "المتصفح"),
        "app_settings_title" to listOf("Paramètres", "Settings", "Definições", "Ajustes", "الإعدادات"),
        "live_tv_title" to listOf("TÉLÉVISION EN DIRECT", "LIVE TELEVISION", "TELEVISÃO AO VIVO", "TELEVISIÓN EN DIRECTO", "التلفزيون المباشر"),
        "internet_tv" to listOf("Télévision par Internet", "Internet television", "Televisão pela Internet", "Televisión por Internet", "التلفزيون عبر الإنترنت"),
        "public_channels" to listOf("1 · Chaînes publiques par pays", "1 · Public channels by country", "1 · Canais públicos por país", "1 · Canales públicos por país", "١ · القنوات العامة حسب البلد"),
        "load_channels" to listOf("Charger les chaînes", "Load channels", "Carregar canais", "Cargar canales", "تحميل القنوات"),
        "my_tv_library" to listOf("MA BIBLIOTHÈQUE TV", "MY TV LIBRARY", "A MINHA BIBLIOTECA TV", "MI BIBLIOTECA TV", "مكتبتي التلفزيونية"),
        "all" to listOf("Toutes", "All", "Todas", "Todas", "الكل"),
        "history" to listOf("Historique", "History", "Histórico", "Historial", "السجل"),
        "search_channel" to listOf("Rechercher une chaîne", "Search channels", "Pesquisar canais", "Buscar canales", "ابحث عن قناة"),
        "no_channels" to listOf("Aucune chaîne disponible.", "No channels available.", "Nenhum canal disponível.", "No hay canales disponibles.", "لا توجد قنوات متاحة."),
        "remove" to listOf("Retirer", "Remove", "Remover", "Quitar", "إزالة"),
        "save" to listOf("Enregistrer", "Save", "Guardar", "Guardar", "حفظ"),
        "settings_language" to listOf("Langue", "Language", "Idioma", "Idioma", "اللغة"),
        "epg_title" to listOf("GUIDE TV INTELLIGENT (EPG)", "SMART TV GUIDE (EPG)", "GUIA DE TV INTELIGENTE (EPG)", "GUÍA DE TV INTELIGENTE (EPG)", "دليل التلفزيون الذكي"),
        "epg_intro" to listOf("Associez les programmes à toute la bibliothèque. Plusieurs sources XMLTV peuvent être conservées sur cet appareil.", "Match programmes across your whole library. Multiple XMLTV sources can be kept on this device.", "Associe programas a toda a biblioteca. Várias fontes XMLTV podem ser guardadas neste dispositivo.", "Asocia programas a toda la biblioteca. Puedes conservar varias fuentes XMLTV en este dispositivo.", "اربط البرامج بكامل مكتبتك. يمكنك حفظ عدة مصادر XMLTV على هذا الجهاز."),
        "epg_source_name" to listOf("Nom de la source (facultatif)", "Source name (optional)", "Nome da fonte (opcional)", "Nombre de la fuente (opcional)", "اسم المصدر (اختياري)"),
        "epg_url" to listOf("URL XMLTV / XML.GZ", "XMLTV / XML.GZ URL", "URL XMLTV / XML.GZ", "URL XMLTV / XML.GZ", "رابط XMLTV / XML.GZ"),
        "epg_add_refresh" to listOf("Ajouter / actualiser cette source", "Add / refresh this source", "Adicionar / atualizar esta fonte", "Añadir / actualizar esta fuente", "إضافة / تحديث هذا المصدر"),
        "epg_sources_saved" to listOf("SOURCES XMLTV ENREGISTRÉES", "SAVED XMLTV SOURCES", "FONTES XMLTV GUARDADAS", "FUENTES XMLTV GUARDADAS", "مصادر XMLTV المحفوظة"),
        "edit" to listOf("Modifier", "Edit", "Editar", "Editar", "تعديل"),
        "delete" to listOf("Supprimer", "Delete", "Eliminar", "Eliminar", "حذف"),
        "epg_current_7days" to listOf("En cours + 7 jours", "Now + 7 days", "Agora + 7 dias", "Ahora + 7 días", "الآن + 7 أيام"),
        "epg_all_history" to listOf("Tout l’historique", "All history", "Todo o histórico", "Todo el historial", "كل السجل"),
        "epg_search" to listOf("Rechercher un programme ou une description", "Search programmes or descriptions", "Pesquisar programas ou descrições", "Buscar programas o descripciones", "ابحث عن البرامج أو الأوصاف"),
        "epg_filter_channel" to listOf("Filtrer par chaîne (Toutes ou nom exact)", "Filter by channel (All or exact name)", "Filtrar por canal (Todos ou nome exato)", "Filtrar por canal (Todos o nombre exacto)", "تصفية حسب القناة (الكل أو الاسم الدقيق)"),
        "epg_results" to listOf("Résultats", "Results", "Resultados", "Resultados", "النتائج"),
        "epg_library" to listOf("Bibliothèque", "Library", "Biblioteca", "Biblioteca", "المكتبة"),
        "epg_no_match" to listOf("Aucun programme correspondant. Vérifiez les identifiants TVG du guide et de vos chaînes.", "No matching programmes. Check the guide and channel TVG IDs.", "Nenhum programa correspondente. Verifique os IDs TVG do guia e dos canais.", "No hay programas coincidentes. Comprueba los ID TVG de la guía y los canales.", "لا توجد برامج مطابقة. تحقق من معرفات TVG في الدليل والقنوات."),
        "epg_live" to listOf("EN COURS", "LIVE NOW", "A DECORRER", "EN DIRECTO", "يعرض الآن"),
        "epg_progress" to listOf("Progression", "Progress", "Progresso", "Progreso", "التقدم"),
        "epg_add_sources_hint" to listOf("Ajoutez une ou plusieurs sources XMLTV. Les guides seront conservés sur cet appareil.", "Add one or more XMLTV sources. Guides are stored on this device.", "Adicione uma ou mais fontes XMLTV. Os guias ficam guardados neste dispositivo.", "Añade una o varias fuentes XMLTV. Las guías se guardan en este dispositivo.", "أضف مصدراً واحداً أو أكثر من XMLTV. سيتم حفظ الأدلة على هذا الجهاز."),
        "epg_importing" to listOf("Import en cours. Les programmes précédemment enregistrés restent disponibles.", "Importing. Previously saved programmes remain available.", "Importação em curso. Os programas guardados anteriormente continuam disponíveis.", "Importando. Los programas guardados anteriormente siguen disponibles.", "جارٍ الاستيراد. ستظل البرامج المحفوظة سابقاً متاحة."),
        "epg_import_success" to listOf("programmes importés et enregistrés.", "programmes imported and saved.", "programas importados e guardados.", "programas importados y guardados.", "تم استيراد البرامج وحفظها."),
        "epg_source_removed" to listOf("Source supprimée.", "Source deleted.", "Fonte eliminada.", "Fuente eliminada.", "تم حذف المصدر."),
        "epg_invalid_url" to listOf("Saisissez une URL HTTP ou HTTPS valide.", "Enter a valid HTTP or HTTPS URL.", "Introduza um URL HTTP ou HTTPS válido.", "Introduce una URL HTTP o HTTPS válida.", "أدخل رابط HTTP أو HTTPS صالحاً."),
        "epg_no_programmes" to listOf("Aucun programme XMLTV exploitable trouvé.", "No usable XMLTV programmes found.", "Não foram encontrados programas XMLTV utilizáveis.", "No se encontraron programas XMLTV utilizables.", "لم يتم العثور على برامج XMLTV صالحة."),
        "settings_active_profile" to listOf("Profil actif", "Active profile", "Perfil ativo", "Perfil activo", "الملف النشط"),
        "settings_autoplay" to listOf("Lecture automatique", "Autoplay", "Reprodução automática", "Reproducción automática", "التشغيل التلقائي"),
        "settings_autoplay_desc" to listOf("Démarrer automatiquement les vidéos ouvertes.", "Automatically start opened videos.", "Iniciar automaticamente os vídeos abertos.", "Iniciar automáticamente los vídeos abiertos.", "تشغيل مقاطع الفيديو المفتوحة تلقائياً."),
        "settings_keep_screen" to listOf("Garder l'écran allumé", "Keep screen on", "Manter o ecrã ligado", "Mantener la pantalla encendida", "إبقاء الشاشة قيد التشغيل"),
        "settings_keep_screen_desc" to listOf("Empêcher la mise en veille pendant la lecture.", "Prevent sleep during playback.", "Impedir o modo de suspensão durante a reprodução.", "Evitar la suspensión durante la reproducción.", "منع إيقاف الشاشة أثناء التشغيل."),
        "settings_image" to listOf("AMÉLIORATION DE L’IMAGE", "PICTURE ENHANCEMENT", "MELHORIA DE IMAGEM", "MEJORA DE IMAGEN", "تحسين الصورة"),
        "settings_standard_desc" to listOf("Lecture matérielle normale, consommation minimale.", "Normal hardware playback, minimal power use.", "Reprodução normal por hardware, consumo mínimo.", "Reproducción normal por hardware, consumo mínimo.", "تشغيل عادي عبر العتاد مع استهلاك منخفض."),
        "settings_gpu_desc" to listOf("Correction légère de luminosité, contraste et couleurs.", "Light brightness, contrast and colour correction.", "Correção ligeira de brilho, contraste e cores.", "Corrección ligera de brillo, contraste y color.", "تصحيح خفيف للسطوع والتباين والألوان."),
        "settings_gpu_compat" to listOf("Compatibilité GPU", "GPU compatibility", "Compatibilidade GPU", "Compatibilidad GPU", "توافق معالج الرسوميات"),
        "settings_compatible" to listOf("Compatible", "Compatible", "Compatível", "Compatible", "متوافق"),
        "settings_limited" to listOf("Limitée", "Limited", "Limitada", "Limitada", "محدود"),
        "settings_buffer_min" to listOf("Buffer minimal", "Minimum buffer", "Buffer mínimo", "Buffer mínimo", "الحد الأدنى للتخزين المؤقت"),
        "settings_buffer_max" to listOf("Buffer maximal", "Maximum buffer", "Buffer máximo", "Buffer máximo", "الحد الأقصى للتخزين المؤقت"),
        "settings_before_start" to listOf("Avant démarrage", "Before playback", "Antes de iniciar", "Antes de iniciar", "قبل بدء التشغيل"),
        "settings_after_interrupt" to listOf("Après interruption", "After interruption", "Após interrupção", "Tras interrupción", "بعد الانقطاع"),
        "settings_live_delay" to listOf("Décalage du direct — 30 secondes", "Live delay — 30 seconds", "Atraso da emissão — 30 segundos", "Retraso del directo — 30 segundos", "تأخير البث المباشر — 30 ثانية"),
        "settings_reconnect" to listOf("Reconnexion automatique", "Automatic reconnection", "Reconexão automática", "Reconexión automática", "إعادة الاتصال تلقائياً"),
        "settings_reconnect_desc" to listOf("Réessayer les erreurs réseau temporaires (3 tentatives maximum).", "Retry temporary network errors (up to 3 attempts).", "Repetir erros temporários de rede (até 3 tentativas).", "Reintentar errores temporales de red (hasta 3 intentos).", "إعادة محاولة أخطاء الشبكة المؤقتة (حتى 3 محاولات)."),
        "settings_save_history" to listOf("Enregistrer l'historique", "Save history", "Guardar histórico", "Guardar historial", "حفظ السجل"),
        "settings_clear_history" to listOf("Effacer l'historique de navigation", "Clear browsing history", "Limpar histórico de navegação", "Borrar historial de navegación", "مسح سجل التصفح"),
        "settings_history_cleared" to listOf("Historique de navigation effacé.", "Browsing history cleared.", "Histórico de navegação apagado.", "Historial de navegación borrado.", "تم مسح سجل التصفح."),
        "settings_favorites_hint" to listOf("Les favoris s'ajoutent avec l'étoile du navigateur.", "Add favourites with the browser star.", "Adicione favoritos com a estrela do navegador.", "Añade favoritos con la estrella del navegador.", "أضف المفضلة باستخدام نجمة المتصفح."),
        "settings_device" to listOf("Appareil", "Device", "Dispositivo", "Dispositivo", "الجهاز"),
        "settings_android" to listOf("Android", "Android", "Android", "Android", "أندرويد"),
        "settings_github_diagnostics" to listOf("DIAGNOSTICS AUTOMATIQUES GITHUB", "GITHUB AUTOMATIC DIAGNOSTICS", "DIAGNÓSTICO AUTOMÁTICO GITHUB", "DIAGNÓSTICOS AUTOMÁTICOS GITHUB", "تشخيصات GitHub التلقائية"),
        "settings_github_token" to listOf("Jeton GitHub (fine-grained)", "GitHub token (fine-grained)", "Token GitHub (granular)", "Token GitHub (granular)", "رمز GitHub محدود الصلاحيات"),
        "settings_save_enable" to listOf("Enregistrer et activer l'envoi automatique", "Save and enable automatic reporting", "Guardar e ativar o envio automático", "Guardar y activar el envío automático", "حفظ وتفعيل الإرسال التلقائي"),
        "show_more_channels" to listOf("Afficher 100 chaînes supplémentaires", "Show 100 more channels", "Mostrar mais 100 canais", "Mostrar 100 canales más", "عرض 100 قناة إضافية"),
        "show_more_programmes" to listOf("Afficher 100 programmes supplémentaires", "Show 100 more programmes", "Mostrar mais 100 programas", "Mostrar 100 programas más", "عرض 100 برنامج إضافي"),
        "tv_remote_hint" to listOf("Télécommande : utilisez les flèches pour parcourir, OK pour sélectionner, Retour pour revenir.", "Remote: use arrows to browse, OK to select, Back to return.", "Comando: use as setas para navegar, OK para selecionar, Voltar para regressar.", "Mando: usa las flechas para navegar, OK para seleccionar y Atrás para volver.", "جهاز التحكم: استخدم الأسهم للتنقل وOK للاختيار والرجوع للعودة."),
        "mobile_hint" to listOf("Faites défiler pour parcourir les sources, le guide et votre bibliothèque.", "Scroll to browse sources, the guide and your library.", "Deslize para percorrer fontes, guia e biblioteca.", "Desliza para recorrer fuentes, guía y biblioteca.", "مرر الشاشة لتصفح المصادر والدليل والمكتبة."),
        "epg_download" to listOf("Téléchargement et import par lots…", "Downloading and importing in batches…", "A transferir e importar em lotes…", "Descargando e importando por lotes…", "جارٍ التنزيل والاستيراد على دفعات…"),
        "epg_results_count" to listOf("Résultats", "Results", "Resultados", "Resultados", "النتائج"),
        "epg_library_count" to listOf("Bibliothèque", "Library", "Biblioteca", "Biblioteca", "المكتبة"),
        "live_intro" to listOf("Retrouvez vos chaînes, vos favoris et vos sources au même endroit. La disponibilité dépend du diffuseur et du pays.", "Find your channels, favourites and sources in one place. Availability depends on the broadcaster and country.", "Encontre canais, favoritos e fontes num só lugar. A disponibilidade depende do emissor e do país.", "Encuentra canales, favoritos y fuentes en un solo lugar. La disponibilidad depende del emisor y del país.", "اعثر على قنواتك ومفضلاتك ومصادرك في مكان واحد. يعتمد التوفر على جهة البث والبلد."),
        "catalogue_intro" to listOf("Choisissez une source, indiquez un pays (code ISO à 2 lettres) ou chargez le catalogue mondial. Les imports s’ajoutent sans effacer les chaînes existantes.", "Choose a source, enter a country (2-letter ISO code), or load the world catalogue. Imports are added without deleting existing channels.", "Escolha uma fonte, indique um país (código ISO de 2 letras) ou carregue o catálogo mundial. As importações são adicionadas sem apagar canais existentes.", "Elige una fuente, indica un país (código ISO de 2 letras) o carga el catálogo mundial. Las importaciones se añaden sin borrar canales existentes.", "اختر مصدراً أو أدخل رمز بلد من حرفين أو حمّل الدليل العالمي. تتم إضافة القنوات دون حذف القنوات الحالية."),
        "freetv_world_only" to listOf("Free-TV propose ici son catalogue mondial. Le choix d’un pays n’est pas disponible pour cette source.", "Free-TV provides its world catalogue here. Country selection is not available for this source.", "O Free-TV disponibiliza aqui o catálogo mundial. Não é possível escolher um país nesta fonte.", "Free-TV ofrece aquí su catálogo mundial. Esta fuente no permite elegir un país.", "يوفر Free-TV هنا الدليل العالمي. اختيار بلد غير متاح لهذا المصدر."),
        "country_code_label" to listOf("Code pays ISO-2 (ex. BJ, CI, SN, TG, NG)", "ISO-2 country code (e.g. BJ, CI, SN, TG, NG)", "Código do país ISO-2 (ex. BJ, CI, SN, TG, NG)", "Código de país ISO-2 (p. ej. BJ, CI, SN, TG, NG)", "رمز البلد ISO-2 (مثلاً BJ، CI، SN، TG، NG)"),
        "load_world" to listOf("Charger le catalogue mondial", "Load world catalogue", "Carregar catálogo mundial", "Cargar catálogo mundial", "تحميل الدليل العالمي"),
        "add_playlist" to listOf("Ou ajoutez votre propre liste M3U / M3U8 :", "Or add your own M3U / M3U8 playlist:", "Ou adicione a sua própria lista M3U / M3U8:", "O añade tu propia lista M3U / M3U8:", "أو أضف قائمة M3U / M3U8 الخاصة بك:"),
        "playlist_url" to listOf("URL de playlist M3U / M3U8", "M3U / M3U8 playlist URL", "URL da lista M3U / M3U8", "URL de lista M3U / M3U8", "رابط قائمة M3U / M3U8"),
        "playlist_name" to listOf("Nom à donner à cette playlist", "Name for this playlist", "Nome desta lista", "Nombre de esta lista", "اسم هذه القائمة"),
        "save_playlist" to listOf("Enregistrer dans ma bibliothèque", "Save to my library", "Guardar na minha biblioteca", "Guardar en mi biblioteca", "حفظ في مكتبتي"),
        "saved_playlists" to listOf("MES PLAYLISTS ENREGISTRÉES", "MY SAVED PLAYLISTS", "AS MINHAS LISTAS GUARDADAS", "MIS LISTAS GUARDADAS", "قوائمي المحفوظة"),
        "network_receiver" to listOf("Récepteur satellite réseau", "Network satellite receiver", "Recetor de satélite em rede", "Receptor satelital de red", "جهاز استقبال الأقمار الصناعية عبر الشبكة"),
        "receiver_intro" to listOf("Compatible avec les récepteurs Enigma2 / OpenWebif accessibles sur le même réseau Wi-Fi.", "Works with Enigma2 / OpenWebif receivers on the same Wi-Fi network.", "Compatível com recetores Enigma2 / OpenWebif na mesma rede Wi-Fi.", "Compatible con receptores Enigma2 / OpenWebif en la misma red Wi-Fi.", "متوافق مع أجهزة Enigma2 / OpenWebif على شبكة Wi-Fi نفسها."),
        "receiver_address" to listOf("Adresse du récepteur", "Receiver address", "Endereço do recetor", "Dirección del receptor", "عنوان جهاز الاستقبال"),
        "import_bouquets" to listOf("Importer les bouquets", "Import channel bouquets", "Importar bouquets", "Importar listas de canales", "استيراد باقات القنوات"),
        "retry_playback" to listOf("Réessayer la lecture", "Retry playback", "Tentar novamente", "Reintentar reproducción", "إعادة محاولة التشغيل"),
        "library_saved_hint" to listOf("Favoris et historique sont conservés sur cet appareil, même après fermeture de l’application.", "Favourites and history stay on this device after the app closes.", "Os favoritos e o histórico permanecem neste dispositivo após fechar a aplicação.", "Los favoritos y el historial permanecen en este dispositivo al cerrar la aplicación.", "تظل المفضلة والسجل محفوظين على هذا الجهاز بعد إغلاق التطبيق."),
        "settings_ai_note" to listOf("Le mode IA reste désactivé : aucun modèle neuronal temps réel n’est encore intégré ni validé.", "AI mode remains disabled: no real-time neural model has been integrated and validated.", "O modo IA continua desativado: ainda não foi integrado nem validado qualquer modelo neuronal em tempo real.", "El modo IA sigue desactivado: todavía no se ha integrado ni validado ningún modelo neuronal en tiempo real.", "يظل وضع الذكاء الاصطناعي معطلاً: لم يتم دمج أو اعتماد نموذج عصبي فوري بعد."),
        "settings_quality_note" to listOf("La qualité vidéo se choisit dans le lecteur, parmi les résolutions réellement proposées par le flux.", "Choose video quality in the player from resolutions actually offered by the stream.", "Escolha a qualidade no leitor entre as resoluções disponibilizadas pelo fluxo.", "Elige la calidad en el reproductor entre las resoluciones que ofrece el flujo.", "اختر جودة الفيديو من المشغل وفق الدقات التي يوفرها البث."),
        "settings_quality" to listOf("Qualité vidéo", "Video quality", "Qualidade de vídeo", "Calidad de vídeo", "جودة الفيديو"),
        "settings_auto" to listOf("Automatique", "Automatic", "Automática", "Automática", "تلقائي"),
        "settings_network_adaptation" to listOf("Adaptation au réseau", "Network adaptation", "Adaptação à rede", "Adaptación de red", "التكيف مع الشبكة"),
        "settings_enabled" to listOf("Activée", "Enabled", "Ativada", "Activada", "مفعّل"),
        "settings_buffer_note" to listOf("La qualité et le débit sont ajustés par la sélection adaptative Media3. Le décalage de 30 s est une cible de lecture en retard sur le direct, pas 30 s de téléchargement garanti.", "Quality and bitrate are adjusted by Media3 adaptive selection. The 30-second delay is a live playback target, not a guaranteed download.", "A qualidade e a taxa são ajustadas pela seleção adaptativa Media3. O atraso de 30 s é um objetivo de reprodução em diferido, não um download garantido.", "La calidad y la tasa se ajustan mediante la selección adaptativa de Media3. El retraso de 30 s es un objetivo de reproducción, no una descarga garantizada.", "يتم ضبط الجودة ومعدل البت بواسطة Media3 التكيفي. تأخير 30 ثانية هو هدف لتأخير البث وليس تنزيلًا مضموناً."),
        "settings_profile_note" to listOf("Changer de profil pendant une lecture relance brièvement le lecteur à la même position.", "Changing the profile during playback briefly restarts the player at the same position.", "Alterar o perfil durante a reprodução reinicia brevemente o leitor na mesma posição.", "Cambiar el perfil durante la reproducción reinicia brevemente el reproductor en la misma posición.", "يؤدي تغيير الملف أثناء التشغيل إلى إعادة تشغيل المشغل لفترة وجيزة من الموضع نفسه."),
        "settings_github_help" to listOf("Pour envoyer automatiquement les erreurs à GitHub, ajoutez un jeton limité au dépôt APTV avec la permission Issues : Read and write. Il est chiffré sur l’appareil et n’est jamais intégré au code source.", "To automatically report errors to GitHub, add a repository-scoped token with Issues: Read and write permission. It is encrypted on-device and never included in source code.", "Para enviar erros automaticamente ao GitHub, adicione um token limitado ao repositório APTV com permissão Issues: Read and write. É cifrado no dispositivo e nunca incluído no código-fonte.", "Para enviar errores automáticamente a GitHub, añade un token limitado al repositorio APTV con permiso Issues: Read and write. Se cifra en el dispositivo y nunca se incluye en el código fuente.", "لإرسال الأخطاء تلقائياً إلى GitHub، أضف رمزاً محدوداً لمستودع APTV بصلاحية Issues: Read and write. يتم تشفيره على الجهاز ولا يضاف إلى الشيفرة المصدرية."),
        "cast" to listOf("Caster vers un appareil", "Cast to a device", "Transmitir para um dispositivo", "Enviar a un dispositivo", "الإرسال إلى جهاز"),
        "settings_disabled" to listOf("Désactivée", "Disabled", "Desativada", "Desactivada", "معطّل"),
        "settings_standard" to listOf("Standard", "Standard", "Padrão", "Estándar", "قياسي"),
        "settings_enhanced_gpu" to listOf("Amélioré — GPU", "Enhanced — GPU", "Melhorado — GPU", "Mejorado — GPU", "محسّن — GPU"),
        "settings_profile_auto" to listOf("Auto (recommandé)", "Auto (recommended)", "Auto (recomendado)", "Auto (recomendado)", "تلقائي (موصى به)"),
        "settings_profile_stable" to listOf("Stable Buffer", "Stable Buffer", "Buffer estável", "Buffer estable", "تخزين مؤقت مستقر"),
        "settings_profile_fast" to listOf("Démarrage rapide", "Fast start", "Início rápido", "Inicio rápido", "بدء سريع"),
        "settings_profile_low_latency" to listOf("Faible latence", "Low latency", "Baixa latência", "Baja latencia", "زمن استجابة منخفض"),
        "settings_profile_economy" to listOf("Économie", "Economy", "Económico", "Ahorro", "اقتصادي"),
        "settings_profile_auto_desc" to listOf("Choisit au démarrage selon la mémoire de l'appareil et le débit estimé par Android.", "Chooses at startup based on device memory and Android's estimated bandwidth.", "Escolhe ao iniciar com base na memória do dispositivo e na largura de banda estimada pelo Android.", "Elige al inicio según la memoria del dispositivo y el ancho de banda estimado por Android.", "يختار عند بدء التشغيل حسب ذاكرة الجهاز وعرض النطاق الذي يقدره Android."),
        "settings_profile_stable_desc" to listOf("Grande réserve de données pour réduire les interruptions.", "Larger buffer to reduce interruptions.", "Buffer maior para reduzir interrupções.", "Buffer amplio para reducir interrupciones.", "تخزين مؤقت أكبر لتقليل الانقطاعات."),
        "settings_profile_fast_desc" to listOf("Démarrage rapide, réseau stable recommandé.", "Fast startup; a stable network is recommended.", "Arranque rápido; recomenda-se uma rede estável.", "Inicio rápido; se recomienda una red estable.", "بدء سريع؛ يوصى بشبكة مستقرة."),
        "settings_profile_latency_desc" to listOf("Délai réduit sur les flux en direct compatibles, plus sensible aux coupures.", "Lower delay on compatible live streams; more sensitive to interruptions.", "Menor atraso em transmissões compatíveis, mas mais sensível a falhas.", "Menor retraso en emisiones compatibles, pero más sensible a cortes.", "تأخير أقل في البث المباشر المتوافق، لكنه أكثر حساسية للانقطاع."),
        "settings_profile_economy_desc" to listOf("Tampon léger pour les appareils modestes.", "Smaller buffer for lower-end devices.", "Buffer reduzido para dispositivos modestos.", "Buffer reducido para dispositivos modestos.", "تخزين مؤقت صغير للأجهزة محدودة الإمكانات."),
        "add_favorite" to listOf("Ajouter aux favoris", "Add to favourites", "Adicionar aos favoritos", "Añadir a favoritos", "إضافة إلى المفضلة"),
        "remove_favorite" to listOf("Retirer des favoris", "Remove from favourites", "Remover dos favoritos", "Quitar de favoritos", "إزالة من المفضلة"),
        "play_channel" to listOf("Lire la chaîne", "Play channel", "Reproduzir canal", "Reproducir canal", "تشغيل القناة"),
        "availability_label" to listOf("Disponibilité", "Availability", "Disponibilidade", "Disponibilidad", "التوفر"),
        "available" to listOf("Accessible", "Available", "Disponível", "Disponible", "متاح"),
        "offline" to listOf("Hors ligne", "Offline", "Offline", "Sin conexión", "غير متصل"),
        "protected" to listOf("Protégé / accès refusé", "Protected / access denied", "Protegido / acesso recusado", "Protegido / acceso denegado", "محمي / تم رفض الوصول"),
        "check_status" to listOf("À vérifier", "Needs checking", "A verificar", "Por comprobar", "يحتاج إلى التحقق"),
        "availability_probe" to listOf("Vérifier la disponibilité (20 premières)", "Check availability (first 20)", "Verificar disponibilidade (20 primeiras)", "Comprobar disponibilidad (20 primeras)", "التحقق من التوفر (أول 20)"),
        "settings_live_delay_desc" to listOf("Activé uniquement si le flux HLS/DASH fournit une fenêtre de direct consultable.", "Only works when the HLS/DASH stream provides a seekable live window.", "Só funciona quando o fluxo HLS/DASH disponibiliza uma janela de emissão pesquisável.", "Solo funciona si el flujo HLS/DASH ofrece una ventana de directo navegable.", "يعمل فقط إذا وفر بث HLS/DASH نافذة مباشرة قابلة للتنقل."),
        "settings_save_history_desc" to listOf("Conserver les pages visitées et les vidéos lues.", "Keep visited pages and played videos.", "Guardar páginas visitadas e vídeos reproduzidos.", "Conservar páginas visitadas y vídeos reproducidos.", "الاحتفاظ بالصفحات التي تمت زيارتها ومقاطع الفيديو المشغلة.")
    )
    val index = AppLanguage.values().indexOf(language).coerceAtLeast(0)
    return translations[key]?.get(index) ?: key
}

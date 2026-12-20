package com.aptv.app.i18n

import android.content.Context
import java.util.Locale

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
        "epg_library_count" to listOf("Bibliothèque", "Library", "Biblioteca", "Biblioteca", "المكتبة")
    )
    val index = AppLanguage.values().indexOf(language).coerceAtLeast(0)
    return translations[key]?.get(index) ?: key
}

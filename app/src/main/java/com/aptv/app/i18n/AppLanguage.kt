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
        "settings_language" to listOf("Langue", "Language", "Idioma", "Idioma", "اللغة")
    )
    val index = AppLanguage.values().indexOf(language).coerceAtLeast(0)
    return translations[key]?.get(index) ?: key
}

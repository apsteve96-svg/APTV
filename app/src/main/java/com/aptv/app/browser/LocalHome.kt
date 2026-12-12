package com.aptv.app.browser

import android.content.Context
import android.net.Uri
import android.text.TextUtils
import com.aptv.app.data.AppRepository
import com.aptv.app.i18n.AppLanguageRepository
import com.aptv.app.i18n.tr

object LocalHome {

    private data class Tile(val name: String, val url: String, val color: String)

    private val PRIORITY = listOf(
        Tile("FawaNews", "http://fawanews.sc", "#E53935")
    )

    private val FREE_STREAMING = listOf(
        Tile("Plex", "https://watch.plex.tv/on-demand", "#E5A00D"),
        Tile("Filmzie", "https://filmzie.com/home", "#00A99D"),
        Tile("Films classiques", "https://archive.org/details/feature_films", "#526B9B")
    )

    private val DEFAULTS = listOf(
        Tile("YouTube", "https://www.youtube.com", "#E62117"),
        Tile("Twitch", "https://www.twitch.tv", "#9146FF"),
        Tile("Facebook", "https://www.facebook.com", "#1877F2"),
        Tile("Netflix", "https://www.netflix.com", "#B20710"),
        Tile("Spotify", "https://open.spotify.com", "#1DB954")
    )

    private fun esc(value: String): String = TextUtils.htmlEncode(value)

    private fun host(url: String): String = Uri.parse(url).host ?: url

    private fun tileHtml(t: Tile): String =
        "<a class=\"tile\" href=\"" + esc(t.url) + "\"><i style=\"background:" +
            t.color + "\">" + esc(t.name.take(1).uppercase()) + "</i><span>" +
            esc(t.name) + "</span></a>"

    private fun cardHtml(title: String, url: String): String =
        "<a class=\"card\" href=\"" + esc(url) + "\"><b>" + esc(title) +
            "</b><small>" + esc(host(url)) + "</small></a>"

    fun build(context: Context): String {
        val favorites = AppRepository.getFavorites(context)
            .filter { it.url.startsWith("http") && DEFAULTS.none { d -> d.url == it.url } }
            .map { Tile(it.title.ifBlank { host(it.url) }, it.url, "#1685FF") }

        val recent = AppRepository.getHistory(context)
            .filter { it.url.startsWith("http") }
            .take(8)

        val language = AppLanguageRepository.load(context)
        val sb = StringBuilder()
        sb.append(PAGE_HEAD.replace("Films et séries gratuits", tr(language, "free_series")).replace("Entrez une adresse web ou une recherche...", tr(language, "enter_web")).replace(">Ouvrir</button>", ">" + tr(language, "open") + "</button>"))
        sb.append("<h2>FawaNews · ACCÈS PRIORITAIRE</h2><div class=\"row\">")
        PRIORITY.forEach { sb.append(tileHtml(it)) }
        sb.append("</div><h2>" + tr(language, "free_series") + "</h2><div class=\"row\">")
        FREE_STREAMING.forEach { sb.append(tileHtml(it)) }
        sb.append("</div><h2>" + tr(language, "favorites") + "</h2><div class=\"row\">")
        (DEFAULTS + favorites).forEach { sb.append(tileHtml(it)) }
        sb.append("</div><h2>" + tr(language, "recent_sites") + "</h2>")
        if (recent.isEmpty()) {
            sb.append("<p class=\"muted\">" + tr(language, "no_site_history") + "</p>")
        } else {
            sb.append("<div class=\"row\">")
            recent.forEach { sb.append(cardHtml(it.title.ifBlank { host(it.url) }, it.url)) }
            sb.append("</div>")
        }
        sb.append("</body></html>")
        return sb.toString()
    }

    private const val PAGE_HEAD = """<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>APTV</title>
<style>
*{box-sizing:border-box}
body{margin:0;padding:22px;background:#070B16;color:#fff;font-family:sans-serif}
.logo{display:flex;align-items:center;gap:12px;margin-bottom:18px}
.logo span{font-size:30px;font-weight:900}
.logo b{color:#1685FF}
form{display:flex;gap:10px;margin-bottom:8px}
input{flex:1;min-width:0;padding:14px 16px;font-size:16px;border-radius:14px;border:1px solid #1B2A47;background:#121D32;color:#fff;outline:none}
input:focus{border-color:#1685FF}
button{padding:14px 22px;font-size:16px;font-weight:bold;border:0;border-radius:14px;background:#1685FF;color:#fff}
button:focus{outline:3px solid #19D4C5}
h2{font-size:18px;margin:22px 0 10px}
.row{display:flex;gap:12px;overflow-x:auto;padding:4px}
a{color:inherit;text-decoration:none}
a:focus{outline:3px solid #19D4C5;border-radius:16px}
.tile{flex:0 0 auto;width:96px;background:#121D32;border-radius:16px;padding:12px;text-align:center}
.tile i{display:block;width:52px;height:52px;margin:0 auto 8px;border-radius:14px;font-style:normal;font-size:24px;font-weight:900;line-height:52px;color:#fff}
.tile span{font-size:12px}
.card{flex:0 0 auto;width:180px;background:#121D32;border-radius:16px;padding:14px}
.card b{display:block;font-size:14px;margin-bottom:4px;overflow:hidden;max-height:36px}
.card small{color:#9AA8BB;font-size:11px}
.muted{color:#9AA8BB;font-size:13px}
</style>
<script>
function go(v){v=(v||'').trim();if(!v)return;var t;if(/^https?:\/\//i.test(v)){t=v;}else if(v.indexOf('.')>0&&v.indexOf(' ')<0){t='https://'+v;}else{t='https://www.google.com/search?q='+encodeURIComponent(v);}window.location.href=t;}
</script></head><body>
<div class="logo"><svg width="56" height="56" viewBox="0 0 64 64"><defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="#00B7FF"/><stop offset="1" stop-color="#19D4C5"/></linearGradient></defs><path d="M12 6 L58 32 L12 58 Z" fill="url(#g)"/></svg><span>AP<b>TV</b></span></div>
<form onsubmit="go(document.getElementById('q').value);return false"><input id="q" type="text" placeholder="Entrez une adresse web ou une recherche..."><button type="submit">Ouvrir</button></form>
"""
}

package iq.turuq.app

import iq.turuq.core.model.Place
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder

/** نتيجة تحليل موقع مشترك: إحداثيات، أو نص للبحث إن لم تتوفر إحداثيات. */
data class SharedPlace(val lat: Double?, val lon: Double?, val label: String?, val query: String?)

/** يقرأ المواقع المشتركة من واتساب (geo:) وروابط خرائط Google، ويحوّلها إلى وجهة. */
object ShareLink {
    private val pair = Regex("""(-?\d{1,3}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""")
    private val atPair = Regex("""@(-?\d{1,3}\.\d+),(-?\d{1,3}\.\d+)""")
    private val bang = Regex("""!3d(-?\d{1,3}\.\d+)!4d(-?\d{1,3}\.\d+)""")
    private val shortHosts = Regex("""^https?://(maps\.app\.goo\.gl|goo\.gl/maps|g\.co/kgs)""", RegexOption.IGNORE_CASE)

    private fun valid(lat: Double, lon: Double) =
        lat in -90.0..90.0 && lon in -180.0..180.0 && !(lat == 0.0 && lon == 0.0)

    private fun dec(s: String) = runCatching { URLDecoder.decode(s, "UTF-8") }.getOrDefault(s)

    private fun fromRegex(r: Regex, s: String): Pair<Double, Double>? {
        val m = r.find(s) ?: return null
        val a = m.groupValues[1].toDoubleOrNull() ?: return null
        val b = m.groupValues[2].toDoubleOrNull() ?: return null
        return if (valid(a, b)) a to b else null
    }

    /** أول رابط داخل نص رسالة تُشارَك إلى التطبيق. */
    fun firstUrl(text: String): String? = Regex("""(https?://\S+|geo:\S+)""").find(text)?.value

    fun needsResolve(s: String) = shortHosts.containsMatchIn(s)

    fun parse(raw: String): SharedPlace? {
        val s = raw.trim()
        if (s.startsWith("geo:", ignoreCase = true)) {
            val body = s.substring(4)
            val path = body.substringBefore("?")
            val qs = body.substringAfter("?", "")
            val q = qs.split("&").firstOrNull { it.startsWith("q=") }?.substring(2)?.let { dec(it) }
            val label = q?.let { Regex("""\((.+)\)""").find(it)?.groupValues?.get(1) }
            q?.let { fromRegex(pair, it) }?.let { return SharedPlace(it.first, it.second, label, null) }
            val parts = path.split(",")
            if (parts.size >= 2) {
                val a = parts[0].toDoubleOrNull(); val b = parts[1].substringBefore(";").toDoubleOrNull()
                if (a != null && b != null && valid(a, b)) return SharedPlace(a, b, label, null)
            }
            val text = q?.replace(Regex("""\(.*\)"""), "")?.trim()
            return if (!text.isNullOrBlank()) SharedPlace(null, null, label, text) else null
        }
        if (!s.startsWith("http", ignoreCase = true)) {
            // نص عادي (اسم مكان) مُشارَك إلى التطبيق
            return if (s.isNotBlank() && s.length <= 120) SharedPlace(null, null, null, s) else null
        }
        val u = runCatching { android.net.Uri.parse(s) }.getOrNull() ?: return null
        var textQuery: String? = null
        for (k in listOf("q", "ll", "query", "destination", "daddr", "center")) {
            val v = u.getQueryParameter(k) ?: continue
            fromRegex(pair, v)?.let { return SharedPlace(it.first, it.second, labelFromPath(u.path), null) }
            if (textQuery == null && k in listOf("q", "query", "destination", "daddr")) textQuery = v
        }
        val decoded = dec(s)
        fromRegex(bang, decoded)?.let { return SharedPlace(it.first, it.second, labelFromPath(u.path), null) }
        fromRegex(atPair, decoded)?.let { return SharedPlace(it.first, it.second, labelFromPath(u.path), null) }
        fromRegex(pair, dec(u.path ?: ""))?.let { return SharedPlace(it.first, it.second, null, null) }
        val label = labelFromPath(u.path)
        val q = textQuery ?: label
        return if (!q.isNullOrBlank()) SharedPlace(null, null, label, q) else null
    }

    private fun labelFromPath(path: String?): String? {
        val m = Regex("""/place/([^/]+)""").find(path ?: "") ?: return null
        return dec(m.groupValues[1].replace('+', ' ')).ifBlank { null }
    }

    /** يتبع تحويلات الروابط المختصرة (maps.app.goo.gl) حتى يظهر الرابط الكامل بالإحداثيات. */
    fun resolve(url: String): String? = runCatching {
        var cur = url
        repeat(6) {
            val c = (URL(cur).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 8000; readTimeout = 8000
                setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) TuruqAraqna/1.0")
            }
            val code = c.responseCode
            if (code in 300..399) {
                val loc = c.getHeaderField("Location")
                c.disconnect()
                if (loc == null) return@runCatching cur
                cur = URL(URL(cur), loc).toString()
                if (parse(cur)?.lat != null) return@runCatching cur
            } else {
                c.disconnect()
                return@runCatching cur
            }
        }
        cur
    }.getOrNull()

    /** من نص مُشارَك إلى وجهة جاهزة للتخطيط. */
    suspend fun toPlace(raw: String, search: suspend (String) -> Place?): Place? = withContext(Dispatchers.IO) {
        var s = raw
        if (needsResolve(s)) s = resolve(s) ?: return@withContext null
        val sp = parse(s) ?: return@withContext null
        val la = sp.lat; val lo = sp.lon
        if (la != null && lo != null) return@withContext Place("share", sp.label ?: "الموقع المشترك", "", la, lo)
        val q = sp.query ?: return@withContext null
        search(q)
    }
}

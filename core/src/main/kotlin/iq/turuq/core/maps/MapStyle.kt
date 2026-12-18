package iq.turuq.core.maps

import android.content.Context
import iq.turuq.core.BuildConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * يبني ستايل الخريطة من قالب assets/style/base.json.
 * - إن وُجدت مناطق محمّلة: كل منطقة مصدر mbtiles محلي، وتُنسخ طبقات القالب لكل مصدر بالترتيب نفسه.
 * - إن لم توجد: يستعمل مصدر البلاطات عبر الإنترنت.
 * القالب يتبع مخطط OpenMapTiles، وهو المخطط الذي ينتجه Planetiler في سكربت الخادم.
 */
object MapStyle {
    fun build(context: Context, regions: List<File>, dark: Boolean): String {
        val tpl = JSONObject(context.assets.open("style/base.json").bufferedReader().use { it.readText() })
        val layers = tpl.getJSONArray("layers")
        val sources = JSONObject()
        val out = JSONArray()
        val srcIds = ArrayList<String>()

        if (regions.isEmpty()) {
            sources.put("omt", JSONObject().put("type", "vector").put("url", BuildConfig.TILES_ONLINE))
            srcIds.add("omt")
            // اتصال متاح: خطوط كاملة من الخادم العام لتغطية كل الحروف
            tpl.put("glyphs", "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf")
        } else {
            regions.forEachIndexed { i, f ->
                val id = "omt$i"
                sources.put(id, JSONObject().put("type", "vector").put("url", "mbtiles://" + f.absolutePath))
                srcIds.add(id)
            }
        }

        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            if (!l.has("source")) { out.put(l); continue }
            for ((k, s) in srcIds.withIndex()) {
                val c = JSONObject(l.toString())
                c.put("source", s)
                if (k > 0) c.put("id", l.getString("id") + "#" + k)
                out.put(c)
            }
        }
        tpl.put("sources", sources)
        tpl.put("layers", out)
        if (dark) applyDark(tpl)
        return tpl.toString()
    }

    /** نمط ليلي كامل: ألوان محددة لكل طبقة (كحلي مزرق بطرق فاتحة، كما في تطبيقات الملاحة). */
    private fun applyDark(style: JSONObject) {
        val h = "[\"coalesce\",[\"get\",\"render_height\"],6]"
        val extColor = JSONArray("[\"interpolate\",[\"linear\"],$h,0,\"#223F48\",25,\"#2B5360\",80,\"#34626F\",200,\"#3E7482\"]")
        val dark = mapOf(
            "background" to mapOf("background-color" to "#0E1C22"),
            "landuse-park" to mapOf("fill-color" to "#123228"),
            "landcover-grass" to mapOf("fill-color" to "#102C25"),
            "water" to mapOf("fill-color" to "#0A3144"),
            "waterway" to mapOf("line-color" to "#0A3144"),
            "building" to mapOf("fill-color" to "#1C3139", "fill-outline-color" to "#16272D"),
            "building-3d" to mapOf("fill-extrusion-color" to extColor, "fill-extrusion-opacity" to 0.95),
            "road-casing" to mapOf("line-color" to "#07131A"),
            "road-minor" to mapOf("line-color" to "#335561"),
            "road-major" to mapOf("line-color" to "#5E8F9C"),
            "road-name" to mapOf("text-color" to "#D5E6E2", "text-halo-color" to "#0E1C22"),
            "place-city" to mapOf("text-color" to "#E6F1EE", "text-halo-color" to "#0E1C22"),
            "place-area" to mapOf("text-color" to "#BCD3CE", "text-halo-color" to "#0E1C22"),
        )
        val layers = style.getJSONArray("layers")
        for (i in 0 until layers.length()) {
            val l = layers.getJSONObject(i)
            val over = dark[l.getString("id").substringBefore('#')] ?: continue
            val paint = l.optJSONObject("paint") ?: JSONObject().also { l.put("paint", it) }
            for ((k, v) in over) paint.put(k, v)
        }
    }
}

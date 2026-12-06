package yos.music.player.ui.widgets.vinyl

import android.content.Context
import com.google.gson.JsonParser

internal object VinylCatalog {
    @Volatile
    private var cached: List<VinylRecord>? = null

    fun load(context: Context): List<VinylRecord> = cached ?: synchronized(this) {
        cached ?: context.assets.open("vinyl/catalog.json").bufferedReader(Charsets.UTF_8).use {
            parseVinylCatalog(it.readText())
        }.also { cached = it }
    }
}

internal fun parseVinylCatalog(json: String): List<VinylRecord> {
    val root = JsonParser.parseString(json).asJsonObject
    val records = root.getAsJsonArray("records")
    return List(records.size()) { index ->
        val record = records[index].asJsonObject
        val file = record.get("file").asString
        require(file.matches(Regex("[a-z]+(?:-[a-z]+)*\\.webp")))
        val colors = record.getAsJsonArray("colors")
        val originals = record.getAsJsonArray("originalColors")?.let { values ->
            List(values.size()) { colorIndex ->
                val hex = values[colorIndex].asString
                require(hex.matches(Regex("#[0-9a-fA-F]{6}")))
                hex.substring(1).toInt(16) or 0xFF000000.toInt()
            }
        }
        val measured = List(colors.size()) { colorIndex ->
            val color = colors[colorIndex].asJsonObject
            VinylColor(color.get("argb").asInt, color.get("population").asInt)
        }
        VinylRecord(file, measured, originals ?: measured.map { it.argb })
    }.also { list -> require(list.map { it.file }.distinct().size == list.size) }
}

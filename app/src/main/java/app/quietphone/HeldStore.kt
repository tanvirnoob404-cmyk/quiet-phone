package app.quietphone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Held(val time: Long, val app: String, val title: String, val text: String, val verdict: String)

/** Notifications held back for the digest, kept in a small file on the phone. */
class HeldStore(context: Context) {
    private val file = context.filesDir.resolve("held.json")

    @Synchronized
    fun add(item: Held) {
        val arr = readArray()
        arr.put(JSONObject().apply {
            put("time", item.time); put("app", item.app); put("title", item.title)
            put("text", item.text); put("verdict", item.verdict)
        })
        // Keep the newest 500 only.
        val trimmed = JSONArray()
        for (i in maxOf(0, arr.length() - 500) until arr.length()) trimmed.put(arr.get(i))
        file.writeText(trimmed.toString())
    }

    @Synchronized
    fun all(): List<Held> {
        val arr = readArray()
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Held(o.getLong("time"), o.getString("app"), o.getString("title"), o.getString("text"), o.getString("verdict"))
        }
    }

    @Synchronized
    fun clear() { file.delete() }

    private fun readArray(): JSONArray =
        if (file.exists()) runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray()) else JSONArray()
}

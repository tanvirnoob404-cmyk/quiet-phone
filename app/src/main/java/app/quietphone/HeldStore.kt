package app.quietphone

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class Held(
    val id: String,
    val time: Long,
    val app: String,
    val title: String,
    val text: String,
    val verdict: String,
    val reply: String? = null,
)

/** Every message Quiet Phone has sorted, newest last, kept in a small file on the phone. */
class HeldStore(context: Context) {
    private val file = context.filesDir.resolve("messages.json")

    @Synchronized
    fun add(item: Held) {
        val list = all().toMutableList()
        list.add(item)
        write(list.takeLast(500))
    }

    @Synchronized
    fun setReply(id: String, reply: String) {
        write(all().map { if (it.id == id) it.copy(reply = reply) else it })
    }

    @Synchronized
    fun all(): List<Held> {
        if (!file.exists()) return emptyList()
        val arr = runCatching { JSONArray(file.readText()) }.getOrDefault(JSONArray())
        return (0 until arr.length()).map {
            val o = arr.getJSONObject(it)
            Held(
                o.optString("id", it.toString()), o.getLong("time"), o.getString("app"),
                o.getString("title"), o.getString("text"), o.getString("verdict"),
                if (o.has("reply")) o.getString("reply") else null,
            )
        }
    }

    @Synchronized
    fun clear() { file.delete() }

    /** Deletes any kept message that looks like a code, PIN or money alert. */
    @Synchronized
    fun purgeSensitive(context: Context) {
        val list = all()
        val safe = Safety.safe(context, list)
        if (safe.size != list.size) write(safe)
    }

    private fun write(list: List<Held>) {
        val arr = JSONArray()
        list.forEach { h ->
            arr.put(JSONObject().apply {
                put("id", h.id); put("time", h.time); put("app", h.app); put("title", h.title)
                put("text", h.text); put("verdict", h.verdict); h.reply?.let { put("reply", it) }
            })
        }
        file.writeText(arr.toString())
    }
}

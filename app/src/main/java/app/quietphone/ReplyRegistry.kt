package app.quietphone

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * Keeps the "Reply" button that WhatsApp, Messenger or Instagram put on a notification,
 * so you can answer from Quiet Phone. Android only lets us keep it while Quiet Phone is running,
 * so after a phone restart, older messages can't be answered from here.
 */
object ReplyRegistry {
    private val actions = LinkedHashMap<String, Notification.Action>()

    fun findReplyAction(n: Notification): Notification.Action? {
        val direct = n.actions?.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        if (direct != null) return direct
        @Suppress("DEPRECATION")
        return Notification.WearableExtender(n).actions.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
    }

    @Synchronized
    fun put(id: String, action: Notification.Action) {
        actions[id] = action
        if (actions.size > 200) actions.remove(actions.keys.first())
    }

    @Synchronized
    fun has(id: String) = actions.containsKey(id)

    /** Sends your text through the app's own reply button. Returns false if it can't. */
    @Synchronized
    fun send(context: Context, id: String, text: String): Boolean {
        val action = actions[id] ?: return false
        val inputs = action.remoteInputs ?: return false
        return try {
            val intent = Intent()
            val results = Bundle()
            inputs.forEach { results.putCharSequence(it.resultKey, text) }
            RemoteInput.addResultsToIntent(inputs, intent, results)
            action.actionIntent.send(context, 0, intent)
            actions.remove(id)
            true
        } catch (e: Exception) {
            false
        }
    }
}

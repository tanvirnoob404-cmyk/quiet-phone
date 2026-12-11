package app.quietphone

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.widget.*
import androidx.core.app.NotificationManagerCompat
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.text.SimpleDateFormat
import java.util.*
import java.util.concurrent.TimeUnit

/** One screen: your rules, the Claude switch, and what's been held back. */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var heldList: TextView
    private lateinit var accessStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "digest", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DigestWorker>(3, TimeUnit.HOURS).build()
        )

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 40, 40, 40) }
        fun label(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0, 32, 0, 8) }

        accessStatus = TextView(this)
        col.addView(accessStatus)
        col.addView(Button(this).apply {
            text = "Allow notification access"
            setOnClickListener { startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        })

        col.addView(label("What matters to me (plain words)"))
        val rules = EditText(this).apply { setText(settings.rules); minLines = 5 }
        col.addView(rules)

        col.addView(label("Always important (names, one per line, checked on the phone)"))
        val vips = EditText(this).apply { setText(settings.vipNames); minLines = 3; hint = "Mom\nRahim" }
        col.addView(vips)

        val useClaude = Switch(this).apply {
            text = "Let Claude sort the rest (sends notification text to Anthropic)"
            isChecked = settings.useClaude
        }
        col.addView(useClaude)

        col.addView(label("Claude API key"))
        val key = EditText(this).apply {
            setText(settings.apiKey)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        col.addView(key)

        col.addView(label("Model"))
        val model = EditText(this).apply { setText(settings.model) }
        col.addView(model)

        col.addView(Button(this).apply {
            text = "Save"
            setOnClickListener {
                settings.rules = rules.text.toString()
                settings.vipNames = vips.text.toString()
                settings.useClaude = useClaude.isChecked
                settings.apiKey = key.text.toString()
                settings.model = model.text.toString()
                Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
            }
        })

        col.addView(label("Held back"))
        col.addView(Button(this).apply {
            text = "Clear list"
            setOnClickListener { HeldStore(this@MainActivity).clear(); refresh() }
        })
        heldList = TextView(this)
        col.addView(heldList)

        setContentView(ScrollView(this).apply { addView(col, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val allowed = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        accessStatus.text = if (allowed) "Notification access: on" else "Notification access: off. Tap below to allow it."

        val fmt = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
        val items = HeldStore(this).all().asReversed()
        heldList.text = if (items.isEmpty()) "Nothing held yet." else items.joinToString("\n\n") {
            "${fmt.format(Date(it.time))}  ${it.app}${if (it.verdict == "IGNORE") " (ignored)" else ""}\n${it.title}: ${it.text}"
        }
    }
}

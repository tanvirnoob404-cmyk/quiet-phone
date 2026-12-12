package app.quietphone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.content.ComponentName
import android.content.Intent
import android.graphics.Typeface
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.text.format.DateFormat
import android.view.View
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

/** Your inbox of sorted messages (with replies), then your settings. */
class MainActivity : Activity() {

    private lateinit var settings: Settings
    private lateinit var inbox: LinearLayout
    private lateinit var accessStatus: TextView
    private lateinit var blockStatus: TextView
    private lateinit var focusStatus: TextView
    private val lockables = mutableListOf<View>()
    private var showHeld = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)

        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "digest", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DigestWorker>(3, TimeUnit.HOURS).build()
        )

        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 40, 40, 40) }
        fun heading(t: String) = TextView(this).apply { text = t; textSize = 20f; setTypeface(null, Typeface.BOLD); setPadding(0, 40, 0, 12) }
        fun label(t: String) = TextView(this).apply { text = t; textSize = 16f; setPadding(0, 32, 0, 8) }

        // ---- Inbox ----
        col.addView(heading("Inbox"))
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        tabs.addView(Button(this).apply { text = "Important"; setOnClickListener { showHeld = false; refresh() } })
        tabs.addView(Button(this).apply { text = "Can wait"; setOnClickListener { showHeld = true; refresh() } })
        col.addView(tabs)
        inbox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        col.addView(inbox)

        // ---- Focus hours ----
        col.addView(heading("Focus hours"))
        focusStatus = TextView(this).apply { textSize = 16f }
        col.addView(focusStatus)
        val focusSwitch = Switch(this).apply { text = "Lock the phone during focus hours"; isChecked = settings.focusOn }
        col.addView(focusSwitch)
        var start = settings.focusStart
        var end = settings.focusEnd
        val startBtn = Button(this)
        val endBtn = Button(this)
        fun showTimes() {
            startBtn.text = "Starts at ${Focus.clock(start)}"
            endBtn.text = "Ends at ${Focus.clock(end)}"
        }
        showTimes()
        val h24 = DateFormat.is24HourFormat(this)
        startBtn.setOnClickListener {
            TimePickerDialog(this, { _, h, m -> start = h * 60 + m; showTimes() }, start / 60, start % 60, h24).show()
        }
        endBtn.setOnClickListener {
            TimePickerDialog(this, { _, h, m -> end = h * 60 + m; showTimes() }, end / 60, end % 60, h24).show()
        }
        val times = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        times.addView(startBtn); times.addView(endBtn)
        col.addView(times)

        col.addView(label("Apps allowed during focus hours"))
        col.addView(TextView(this).apply {
            textSize = 13f
            text = "Quiet Phone, your Phone app, the home screen and the keyboard always work. " +
                "Instagram and Facebook stay blocked. Every other app, including Settings and the Play Store, " +
                "closes until focus hours end, unless you tick it here."
        })
        val appChecks = mutableMapOf<String, CheckBox>()
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && !BlockerService.isBlockedApp(this, it.first) }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, name) ->
                val cb = CheckBox(this).apply { text = name; isChecked = pkg in settings.allowedApps }
                appChecks[pkg] = cb
                col.addView(cb)
            }

        // ---- Setup ----
        col.addView(heading("Setup"))
        accessStatus = TextView(this)
        col.addView(accessStatus)
        val accessBtn = Button(this).apply {
            text = "Allow notification access"
            setOnClickListener { startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
        }
        col.addView(accessBtn)

        blockStatus = TextView(this).apply { setPadding(0, 24, 0, 0) }
        col.addView(blockStatus)
        val blockBtn = Button(this).apply {
            text = "Turn on blocking"
            setOnClickListener { startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS)) }
        }
        col.addView(blockBtn)
        val block = Switch(this).apply { text = "Block Instagram, Facebook and Messenger"; isChecked = settings.blockApps }
        col.addView(block)

        col.addView(label("What matters to me (plain words)"))
        val rules = EditText(this).apply { setText(settings.rules); minLines = 5 }
        col.addView(rules)

        col.addView(label("Always important (names, one per line, checked on the phone)"))
        val vips = EditText(this).apply { setText(settings.vipNames); minLines = 3; hint = "Ammu\nAbbu" }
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

        fun save() {
            settings.rules = rules.text.toString()
            settings.vipNames = vips.text.toString()
            settings.useClaude = useClaude.isChecked
            settings.apiKey = key.text.toString()
            settings.model = model.text.toString()
            settings.blockApps = block.isChecked
            settings.focusStart = start
            settings.focusEnd = end
            settings.allowedApps = appChecks.filterValues { it.isChecked }.keys
            settings.focusOn = focusSwitch.isChecked
            Toast.makeText(this@MainActivity, "Saved", Toast.LENGTH_SHORT).show()
            refresh()
        }
        val saveBtn = Button(this).apply {
            text = "Save"
            setOnClickListener {
                // Starting focus right now locks these settings, so check first.
                val wouldStart = Focus.isActive(focusSwitch.isChecked, start, end)
                if (wouldStart) {
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Start focus hours now?")
                        .setMessage("The phone locks now until ${Focus.clock(end)}, " +
                            "and you can't change these settings until then.")
                        .setPositiveButton("Start now") { _, _ -> save() }
                        .setNegativeButton("Cancel", null)
                        .show()
                } else save()
            }
        }
        col.addView(saveBtn)

        lockables += listOf(focusSwitch, startBtn, endBtn, accessBtn, blockBtn, block, rules, vips,
            useClaude, key, model, saveBtn) + appChecks.values

        col.addView(Button(this).apply {
            text = "Clear inbox"
            setOnClickListener { HeldStore(this@MainActivity).clear(); refresh() }
        })

        setContentView(ScrollView(this).apply { addView(col, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)) })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun blockerOn(): Boolean {
        val enabled = AndroidSettings.Secure.getString(contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }

    private fun refresh() {
        val allowed = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        accessStatus.text = if (allowed) "Notification access: on" else "Notification access: off. Tap below to allow it."
        val found = packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName }.distinct()
            .filter { BlockerService.isBlockedApp(this, it) }
            .joinToString(", ") { BlockerService.labelOf(this, it) }
        val seen = synchronized(BlockerService) { BlockerService.recent.toList() }
            .joinToString(", ") { "${BlockerService.labelOf(this, it)} ($it)" }
        blockStatus.text = when {
            !blockerOn() -> "Blocking: off. Tap below, open Quiet Phone in the list and turn it on. " +
                "If the switch is greyed out, allow restricted settings in Quiet Phone's App info first."
            !BlockerService.running -> "Blocking: switched on, but Android has stopped it. Turn Quiet Phone off " +
                "and on again in Accessibility, and set Quiet Phone's battery use to Unrestricted."
            else -> "Blocking: on and running."
        } + "\nInstagram and Facebook apps found: " + found.ifEmpty { "none" } +
            "\nApps the blocker saw opening: " + seen.ifEmpty { "none yet" }

        val active = Focus.isActive(settings)
        lockables.forEach { it.isEnabled = !active }
        focusStatus.text = when {
            active -> "Focus is on until ${Focus.clock(settings.focusEnd)}. Settings are locked until then."
            settings.focusOn -> "Focus hours: ${Focus.clock(settings.focusStart)} to ${Focus.clock(settings.focusEnd)} every day."
            else -> "Focus hours are off."
        } + if (settings.focusOn && !blockerOn()) "\nBlocking is off, so focus hours can't work. Turn it on under Setup." else ""

        val fmt = SimpleDateFormat("d MMM HH:mm", Locale.getDefault())
        val items = HeldStore(this).all().asReversed()
            .filter { if (showHeld) it.verdict != Verdict.IMPORTANT.name else it.verdict == Verdict.IMPORTANT.name }
            .take(60)

        inbox.removeAllViews()
        if (items.isEmpty()) {
            inbox.addView(TextView(this).apply { text = if (showHeld) "Nothing waiting." else "Nothing important right now." })
            return
        }
        items.forEach { m -> inbox.addView(messageView(m, fmt)) }
    }

    private fun messageView(m: Held, fmt: SimpleDateFormat): View {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, 24, 0, 24) }
        box.addView(TextView(this).apply {
            text = "${fmt.format(Date(m.time))}  ${m.app}${if (m.verdict == Verdict.IGNORE.name) " (ignored)" else ""}"
            textSize = 12f
        })
        box.addView(TextView(this).apply { text = m.title; setTypeface(null, Typeface.BOLD); textSize = 16f })
        box.addView(TextView(this).apply { text = m.text; textSize = 16f })

        when {
            m.reply != null -> box.addView(TextView(this).apply { text = "You replied: ${m.reply}"; textSize = 14f })
            ReplyRegistry.has(m.id) -> {
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val input = EditText(this).apply { hint = "Reply"; layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f) }
                val send = Button(this).apply { text = "Send" }
                // Nothing is ever sent on its own: only this button sends, and only after you confirm.
                send.setOnClickListener {
                    val t = input.text.toString().trim()
                    if (t.isEmpty()) return@setOnClickListener
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle("Send to ${m.title} on ${m.app}?")
                        .setMessage(t)
                        .setPositiveButton("Send") { _, _ ->
                            if (ReplyRegistry.send(this@MainActivity, m.id, t)) {
                                HeldStore(this@MainActivity).setReply(m.id, t)
                                Toast.makeText(this@MainActivity, "Sent", Toast.LENGTH_SHORT).show()
                                refresh()
                            } else {
                                Toast.makeText(this@MainActivity, "Couldn't send this one", Toast.LENGTH_SHORT).show()
                            }
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
                row.addView(input); row.addView(send)
                box.addView(row)
            }
            else -> box.addView(TextView(this).apply { text = "Can't reply to this one from here"; textSize = 12f })
        }
        return box
    }
}

package app.quietphone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.provider.Settings as AndroidSettings
import android.text.InputType
import android.view.Gravity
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

/** Home: your status and sorted messages. Settings: focus hours, protection, rules. */
class MainActivity : Activity() {

    // Colours
    private val bg = Color.parseColor("#F4F2EE")
    private val surface = Color.WHITE
    private val ink = Color.parseColor("#1C1B1A")
    private val muted = Color.parseColor("#6E6A64")
    private val accent = Color.parseColor("#1F6F66")
    private val accentSoft = Color.parseColor("#E3EFEC")
    private val warn = Color.parseColor("#9A5B13")
    private val warnSoft = Color.parseColor("#FBEFD9")
    private val line = Color.parseColor("#E4E0D9")

    private lateinit var settings: Settings
    private lateinit var home: LinearLayout
    private lateinit var settingsPage: LinearLayout
    private lateinit var headerAction: TextView
    private var onSettings = false
    private var showHeld = false

    // Settings page state
    private val lockables = mutableListOf<View>()
    private lateinit var lockBanner: TextView
    private lateinit var permissionsBox: LinearLayout
    private lateinit var protectStatus: TextView
    private lateinit var blockSwitch: Switch
    private lateinit var protectSwitch: Switch

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settings = Settings(this)
        if (Build.VERSION.SDK_INT >= 33) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "digest", ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<DigestWorker>(3, TimeUnit.HOURS).build()
        )

        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(20), dp(20), dp(32))
        }

        // Header
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply {
            text = "Quiet Phone"; textSize = 28f; setTextColor(ink); typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        })
        headerAction = pill("Settings", filled = false) { onSettings = !onSettings; show() }
        header.addView(headerAction)
        page.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(20) })

        home = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        settingsPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(home)
        page.addView(settingsPage)
        buildSettings()

        setContentView(ScrollView(this).apply {
            setBackgroundColor(bg)
            isFillViewport = true
            addView(page, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        })
    }

    override fun onResume() {
        super.onResume()
        show()
    }

    private fun show() {
        home.visibility = if (onSettings) View.GONE else View.VISIBLE
        settingsPage.visibility = if (onSettings) View.VISIBLE else View.GONE
        headerAction.text = if (onSettings) "Done" else "Settings"
        if (onSettings) refreshSettings() else buildHome()
    }

    // ------------------------------------------------------------------ building blocks

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
        if (stroke != null) setStroke(dp(1), stroke)
    }

    private fun card(color: Int = surface, stroke: Int? = line): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(color, 20, stroke)
        setPadding(dp(18), dp(16), dp(18), dp(16))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) }
    }

    private fun text(t: String, size: Float = 15f, color: Int = ink, bold: Boolean = false, top: Int = 0) =
        TextView(this).apply {
            text = t; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setLineSpacing(0f, 1.15f)
            setPadding(0, dp(top), 0, 0)
        }

    private fun pill(t: String, filled: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 14f; gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        setTextColor(if (filled) Color.WHITE else accent)
        val shape = rounded(if (filled) accent else surface, 100, if (filled) null else line)
        background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#22000000")), shape, null)
        setPadding(dp(16), dp(9), dp(16), dp(9))
        isClickable = true
        setOnClickListener { if (isEnabled) onClick() }
    }

    private fun primary(t: String, onClick: () -> Unit) = pill(t, true, onClick).apply {
        textSize = 16f
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(12) }
    }

    private fun input(value: String, lines: Int, hintText: String = "") = EditText(this).apply {
        setText(value); hint = hintText; minLines = lines; textSize = 15f; setTextColor(ink)
        gravity = Gravity.TOP or Gravity.START
        background = rounded(Color.parseColor("#FAF9F7"), 14, line)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }
    }

    private fun switchRow(t: String, checked: Boolean) = Switch(this).apply {
        text = t; textSize = 15f; setTextColor(ink); isChecked = checked
        thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(accent, Color.parseColor("#BDB8B0")))
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.parseColor("#8FBDB6"), line))
        setPadding(0, dp(8), 0, dp(8))
    }

    private fun sectionTitle(t: String) = text(t, 13f, muted, bold = true).apply {
        isAllCaps = true; letterSpacing = 0.08f
        setPadding(dp(4), dp(14), 0, dp(8))
    }

    private fun divider() = View(this).apply {
        setBackgroundColor(line)
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(1))
    }

    // ------------------------------------------------------------------ home

    private fun buildHome() {
        home.removeAllViews()
        val all = HeldStore(this).all()
        val importantAll = all.filter { it.verdict == Verdict.IMPORTANT.name }
        val waiting = importantAll.filter { it.reply == null }
        val later = all.filter { it.verdict != Verdict.IMPORTANT.name }
        val focus = Focus.isActive(settings)

        // Status card
        val status = card(accent, null)
        status.addView(text(
            when {
                waiting.size == 1 -> "1 message needs you"
                waiting.size > 1 -> "${waiting.size} messages need you"
                else -> "All quiet"
            }, 24f, Color.WHITE, bold = true))
        val sub = when {
            focus -> "Focus hours until ${Focus.clock(settings.focusEnd)}. ${later.size} can wait."
            settings.focusOn -> "Focus hours ${Focus.clock(settings.focusStart)} to ${Focus.clock(settings.focusEnd)}. ${later.size} can wait."
            else -> "${later.size} can wait."
        }
        status.addView(text(sub, 15f, Color.parseColor("#D7EAE6"), top = 4))
        home.addView(status)

        // Setup problems, if any
        val problems = setupProblems()
        if (problems.isNotEmpty()) {
            val w = card(warnSoft, null)
            w.addView(text("Finish setting up", 16f, warn, bold = true))
            problems.forEach { w.addView(text(it, 14f, warn, top = 4)) }
            val open = pill("Open settings", false) { onSettings = true; show() }
            open.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) }
            w.addView(open)
            home.addView(w)
        }

        // Tabs
        val tabs = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(6), 0, dp(12)) }
        tabs.addView(pill("Important  ${importantAll.size}", !showHeld) { showHeld = false; buildHome() })
        tabs.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
        tabs.addView(pill("Can wait  ${later.size}", showHeld) { showHeld = true; buildHome() })
        home.addView(tabs)

        val items = (if (showHeld) later else importantAll).asReversed().take(60)
        if (items.isEmpty()) {
            val empty = text(if (showHeld) "Nothing waiting." else "Nothing important right now.", 15f, muted)
            empty.gravity = Gravity.CENTER
            empty.setPadding(0, dp(32), 0, dp(32))
            home.addView(empty, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            return
        }
        val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.getDefault())
        items.forEach { home.addView(messageCard(it, fmt)) }
        val clear = pill("Clear all messages", false) { confirmClear() }
        clear.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply {
            topMargin = dp(8); gravity = Gravity.CENTER_HORIZONTAL
        }
        home.addView(clear)
    }

    private fun confirmClear() {
        AlertDialog.Builder(this, R.style.QuietDialog)
            .setTitle("Clear all messages?")
            .setMessage("This removes every message from Quiet Phone. It doesn't delete anything in WhatsApp, Instagram or Facebook.")
            .setPositiveButton("Clear") { _, _ -> HeldStore(this).clear(); buildHome() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun messageCard(m: Held, fmt: SimpleDateFormat): View {
        val c = card()
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val chip = text(m.app, 12f, accent, bold = true)
        chip.background = rounded(accentSoft, 100)
        chip.setPadding(dp(10), dp(3), dp(10), dp(3))
        top.addView(chip)
        top.addView(text("  ${fmt.format(Date(m.time))}", 12f, muted))
        c.addView(top)
        c.addView(text(m.title, 16f, ink, bold = true, top = 10))
        c.addView(text(m.text, 15f, ink, top = 2))

        when {
            m.reply != null -> c.addView(text("You replied: ${m.reply}", 14f, muted, top = 10))
            ReplyRegistry.has(m.id) -> c.addView(replyRow(m))
            else -> c.addView(text("Can't reply to this one from here", 12f, muted, top = 8))
        }
        return c
    }

    private fun replyRow(m: Held): View {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(10), 0, 0)
        }
        val box = input("", 1, "Reply to ${m.title}")
        box.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { rightMargin = dp(8) }
        row.addView(box)
        // Nothing is ever sent on its own: only this button sends, and only after you confirm.
        row.addView(pill("Send", true) {
            val t = box.text.toString().trim()
            if (t.isNotEmpty()) confirmSend(m, t)
        })
        return row
    }

    private fun confirmSend(m: Held, t: String) {
        AlertDialog.Builder(this, R.style.QuietDialog)
            .setTitle("Send to ${m.title} on ${m.app}?")
            .setMessage(t)
            .setPositiveButton("Send") { _, _ ->
                if (ReplyRegistry.send(this, m.id, t)) {
                    HeldStore(this).setReply(m.id, t)
                    Toast.makeText(this, "Sent", Toast.LENGTH_SHORT).show()
                    buildHome()
                } else {
                    Toast.makeText(this, "Couldn't send this one", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ------------------------------------------------------------------ settings

    private fun timeRow(label: String): LinearLayout {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(12), 0, dp(12)); isClickable = true
        }
        row.addView(text(label, 15f, ink), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        row.addView(text("", 20f, accent, bold = true))
        row.addView(text("  Change", 13f, muted))
        return row
    }

    private fun buildSettings() {
        val p = settingsPage

        lockBanner = text("", 14f, warn)
        lockBanner.background = rounded(warnSoft, 16)
        lockBanner.setPadding(dp(16), dp(12), dp(16), dp(12))
        p.addView(lockBanner, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(12) })

        // ---- Focus hours
        p.addView(sectionTitle("Focus hours"))
        val focusCard = card()
        val focusSwitch = switchRow("Lock the phone during focus hours", settings.focusOn)
        focusCard.addView(focusSwitch)
        var start = settings.focusStart
        var end = settings.focusEnd
        val startRow = timeRow("Starts")
        val endRow = timeRow("Ends")
        val summary = text("", 14f, muted, top = 10)
        fun showTimes() {
            (startRow.getChildAt(1) as TextView).text = Focus.clock(start)
            (endRow.getChildAt(1) as TextView).text = Focus.clock(end)
            val long = if (Focus.lengthMinutes(start, end) > 14 * 60) " That's a long time, so check AM and PM." else ""
            summary.text = "Every day from ${Focus.clock(start)} to ${Focus.clock(end)}, ${Focus.lengthText(start, end)}.$long"
        }
        startRow.setOnClickListener {
            TimePickerDialog(this, R.style.SpinnerTimeDialog,
                { _, h, m -> start = h * 60 + m; showTimes() }, start / 60, start % 60, false).show()
        }
        endRow.setOnClickListener {
            TimePickerDialog(this, R.style.SpinnerTimeDialog,
                { _, h, m -> end = h * 60 + m; showTimes() }, end / 60, end % 60, false).show()
        }
        focusCard.addView(startRow)
        focusCard.addView(divider())
        focusCard.addView(endRow)
        focusCard.addView(summary)
        showTimes()
        p.addView(focusCard)

        // ---- Allowed apps
        p.addView(sectionTitle("Apps allowed during focus hours"))
        val appsCard = card()
        appsCard.addView(text("Quiet Phone, your Phone app, the home screen and the keyboard always work. " +
            "Everything else, including Settings and the Play Store, closes until focus hours end.", 14f, muted))
        val appChecks = mutableMapOf<String, CheckBox>()
        packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .distinctBy { it.first }
            .filter { it.first != packageName && !BlockerService.isBlockedApp(this, it.first) }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, name) ->
                val cb = CheckBox(this)
                cb.text = name; cb.textSize = 15f; cb.setTextColor(ink); cb.isChecked = pkg in settings.allowedApps
                cb.buttonTintList = ColorStateList.valueOf(accent)
                cb.setPadding(dp(4), dp(6), 0, dp(6))
                appChecks[pkg] = cb
                appsCard.addView(cb)
            }
        p.addView(appsCard)

        // ---- Blocking and protection
        p.addView(sectionTitle("Blocking and protection"))
        val protectCard = card()
        blockSwitch = switchRow("Block Instagram and Facebook all day", settings.blockApps)
        protectCard.addView(blockSwitch)
        protectCard.addView(divider())
        protectSwitch = switchRow("Protect Quiet Phone from being switched off", settings.protectOn && settings.protectOffAt == 0L)
        protectCard.addView(protectSwitch)
        protectCard.addView(text("Closes Quiet Phone's App info, its uninstall screen and its Accessibility page. " +
            "Switching protection off takes 15 minutes to happen.", 13f, muted))
        protectStatus = text("", 13f, warn, top = 6)
        protectCard.addView(protectStatus)
        val adminBtn = pill("Make uninstalling harder", false) { askDeviceAdmin() }
        adminBtn.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) }
        protectCard.addView(adminBtn)
        p.addView(protectCard)

        // ---- What matters
        p.addView(sectionTitle("What matters to you"))
        val rulesCard = card()
        rulesCard.addView(text("In your own words", 14f, muted))
        val rules = input(settings.rules, 5)
        rulesCard.addView(rules)
        rulesCard.addView(text("Always important (one name per line)", 14f, muted, top = 14))
        val vips = input(settings.vipNames, 3, "Ammu\nAbbu")
        rulesCard.addView(vips)
        p.addView(rulesCard)

        // ---- Claude
        p.addView(sectionTitle("Claude sorting"))
        val claudeCard = card()
        val useClaude = switchRow("Let Claude sort the rest", settings.useClaude)
        claudeCard.addView(useClaude)
        claudeCard.addView(text("Sends the sender and message preview to Anthropic. Needs your own API key.", 13f, muted))
        val key = input(settings.apiKey, 1, "API key")
        key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        claudeCard.addView(key)
        val model = input(settings.model, 1, "Model")
        claudeCard.addView(model)
        p.addView(claudeCard)

        // ---- Permissions
        p.addView(sectionTitle("Permissions"))
        permissionsBox = card()
        p.addView(permissionsBox)

        // ---- Save
        fun save() {
            settings.rules = rules.text.toString()
            settings.vipNames = vips.text.toString()
            settings.useClaude = useClaude.isChecked
            settings.apiKey = key.text.toString()
            settings.model = model.text.toString()
            settings.blockApps = blockSwitch.isChecked
            settings.focusStart = start
            settings.focusEnd = end
            settings.allowedApps = appChecks.filterValues { it.isChecked }.keys
            settings.focusOn = focusSwitch.isChecked
            if (protectSwitch.isChecked) {
                settings.protectOn = true
                settings.protectOffAt = 0L
            } else if (settings.protectOn && settings.protectOffAt == 0L) {
                settings.protectOffAt = System.currentTimeMillis() + Settings.PROTECT_WAIT_MS
                Toast.makeText(this, "Protection switches off in 15 minutes", Toast.LENGTH_LONG).show()
            }
            Toast.makeText(this, "Saved", Toast.LENGTH_SHORT).show()
            refreshSettings()
        }
        val saveBtn = primary("Save") {
            val timesChanged = start != settings.focusStart || end != settings.focusEnd || !settings.focusOn
            if (focusSwitch.isChecked && timesChanged) {
                val startsNow = Focus.isActive(true, start, end)
                val what = if (startsNow)
                    "This starts right now, and the phone stays locked until ${Focus.clock(end)}. You can't change settings until then."
                else "The phone locks at ${Focus.clock(start)}."
                AlertDialog.Builder(this, R.style.QuietDialog)
                    .setTitle("Check your focus hours")
                    .setMessage("Every day from ${Focus.clock(start)} to ${Focus.clock(end)} (${Focus.lengthText(start, end)}).\n\n$what")
                    .setPositiveButton("That's right") { _, _ -> save() }
                    .setNegativeButton("Change times", null)
                    .show()
            } else save()
        }
        p.addView(saveBtn)

        lockables += listOf<View>(focusSwitch, startRow, endRow, blockSwitch, protectSwitch, adminBtn, rules, vips,
            useClaude, key, model, saveBtn)
        lockables += appChecks.values
    }

    private fun refreshSettings() {
        val focus = Focus.isActive(settings)
        val protecting = settings.protectionActive()
        lockables.forEach { it.isEnabled = !focus; it.alpha = if (focus) 0.45f else 1f }
        // While protection is on, the all-day block can't be switched off.
        if (!focus && protecting) { blockSwitch.isEnabled = false; blockSwitch.alpha = 0.45f }

        lockBanner.visibility = if (focus) View.VISIBLE else View.GONE
        lockBanner.text = "Focus hours until ${Focus.clock(settings.focusEnd)}. Settings are locked until then."

        val off = settings.protectOffAt
        protectSwitch.isChecked = protecting && off == 0L
        protectStatus.text = when {
            protecting && off > 0 -> "Protection switches off at ${SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(off))}."
            protecting -> "Protection is on."
            else -> ""
        }
        protectStatus.visibility = if (protecting) View.VISIBLE else View.GONE

        permissionsBox.removeAllViews()
        val notif = NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName)
        permissionRow("Notification access", notif, if (notif) "On" else "Off") {
            startActivity(Intent(AndroidSettings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permissionsBox.addView(divider())
        val blockerState = when {
            !blockerOn() -> "Off"
            !BlockerService.running -> "Stopped"
            else -> "On"
        }
        permissionRow("Blocking (Accessibility)", blockerState == "On", blockerState) {
            startActivity(Intent(AndroidSettings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        permissionsBox.addView(divider())
        val admin = adminOn()
        permissionRow("Uninstall guard", admin, if (admin) "On" else "Off") { askDeviceAdmin() }
        permissionsBox.addView(text(
            "If a switch is greyed out in Android settings, open Quiet Phone's App info, tap the three dots and choose " +
                "Allow restricted settings. If blocking shows Stopped, set Quiet Phone's battery use to Unrestricted.",
            13f, muted, top = 10))
    }

    private fun permissionRow(label: String, ok: Boolean, state: String, open: () -> Unit) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(10)); isClickable = true
        }
        row.setOnClickListener { if (!Focus.isActive(settings)) open() }
        row.addView(text(label, 15f, ink), LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val badge = text(state, 13f, if (ok) accent else warn, bold = true)
        badge.background = rounded(if (ok) accentSoft else warnSoft, 100)
        badge.setPadding(dp(10), dp(4), dp(10), dp(4))
        row.addView(badge)
        permissionsBox.addView(row)
    }

    private fun setupProblems(): List<String> {
        val out = mutableListOf<String>()
        if (!NotificationManagerCompat.getEnabledListenerPackages(this).contains(packageName))
            out += "Notification access is off, so messages can't be sorted."
        if (!blockerOn()) out += "Blocking is off, so Instagram and Facebook can still open."
        else if (!BlockerService.running) out += "Android has stopped the blocker. Set Quiet Phone's battery use to Unrestricted."
        return out
    }

    private fun blockerOn(): Boolean {
        val enabled = AndroidSettings.Secure.getString(contentResolver, AndroidSettings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        val me = ComponentName(this, BlockerService::class.java).flattenToString()
        return enabled.split(':').any { it.equals(me, ignoreCase = true) }
    }

    private fun adminOn(): Boolean {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        return dpm.isAdminActive(ComponentName(this, AdminReceiver::class.java))
    }

    private fun askDeviceAdmin() {
        if (adminOn()) {
            Toast.makeText(this, "The uninstall guard is already on", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
            .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, ComponentName(this, AdminReceiver::class.java))
            .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                "While this is on, Android won't uninstall Quiet Phone. It gives Quiet Phone no other control over your phone."))
    }
}

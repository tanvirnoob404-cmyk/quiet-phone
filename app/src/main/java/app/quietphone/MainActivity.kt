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
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        titles.addView(text(greeting(), 14f, muted))
        titles.addView(text("Quiet Phone", 28f, ink, bold = true))
        header.addView(titles, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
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
        HeldStore(this).purgeSensitive(this)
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

    private fun greeting(): String {
        val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        return when (h) { in 5..11 -> "Good morning"; in 12..16 -> "Good afternoon"; in 17..21 -> "Good evening"; else -> "Good night" }
    }

    private fun gradient(from: Int, to: Int, radius: Int) =
        GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(from, to)).apply { cornerRadius = dp(radius).toFloat() }

    /** A thin rounded bar filled to [fraction]. */
    private fun progressBar(fraction: Float): View {
        val track = FrameLayout(this)
        track.background = rounded(Color.parseColor("#33FFFFFF"), 100)
        val fill = View(this)
        fill.background = rounded(Color.WHITE, 100)
        track.addView(fill, FrameLayout.LayoutParams(0, MATCH_PARENT))
        track.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(8)).apply { topMargin = dp(14) }
        track.post { fill.layoutParams = FrameLayout.LayoutParams((track.width * fraction).toInt(), MATCH_PARENT) }
        return track
    }

    private fun statTile(number: Int, label: String, color: Int): View {
        val t = card()
        t.gravity = Gravity.CENTER_HORIZONTAL
        t.setPadding(dp(8), dp(14), dp(8), dp(14))
        t.addView(text("$number", 26f, color, bold = true).apply { gravity = Gravity.CENTER })
        t.addView(text(label, 12f, muted).apply { gravity = Gravity.CENTER })
        t.layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
        return t
    }

    private fun startFocusNow(minutes: Int) {
        val end = System.currentTimeMillis() + minutes * 60_000L
        val endText = SimpleDateFormat("h:mm a", Locale.getDefault()).format(Date(end))
        AlertDialog.Builder(this, R.style.QuietDialog)
            .setTitle("Focus until $endText?")
            .setMessage("Every app except the ones you allow will close until $endText, and settings will be locked. " +
                "You can still use Quiet Phone and make calls.")
            .setPositiveButton("Start") { _, _ ->
                settings.focusSessionStart = System.currentTimeMillis()
                settings.focusUntil = end
                buildHome()
            }
            .setNegativeButton("Not now", null)
            .show()
    }

    private fun breakCard(): View {
        val c = card()
        val left = Breaks.left(settings)
        val mins = settings.breakMinutes
        c.addView(text("Instagram and Facebook break", 16f, ink, bold = true))
        if (Breaks.active(settings)) {
            c.addView(text("They're open until ${Breaks.endText(settings)}. After that they close again.", 14f, muted, top = 2))
            val end = pill("End break now", false) {
                settings.breakUntil = 0L
                buildHome()
            }
            end.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(12) }
            c.addView(end)
            return c
        }
        val plural = if (left == 1) "break" else "breaks"
        c.addView(text("$left $plural left today, $mins minutes each, from ${Focus.clock(settings.breakAfter)}.",
            14f, muted, top = 2))
        val why = Breaks.whyNot(settings)
        if (why != null) {
            c.addView(text(why, 14f, warn, top = 8))
        } else {
            val go = primary("Start a $mins-minute break") {
                val endText = SimpleDateFormat("h:mm a", Locale.getDefault())
                    .format(Date(System.currentTimeMillis() + mins * 60_000L))
                val after = left - 1
                AlertDialog.Builder(this, R.style.QuietDialog)
                    .setTitle("Open Instagram and Facebook until $endText?")
                    .setMessage("This uses one of today's breaks. You'll have $after left. They close again at $endText.")
                    .setPositiveButton("Start break") { _, _ -> Breaks.start(settings); buildHome() }
                    .setNegativeButton("Not now", null)
                    .show()
            }
            go.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(12) }
            c.addView(go)
        }
        return c
    }

    private fun buildHome() {
        home.removeAllViews()
        val all = HeldStore(this).all()
        val importantAll = all.filter { it.verdict == Verdict.IMPORTANT.name }
        val waiting = importantAll.filter { it.reply == null }
        val later = all.filter { it.verdict != Verdict.IMPORTANT.name }
        val focus = Focus.isActive(settings)

        // Hero card
        val hero = card(accent, null)
        hero.background = gradient(Color.parseColor("#1F6F66"), Color.parseColor("#2F8F80"), 24)
        hero.setPadding(dp(20), dp(20), dp(20), dp(20))
        val heroTop = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val heroText = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heroText.addView(text(if (focus) "Focus is on" else "Right now", 13f, Color.parseColor("#BFE0DA"), bold = true))
        heroText.addView(text(
            when {
                waiting.size == 1 -> "1 message needs you"
                waiting.size > 1 -> "${waiting.size} messages need you"
                else -> "All quiet"
            }, 26f, Color.WHITE, bold = true, top = 2))
        heroTop.addView(heroText, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        heroTop.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher_foreground) },
            LinearLayout.LayoutParams(dp(72), dp(72)))
        hero.addView(heroTop)
        val sub = when {
            focus -> "Until ${Focus.endText(settings)}. Only what matters gets through."
            Breaks.active(settings) -> "On a break. Instagram and Facebook close at ${Breaks.endText(settings)}."
            settings.focusOn -> "Focus hours start at ${Focus.clock(settings.focusStart)}."
            else -> "Instagram and Facebook are closed. Your messages are sorted here."
        }
        hero.addView(text(sub, 14f, Color.parseColor("#DDEFEB"), top = 6))
        if (focus) {
            val f = Focus.progress(settings)
            if (f > 0f) {
                hero.addView(progressBar(f))
                hero.addView(text(Focus.remainingText(settings), 13f, Color.parseColor("#DDEFEB"), top = 6))
            }
        }
        home.addView(hero)

        home.addView(askCard())

        // Numbers for today
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        stats.addView(statTile(waiting.size, "need you", accent))
        stats.addView(Space(this), LinearLayout.LayoutParams(dp(10), 1))
        stats.addView(statTile(later.size, "can wait", ink))
        stats.addView(Space(this), LinearLayout.LayoutParams(dp(10), 1))
        stats.addView(statTile(Stats.blockedToday(this), "distractions\nstopped today", Color.parseColor("#B5541C")))
        home.addView(stats, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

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

        // Focus now
        if (!focus) {
            val fc = card()
            fc.addView(text("Need a quiet stretch?", 16f, ink, bold = true))
            fc.addView(text("Lock everything except your allowed apps, starting now.", 14f, muted, top = 2))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(12), 0, 0) }
            listOf(30 to "30 min", 60 to "1 hour", 120 to "2 hours").forEachIndexed { i, (mins, label) ->
                if (i > 0) row.addView(Space(this), LinearLayout.LayoutParams(dp(8), 1))
                row.addView(pill(label, i == 1) { startFocusNow(mins) }, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            }
            fc.addView(row)
            home.addView(fc)
        }

        // Instagram and Facebook breaks
        if (settings.blockApps && settings.breaksOn && !focus) home.addView(breakCard())

        // Tabs (segmented)
        val seg = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(Color.parseColor("#E9E5DE"), 100)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun segBtn(label: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
            text = label; textSize = 14f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            setTextColor(if (selected) ink else muted)
            if (selected) background = rounded(surface, 100)
            setPadding(0, dp(9), 0, dp(9))
            setOnClickListener { onClick() }
        }
        seg.addView(segBtn("Important · ${importantAll.size}", !showHeld) { showHeld = false; buildHome() },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        seg.addView(segBtn("Can wait · ${later.size}", showHeld) { showHeld = true; buildHome() },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        home.addView(seg, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(12) })

        val items = (if (showHeld) later else importantAll).asReversed().take(60)
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(28), 0, dp(28)) }
            empty.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_stat_quiet); setColorFilter(Color.parseColor("#C9C3B9"))
            }, LinearLayout.LayoutParams(dp(56), dp(56)))
            empty.addView(text(if (showHeld) "Nothing waiting." else "Nothing important right now.", 15f, muted, top = 8))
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

    private var lastAnswer: String? = null

    /** "Ask about your messages": answered on the phone, or by Claude if Claude sorting is on. */
    private fun askCard(): View {
        val c = card()
        c.addView(text("Ask about your messages", 16f, ink, bold = true))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val box = input("", 1, "Who messaged me on Instagram?")
        box.setSingleLine(true)
        row.addView(box, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f).apply { rightMargin = dp(8); topMargin = dp(8) })
        val answer = text(lastAnswer ?: "", 15f, ink, top = 12)
        answer.visibility = if (lastAnswer == null) View.GONE else View.VISIBLE
        fun ask(q: String) {
            if (q.isBlank()) return
            box.setText(q)
            answer.visibility = View.VISIBLE
            answer.setTextColor(muted)
            answer.text = "Looking…"
            Thread {
                val a = Ask.answer(applicationContext, q)
                runOnUiThread { lastAnswer = a; answer.setTextColor(ink); answer.text = a }
            }.start()
        }
        row.addView(pill("Ask", true) { ask(box.text.toString()) }, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(8) })
        c.addView(row)
        val chips = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(10), 0, 0) }
        listOf("Who messaged me today?", "Anything on Instagram?", "Anything important?").forEachIndexed { i, q ->
            if (i > 0) chips.addView(Space(this), LinearLayout.LayoutParams(dp(6), 1))
            chips.addView(pill(q, false) { ask(q) }.apply { textSize = 12f; setPadding(dp(10), dp(6), dp(10), dp(6)) })
        }
        c.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(chips) })
        c.addView(answer)
        val how = if (settings.useClaude && settings.apiKey.isNotBlank()) "Claude answers, using your saved messages."
            else "Answered on your phone. Nothing is sent anywhere."
        c.addView(text(how, 12f, muted, top = 10))
        return c
    }

    private fun confirmClear() {
        AlertDialog.Builder(this, R.style.QuietDialog)
            .setTitle("Clear all messages?")
            .setMessage("This removes every message from Quiet Phone. It doesn't delete anything in WhatsApp, Instagram or Facebook.")
            .setPositiveButton("Clear") { _, _ -> HeldStore(this).clear(); buildHome() }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun appColor(app: String): Int = when {
        app.contains("WhatsApp", true) -> Color.parseColor("#25A366")
        app.contains("Instagram", true) -> Color.parseColor("#C13584")
        app.contains("Messenger", true) -> Color.parseColor("#0A7CFF")
        app.contains("Facebook", true) -> Color.parseColor("#1877F2")
        app.contains("Gmail", true) -> Color.parseColor("#D93025")
        else -> accent
    }

    private fun messageCard(m: Held, fmt: SimpleDateFormat): View {
        val c = card()
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val appC = appColor(m.app)
        val avatar = text(m.title.trim().take(1).uppercase().ifEmpty { "?" }, 18f, Color.WHITE, bold = true)
        avatar.gravity = Gravity.CENTER
        avatar.background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(appC) }
        top.addView(avatar, LinearLayout.LayoutParams(dp(42), dp(42)).apply { rightMargin = dp(12) })
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        names.addView(text(m.title, 16f, ink, bold = true))
        names.addView(text("${m.app} · ${fmt.format(Date(m.time))}", 12f, muted))
        top.addView(names, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        c.addView(top)
        c.addView(text(m.text, 15f, ink, top = 10))

        when {
            m.reply != null -> c.addView(text("You replied: ${m.reply}", 14f, accent, top = 10))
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

        // ---- Breaks
        p.addView(sectionTitle("Short breaks"))
        val breakCard = card()
        val breaksSwitch = switchRow("Allow short Instagram and Facebook breaks", settings.breaksOn)
        breakCard.addView(breaksSwitch)
        breakCard.addView(text("You start a break yourself from the home page. Breaks never work during focus.", 13f, muted))
        var bMinutes = settings.breakMinutes
        var bCount = settings.breaksPerDay
        var bAfter = settings.breakAfter
        val choicePills = mutableListOf<View>()
        fun choiceRow(label: String, options: List<Int>, suffix: String, get: () -> Int, set: (Int) -> Unit): View {
            val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(0, dp(12), 0, 0) }
            wrap.addView(text(label, 15f, ink))
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, 0) }
            fun render() {
                row.removeAllViews()
                choicePills.removeAll { it.parent == row }
                options.forEachIndexed { i, v ->
                    if (i > 0) row.addView(Space(this), LinearLayout.LayoutParams(dp(6), 1))
                    val b = pill("$v$suffix", v == get()) { set(v); render() }
                    choicePills += b
                    row.addView(b, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
                }
            }
            render()
            wrap.addView(row)
            return wrap
        }
        breakCard.addView(choiceRow("Minutes per break", listOf(5, 10, 15), " min", { bMinutes }, { bMinutes = it }))
        breakCard.addView(choiceRow("Breaks per day", listOf(1, 2, 3, 4, 5), "", { bCount }, { bCount = it }))
        val afterRow = timeRow("Breaks allowed after")
        fun showAfter() { (afterRow.getChildAt(1) as TextView).text = Focus.clock(bAfter) }
        afterRow.setOnClickListener {
            TimePickerDialog(this, R.style.SpinnerTimeDialog,
                { _, h, m -> bAfter = h * 60 + m; showAfter() }, bAfter / 60, bAfter % 60, false).show()
        }
        showAfter()
        breakCard.addView(divider().apply { layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, dp(1)).apply { topMargin = dp(12) } })
        breakCard.addView(afterRow)
        breakCard.addView(text("While protection is on, you can only make breaks stricter: shorter, fewer or later.", 13f, muted))
        p.addView(breakCard)

        // ---- Money apps and codes
        p.addView(sectionTitle("Never touched"))
        val moneyCard = card()
        moneyCard.addView(text("Quiet Phone never reads, keeps, shows or sends anything from money apps, and never " +
            "touches them on screen, not even during focus. Codes, PINs and money alerts from any app are left alone too.",
            14f, muted))
        moneyCard.addView(text("Always included: bKash, Nagad, Rocket, Upay, Tap, CellFin, banks, wallets, Pay apps " +
            "and anything with a one-time code or PIN.", 14f, ink, top = 8))
        moneyCard.addView(text("Add more (one name per line, like your bank or a sender)", 14f, muted, top = 14))
        val extraWords = input(settings.extraBlockedWords, 3, "Dutch-Bangla\nBRAC")
        moneyCard.addView(extraWords)
        p.addView(moneyCard)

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
            settings.extraBlockedWords = extraWords.text.toString()
            HeldStore(this).purgeSensitive(this)
            settings.vipNames = vips.text.toString()
            settings.useClaude = useClaude.isChecked
            settings.apiKey = key.text.toString()
            settings.model = model.text.toString()
            settings.blockApps = blockSwitch.isChecked
            settings.focusStart = start
            settings.focusEnd = end
            settings.allowedApps = appChecks.filterValues { it.isChecked }.keys
            settings.focusOn = focusSwitch.isChecked
            if (settings.protectionActive()) {
                // Protected: breaks can only get stricter.
                val loosened = (breaksSwitch.isChecked && !settings.breaksOn) || bMinutes > settings.breakMinutes ||
                    bCount > settings.breaksPerDay || bAfter < settings.breakAfter
                settings.breaksOn = settings.breaksOn && breaksSwitch.isChecked
                settings.breakMinutes = minOf(bMinutes, settings.breakMinutes)
                settings.breaksPerDay = minOf(bCount, settings.breaksPerDay)
                settings.breakAfter = maxOf(bAfter, settings.breakAfter)
                if (loosened) Toast.makeText(this,
                    "Protection is on, so breaks can only get stricter. Looser changes weren't saved.", Toast.LENGTH_LONG).show()
            } else {
                settings.breaksOn = breaksSwitch.isChecked
                settings.breakMinutes = bMinutes
                settings.breaksPerDay = bCount
                settings.breakAfter = bAfter
            }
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
        lockables += listOf<View>(breaksSwitch, afterRow, extraWords)
        lockables += choicePills
    }

    private fun refreshSettings() {
        val focus = Focus.isActive(settings)
        val protecting = settings.protectionActive()
        lockables.forEach { it.isEnabled = !focus; it.alpha = if (focus) 0.45f else 1f }
        // While protection is on, the all-day block can't be switched off.
        if (!focus && protecting) { blockSwitch.isEnabled = false; blockSwitch.alpha = 0.45f }

        lockBanner.visibility = if (focus) View.VISIBLE else View.GONE
        lockBanner.text = "Focus is on until ${Focus.endText(settings)}. Settings are locked until then."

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

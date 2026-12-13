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
    // Paper and ink, like an e-ink screen.
    private val bg = Color.parseColor("#ECE7DB")
    private val surface = Color.parseColor("#F7F4EC")
    private val ink = Color.parseColor("#141414")
    private val muted = Color.parseColor("#6B675E")
    private val accent = Color.parseColor("#141414")
    private val accentSoft = Color.parseColor("#E2DDD0")
    private val peach = Color.parseColor("#141414")
    private val warn = Color.parseColor("#8A4B0F")
    private val warnSoft = Color.parseColor("#F5E6CC")
    private val line = Color.parseColor("#141414")
    private val faint = Color.parseColor("#B8B2A5")

    private lateinit var settings: Settings
    private lateinit var home: LinearLayout
    private lateinit var askPage: LinearLayout
    private lateinit var settingsPage: LinearLayout
    private lateinit var pageTitle: TextView
    private lateinit var pageGreeting: TextView
    private lateinit var scroll: ScrollView
    private lateinit var nav: LinearLayout
    /** 0 = Today, 1 = Ask, 2 = Settings */
    private var tab = 0
    private var showHeld = false

    // Settings page state
    private val lockables = mutableListOf<View>()
    private lateinit var lockBanner: TextView
    private lateinit var permissionsBox: LinearLayout
    private lateinit var protectStatus: TextView
    private lateinit var blockSwitch: Switch
    private lateinit var protectSwitch: Switch
    private lateinit var breakStatus: TextView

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
            setPadding(dp(20), dp(24), dp(20), dp(24))
        }

        // Header
        val header = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val titles = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        pageGreeting = text(greeting(), 14f, muted)
        titles.addView(pageGreeting)
        pageTitle = text("Quiet Phone", 32f, ink, bold = true).apply { typeface = Typeface.create("sans-serif-black", Typeface.NORMAL) }
        titles.addView(pageTitle)
        header.addView(titles, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val badge = FrameLayout(this).apply {
            background = rounded(ink, 14)
        }
        badge.addView(ImageView(this).apply { setImageResource(R.drawable.ic_launcher_monochrome); setColorFilter(surface) },
            FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        header.addView(badge, LinearLayout.LayoutParams(dp(48), dp(48)))
        page.addView(header, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(20) })

        home = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        askPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        settingsPage = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        page.addView(home)
        page.addView(askPage)
        page.addView(settingsPage)
        buildSettings()

        scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(page, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        }
        nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            background = rounded(surface, 18, line)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
            fitsSystemWindows = true
        }
        root.addView(scroll, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        root.addView(nav, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply {
            setMargins(dp(16), dp(4), dp(16), dp(12))
        })
        setContentView(root)
    }

    private fun buildNav() {
        nav.removeAllViews()
        listOf(Triple(R.drawable.ic_nav_home, "Today", 0), Triple(R.drawable.ic_nav_ask, "Ask", 1),
            Triple(R.drawable.ic_nav_settings, "Settings", 2)).forEach { (icon, label, i) ->
            val on = i == tab
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(10))
                background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#22000000")),
                    if (on) rounded(ink, 12) else rounded(Color.TRANSPARENT, 12), rounded(Color.WHITE, 12))
                isClickable = true
                setOnClickListener { if (tab != i) { tab = i; show(); scroll.scrollTo(0, 0) } }
            }
            item.addView(ImageView(this).apply {
                setImageResource(icon); setColorFilter(if (on) surface else muted)
            }, LinearLayout.LayoutParams(dp(22), dp(22)))
            if (on) item.addView(text(label, 14f, surface, bold = true).apply { setPadding(dp(8), 0, 0, 0) })
            nav.addView(item, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        }
    }

    override fun onResume() {
        super.onResume()
        HeldStore(this).purgeSensitive(this)
        show()
    }

    private fun show() {
        home.visibility = if (tab == 0) View.VISIBLE else View.GONE
        askPage.visibility = if (tab == 1) View.VISIBLE else View.GONE
        settingsPage.visibility = if (tab == 2) View.VISIBLE else View.GONE
        pageGreeting.text = when (tab) { 0 -> greeting(); 1 -> "Your messages"; else -> "Make it yours" }
        pageTitle.text = when (tab) { 0 -> "Quiet Phone"; 1 -> "Ask"; else -> "Settings" }
        buildNav()
        when (tab) { 0 -> buildHome(); 1 -> buildAsk(); else -> refreshSettings() }
    }

    // ------------------------------------------------------------------ building blocks

    private fun rounded(color: Int, radius: Int, stroke: Int? = null) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(minOf(radius, 18)).toFloat()
        if (stroke != null) setStroke(dp(2), stroke)
    }

    private fun card(color: Int = surface, stroke: Int? = line): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = rounded(color, 18, stroke)
        setPadding(dp(18), dp(18), dp(18), dp(18))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(14) }
    }

    /** A soft round badge with an emoji in it. */
    private fun iconBubble(emoji: String, tint: Int = accentSoft, size: Int = 40) = TextView(this).apply {
        text = emoji; textSize = size * 0.42f; gravity = Gravity.CENTER
        background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(tint) }
        layoutParams = LinearLayout.LayoutParams(dp(size), dp(size)).apply { rightMargin = dp(14) }
    }

    /** Icon, title and one line under it, used at the top of cards. */
    private fun cardHeader(emoji: String, title: String, sub: String?, tint: Int = accentSoft): LinearLayout {
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        t.addView(text(title, 17f, ink, bold = true))
        if (sub != null) t.addView(text(sub, 14f, muted, top = 2))
        row.addView(t, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        return row
    }

    private fun text(t: String, size: Float = 15f, color: Int = ink, bold: Boolean = false, top: Int = 0) =
        TextView(this).apply {
            text = t; textSize = size; setTextColor(color)
            if (bold) typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setLineSpacing(0f, 1.15f)
            setPadding(0, dp(top), 0, 0)
        }

    private fun pill(t: String, filled: Boolean, onClick: () -> Unit) = TextView(this).apply {
        text = t; textSize = 14f; gravity = Gravity.CENTER
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
        setTextColor(if (filled) surface else ink)
        val shape = rounded(if (filled) ink else surface, 12, line)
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
        background = doubleBorder()
        setPadding(dp(16), dp(14), dp(16), dp(14))
        layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8) }
    }

    /** Two thin black outlines with a gap, like the text box in the screenshots. */
    private fun doubleBorder(): android.graphics.drawable.Drawable {
        val outer = rounded(surface, 14, ink)
        val inner = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = dp(10).toFloat(); setStroke(dp(1), ink) }
        return android.graphics.drawable.LayerDrawable(arrayOf(outer, inner)).apply {
            setLayerInset(1, dp(4), dp(4), dp(4), dp(4))
        }
    }

    private fun switchRow(t: String, checked: Boolean) = Switch(this).apply {
        text = t; textSize = 15f; setTextColor(ink); isChecked = checked
        thumbTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(Color.WHITE, Color.WHITE))
        trackTintList = ColorStateList(
            arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf()),
            intArrayOf(ink, faint))
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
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
        track.background = rounded(accentSoft, 100, ink)
        val fill = View(this)
        fill.background = rounded(ink, 100)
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
        if (Breaks.active(settings)) {
            c.addView(cardHeader("☕", "You're on a break",
                "Instagram and Facebook are open until ${Breaks.endText(settings)}.", Color.parseColor("#FDE8DD")))
            val end = pill("End break now", false) {
                settings.breakUntil = 0L
                buildHome()
            }
            end.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(12) }
            c.addView(end)
            return c
        }
        val plural = if (left == 1) "break" else "breaks"
        c.addView(cardHeader("☕", "Instagram and Facebook break",
            "$left $plural left today, $mins minutes each, any time you like.", Color.parseColor("#FDE8DD")))
        Breaks.pendingText(settings)?.let { c.addView(text("Your change starts soon: $it.", 14f, ink, bold = true, top = 10)) }
        val why = Breaks.whyNot(settings)
        if (why != null) {
            c.addView(text(why, 14f, warn, top = 12))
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

    /** Small black label, like NEEDS ATTENTION on the e-ink screen. */
    private fun tag(t: String) = TextView(this).apply {
        text = t; textSize = 11f; setTextColor(surface); letterSpacing = 0.08f
        typeface = Typeface.create("monospace", Typeface.BOLD)
        background = rounded(ink, 6)
        setPadding(dp(8), dp(3), dp(8), dp(3))
        layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT)
    }

    private fun statusScreen(needYou: Int, focus: Boolean): View {
        val synced = "synced " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
        val loud = needYou > 0
        val device = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(Color.parseColor("#FBFAF6"), 18, ink)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val screen = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(if (loud) ink else Color.parseColor("#E9E6DD"), 10, if (loud) null else faint)
            setPadding(dp(18), dp(18), dp(18), dp(12))
        }
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val fg = if (loud) Color.WHITE else ink
        row.addView(ImageView(this).apply {
            setImageResource(if (loud) R.drawable.ic_bell else R.drawable.ic_launcher_monochrome); setColorFilter(fg)
        }, LinearLayout.LayoutParams(dp(if (loud) 52 else 72), dp(if (loud) 52 else 72)).apply { rightMargin = dp(12) })
        val words = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        words.addView(text(if (loud) "Needs\nattention" else "All quiet", 30f, fg).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL); setLineSpacing(0f, 0.95f)
        })
        words.addView(text(
            if (loud) "$needYou need${if (needYou == 1) "s" else ""} you now"
            else if (focus) "Nothing important. Focus is on, so rest easy."
            else "No important texts or emails. Don't fret.", 16f, fg, top = 4))
        row.addView(words, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        screen.addView(row)
        screen.addView(text(synced, 11f, if (loud) faint else muted, top = 8).apply {
            typeface = Typeface.MONOSPACE; gravity = Gravity.END
        }, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
        device.addView(screen)
        device.addView(View(this).apply { background = rounded(ink, 4) },
            LinearLayout.LayoutParams(dp(56), dp(4)).apply { gravity = Gravity.CENTER_HORIZONTAL; topMargin = dp(8) })
        device.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(14) }
        return device
    }

    private fun buildHome() {
        home.removeAllViews()
        val all = HeldStore(this).all()
        val importantAll = all.filter { it.verdict == Verdict.IMPORTANT.name }
        val waiting = importantAll.filter { it.reply == null }
        val later = all.filter { it.verdict != Verdict.IMPORTANT.name }
        val focus = Focus.isActive(settings)

        // Status screen, like a little e-ink display
        home.addView(statusScreen(waiting.size, focus))
        if (focus) {
            val f = Focus.progress(settings)
            val fc = card()
            fc.addView(tag("FOCUS ON"))
            fc.addView(text("Until ${Focus.endText(settings)}", 22f, ink, bold = true, top = 8))
            fc.addView(text("Only what matters gets through. ${if (f > 0f) Focus.remainingText(settings) + "." else ""}", 15f, muted, top = 2))
            if (f > 0f) fc.addView(progressBar(f))
            home.addView(fc)
        }

        // Ask shortcut
        val askBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#22000000")), rounded(surface, 14, line), null)
            setPadding(dp(18), dp(14), dp(18), dp(14)); isClickable = true
            setOnClickListener { tab = 1; show(); scroll.scrollTo(0, 0) }
        }
        askBar.addView(ImageView(this).apply { setImageResource(R.drawable.ic_nav_ask); setColorFilter(ink) },
            LinearLayout.LayoutParams(dp(20), dp(20)).apply { rightMargin = dp(12) })
        askBar.addView(text("Ask: who messaged me on Instagram?", 15f, muted))
        home.addView(askBar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(14) })

        // Numbers for today
        val stats = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        stats.addView(statTile(waiting.size, "need you", accent))
        stats.addView(Space(this), LinearLayout.LayoutParams(dp(10), 1))
        stats.addView(statTile(later.size, "can wait", ink))
        stats.addView(Space(this), LinearLayout.LayoutParams(dp(10), 1))
        stats.addView(statTile(Stats.blockedToday(this), "stopped\ntoday", peach))
        home.addView(stats, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT))

        // Setup problems, if any
        val problems = setupProblems()
        if (problems.isNotEmpty()) {
            val w = card(warnSoft, null)
            w.addView(text("Finish setting up", 16f, warn, bold = true))
            problems.forEach { w.addView(text(it, 14f, warn, top = 4)) }
            val open = pill("Open settings", false) { tab = 2; show(); scroll.scrollTo(0, 0) }
            open.layoutParams = LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { topMargin = dp(10) }
            w.addView(open)
            home.addView(w)
        }

        // Focus now
        if (!focus) {
            val fc = card()
            fc.addView(cardHeader("🌙", "Need a quiet stretch?", "Lock everything except your allowed apps, from now."))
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
            background = rounded(surface, 14, ink)
            setPadding(dp(4), dp(4), dp(4), dp(4))
        }
        fun segBtn(label: String, selected: Boolean, onClick: () -> Unit) = TextView(this).apply {
            text = label; textSize = 14f; gravity = Gravity.CENTER
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(if (selected) surface else muted)
            if (selected) background = rounded(ink, 10)
            setPadding(0, dp(9), 0, dp(9))
            setOnClickListener { onClick() }
        }
        seg.addView(segBtn("Pass · ${importantAll.size}", !showHeld) { showHeld = false; buildHome() },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        seg.addView(segBtn("Wait · ${later.size}", showHeld) { showHeld = true; buildHome() },
            LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        home.addView(seg, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { topMargin = dp(8); bottomMargin = dp(12) })

        val items = (if (showHeld) later else importantAll).asReversed().take(60)
        if (items.isEmpty()) {
            val empty = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(28), 0, dp(28)) }
            empty.addView(ImageView(this).apply {
                setImageResource(R.drawable.ic_launcher_monochrome); setColorFilter(faint)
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

    private fun buildAsk() {
        askPage.removeAllViews()
        askPage.addView(askCard())
        val tips = card(accentSoft, null)
        tips.addView(text("Try asking", 15f, accent, bold = true))
        listOf("Who messaged me yesterday?", "Anything from Ammu today?", "What did I miss on WhatsApp this week?",
            "Anything on Messenger in the last hour?").forEach { q ->
            tips.addView(text("“$q”", 14f, ink, top = 8))
        }
        tips.addView(text("bKash, bank messages, codes and PINs are never kept, so they never show here.", 13f, muted, top = 12))
        askPage.addView(tips)
    }

    /** "Ask about your messages": answered on the phone, or by Claude if Claude sorting is on. */
    private fun askCard(): View {
        val c = card()
        c.addView(cardHeader("💬", "Ask about your messages", "Plain questions work best."))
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

    private val openRows = mutableSetOf<String>()

    /** One message as a row: app, "Name: message", and PASS or wait. Tap a row to read it all and reply. */
    private fun messageCard(m: Held, fmt: SimpleDateFormat): View {
        val pass = m.verdict == Verdict.IMPORTANT.name
        val c = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = rounded(if (pass) Color.parseColor("#FBFAF6") else surface, 14, if (pass) ink else faint)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) }
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val appC = appColor(m.app)
        val square = text(m.app.trim().take(1).uppercase(), 15f, Color.WHITE, bold = true)
        square.gravity = Gravity.CENTER
        square.background = rounded(if (pass) appC else Color.parseColor("#C9C4B8"), 9)
        top.addView(square, LinearLayout.LayoutParams(dp(34), dp(34)).apply { rightMargin = dp(12) })
        val names = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        names.addView(text("${m.app} · ${fmt.format(Date(m.time))}", 12f, if (pass) muted else faint))
        names.addView(text("${m.title}: ${m.text}".replace("\n", " "), 15f, if (pass) ink else muted, bold = pass).apply {
            maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END
        })
        top.addView(names, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
        val badge = TextView(this).apply {
            text = if (pass) "PASS" else "wait"; textSize = 11f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(if (pass) surface else faint)
            background = rounded(if (pass) ink else Color.TRANSPARENT, 100, if (pass) null else faint)
            setPadding(dp(10), dp(3), dp(10), dp(3))
        }
        top.addView(badge, LinearLayout.LayoutParams(WRAP_CONTENT, WRAP_CONTENT).apply { leftMargin = dp(8) })
        c.addView(top)

        val detail = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        detail.addView(text(m.title.uppercase(), 20f, ink, top = 10).apply {
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        })
        detail.addView(text(m.text, 16f, ink, top = 2))
        when {
            m.reply != null -> detail.addView(text("You replied: ${m.reply}", 14f, ink, bold = true, top = 10))
            ReplyRegistry.has(m.id) -> detail.addView(replyRow(m))
            else -> detail.addView(text("Can't reply to this one from here", 12f, muted, top = 8))
        }
        detail.visibility = if (m.id in openRows) View.VISIBLE else View.GONE
        c.addView(detail)
        c.isClickable = true
        c.setOnClickListener {
            val open = detail.visibility != View.VISIBLE
            detail.visibility = if (open) View.VISIBLE else View.GONE
            if (open) openRows += m.id else openRows -= m.id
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

    /** A settings card that opens and closes when you tap its title. */
    private fun section(emoji: String, title: String, sub: String, content: LinearLayout, open: Boolean = false): View {
        val outer = card()
        val head = cardHeader(emoji, title, sub)
        val chevron = text(if (open) "⌃" else "⌄", 20f, muted)
        head.addView(chevron)
        head.isClickable = true
        head.background = RippleDrawable(ColorStateList.valueOf(Color.parseColor("#145B4FC4")), null, rounded(Color.WHITE, 16))
        outer.addView(head)
        content.background = null
        content.elevation = 0f
        content.setPadding(0, dp(14), 0, 0)
        content.layoutParams = LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
        content.visibility = if (open) View.VISIBLE else View.GONE
        outer.addView(content)
        head.setOnClickListener {
            val show = content.visibility != View.VISIBLE
            content.visibility = if (show) View.VISIBLE else View.GONE
            chevron.text = if (show) "⌃" else "⌄"
        }
        return outer
    }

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
        p.addView(text("Tap a section to open it. Your changes are kept when you tap Save changes at the bottom.",
            14f, muted).apply { setPadding(dp(4), 0, dp(4), dp(14)) })

        // ---- Focus hours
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
        p.addView(section("🌙", "Focus hours", "Lock the phone at set times every day", focusCard))

        // ---- Allowed apps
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
        p.addView(section("✅", "Allowed apps", "Apps that still open during focus", appsCard))

        // ---- Blocking and protection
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
        p.addView(section("🛡️", "Blocking and protection", "Instagram, Facebook and uninstall guard", protectCard))

        // ---- Breaks
        val breakCard = card()
        val breaksSwitch = switchRow("Allow short Instagram and Facebook breaks", settings.breaksOn)
        breakCard.addView(breaksSwitch)
        breakCard.addView(text("You start a break yourself from the home page. Breaks never work during focus.", 13f, muted))
        var bMinutes = settings.breakMinutes
        var bCount = settings.breaksPerDay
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
        breakCard.addView(text("While protection is on, shorter or fewer breaks start right away. " +
            "Longer or extra breaks start 15 minutes after you save.", 13f, muted, top = 10))
        breakStatus = text("", 14f, ink, bold = true, top = 8)
        breakCard.addView(breakStatus)
        p.addView(section("☕", "Short breaks", "A few minutes of Instagram and Facebook", breakCard))

        // ---- Money apps and codes
        val moneyCard = card()
        moneyCard.addView(text("Quiet Phone never reads, keeps, shows or sends anything from money apps, and never " +
            "touches them on screen, not even during focus. Codes, PINs and money alerts from any app are left alone too.",
            14f, muted))
        moneyCard.addView(text("Always included: bKash, Nagad, Rocket, Upay, Tap, CellFin, banks, wallets, Pay apps " +
            "and anything with a one-time code or PIN.", 14f, ink, top = 8))
        moneyCard.addView(text("Add more (one name per line, like your bank or a sender)", 14f, muted, top = 14))
        val extraWords = input(settings.extraBlockedWords, 3, "Dutch-Bangla\nBRAC")
        moneyCard.addView(extraWords)
        p.addView(section("🔒", "Never touched", "bKash, banks, codes and PINs stay out", moneyCard))

        // ---- What matters
        val rulesCard = card()
        rulesCard.addView(text("Write it the way you'd tell a friend.", 14f, muted))
        val rules = input(settings.rules, 5)
        rulesCard.addView(rules)
        rulesCard.addView(text("Always important (one name per line)", 14f, muted, top = 14))
        val vips = input(settings.vipNames, 3, "Ammu\nAbbu")
        rulesCard.addView(vips)
        p.addView(section("⭐", "What I care about", "Your rules and important people", rulesCard, open = true))

        // ---- Apps to include
        val includeCard = card()
        val includeSwitches = linkedMapOf<String, Switch>()
        Settings.INCLUDE_GROUPS.keys.forEach { group ->
            val sw = switchRow(group, group in settings.includedGroups)
            val box = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                background = rounded(surface, 14, ink)
                setPadding(dp(14), dp(4), dp(10), dp(4))
            }
            box.addView(sw)
            includeCard.addView(box, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT).apply { bottomMargin = dp(8) })
            includeSwitches[group] = sw
        }
        includeCard.addView(text("Switched-off apps keep their own notifications as usual.", 13f, muted, top = 4))
        p.addView(section("📥", "Apps to include", "Which apps Quiet Phone sorts for you", includeCard, open = true))

        // ---- Claude
        val claudeCard = card()
        val useClaude = switchRow("Let Claude sort the rest", settings.useClaude)
        claudeCard.addView(useClaude)
        claudeCard.addView(text("Sends the sender and message preview to Anthropic. Needs your own API key.", 13f, muted))
        val key = input(settings.apiKey, 1, "API key")
        key.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        claudeCard.addView(key)
        val model = input(settings.model, 1, "Model")
        claudeCard.addView(model)
        p.addView(section("✨", "Claude sorting", "Optional, needs your own API key", claudeCard))

        // ---- Permissions
        permissionsBox = card()
        p.addView(section("⚙️", "Permissions", "What Android lets Quiet Phone do", permissionsBox))

        // ---- Save
        fun save() {
            settings.rules = rules.text.toString()
            settings.extraBlockedWords = extraWords.text.toString()
            HeldStore(this).purgeSensitive(this)
            settings.vipNames = vips.text.toString()
            settings.includedGroups = includeSwitches.filterValues { it.isChecked }.keys
            settings.useClaude = useClaude.isChecked
            settings.apiKey = key.text.toString()
            settings.model = model.text.toString()
            settings.blockApps = blockSwitch.isChecked
            settings.focusStart = start
            settings.focusEnd = end
            settings.allowedApps = appChecks.filterValues { it.isChecked }.keys
            settings.focusOn = focusSwitch.isChecked
            if (settings.protectionActive()) {
                // Protected: stricter changes start now; looser ones start in 15 minutes, like switching protection off.
                Breaks.applyPending(settings)
                val moreMinutes = bMinutes > settings.breakMinutes
                val moreBreaks = bCount > settings.breaksPerDay
                val turnOn = breaksSwitch.isChecked && !settings.breaksOn
                settings.breaksOn = settings.breaksOn && breaksSwitch.isChecked
                if (!moreMinutes) settings.breakMinutes = bMinutes
                if (!moreBreaks) settings.breaksPerDay = bCount
                if (moreMinutes || moreBreaks || turnOn) {
                    val sameAsWaiting = settings.pendingBreaksAt > 0 &&
                        settings.pendingBreakMinutes == (if (moreMinutes) bMinutes else 0) &&
                        settings.pendingBreaksPerDay == (if (moreBreaks) bCount else 0) && settings.pendingBreaksOn == turnOn
                    if (!sameAsWaiting) {
                        settings.pendingBreakMinutes = if (moreMinutes) bMinutes else 0
                        settings.pendingBreaksPerDay = if (moreBreaks) bCount else 0
                        settings.pendingBreaksOn = turnOn
                        settings.pendingBreaksAt = System.currentTimeMillis() + Settings.PROTECT_WAIT_MS
                    }
                    Toast.makeText(this, "Protection is on, so longer or extra breaks start in 15 minutes: " +
                        "${Breaks.pendingText(settings)}.", Toast.LENGTH_LONG).show()
                } else Breaks.clearPending(settings)
            } else {
                settings.breaksOn = breaksSwitch.isChecked
                settings.breakMinutes = bMinutes
                settings.breaksPerDay = bCount
                Breaks.clearPending(settings)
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
        val saveBtn = primary("Save changes") {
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
        lockables += listOf<View>(breaksSwitch, extraWords)
        lockables += includeSwitches.values
        lockables += choicePills
    }

    private fun refreshSettings() {
        val pending = Breaks.pendingText(settings)
        breakStatus.text = if (pending != null) "Waiting to start: $pending." else
            "Now: ${settings.breakMinutes} minutes, ${settings.breaksPerDay} a day."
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
        val badge = text(state, 13f, if (ok) surface else warn, bold = true)
        badge.background = rounded(if (ok) ink else warnSoft, 8, if (ok) null else warn)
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

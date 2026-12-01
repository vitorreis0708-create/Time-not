package com.vitor.timeline

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextPaint
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ---------------------------------------------------------------- linha do tempo (desenho)
class TimelineView(c: Context) : View(c) {
    var events: List<Pair<Long, Task>> = emptyList()
        set(v) {
            field = v
            requestLayout()
            invalidate()
        }

    private val dp = c.resources.displayMetrics.density
    private val step = 170f * dp
    private val pad = 90f * dp
    private val fmtDay = SimpleDateFormat("EEE dd/MM", Locale("pt", "BR"))
    private val fmtHour = SimpleDateFormat("HH:mm", Locale.US)
    private val line = Paint(Paint.ANTI_ALIAS_FLAG)
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = TextPaint(Paint.ANTI_ALIAS_FLAG)

    fun xOf(i: Int): Float = pad + i * step

    fun focusIndex(): Int {
        val now = System.currentTimeMillis()
        for (i in events.indices) if (events[i].first > now) return i
        return maxOf(events.size - 1, 0)
    }

    override fun onMeasure(wSpec: Int, hSpec: Int) {
        val need = (pad * 2 + maxOf(events.size, 1) * step).toInt()
        setMeasuredDimension(maxOf(need, MeasureSpec.getSize(wSpec)), MeasureSpec.getSize(hSpec))
    }

    override fun onDraw(cv: Canvas) {
        val w = width.toFloat()
        val cy = height / 2f
        val now = System.currentTimeMillis()

        if (events.isEmpty()) {
            txt.color = C.PAST
            txt.textSize = 16f * dp
            txt.textAlign = Paint.Align.CENTER
            txt.typeface = Typeface.DEFAULT
            cv.drawText("Nenhuma tarefa ainda. Toque em + para adicionar.", w / 2f, cy, txt)
            return
        }

        line.style = Paint.Style.STROKE
        line.color = C.PURPLE
        line.strokeWidth = 4f * dp
        cv.drawLine(0f, cy, w, cy, line)

        var firstFuture = -1
        for (i in events.indices) {
            if (events[i].first > now) {
                firstFuture = i
                break
            }
        }

        for (i in events.indices) {
            val time = events[i].first
            val task = events[i].second
            val x = xOf(i)
            val past = time <= now
            val up = i % 2 == 0
            val col = if (past) C.DIM else C.PURPLE

            val ly = if (up) cy - 60f * dp else cy + 60f * dp
            line.color = col
            line.strokeWidth = 2f * dp
            cv.drawLine(x, cy, x, ly, line)

            dot.style = Paint.Style.FILL
            dot.color = col
            cv.drawCircle(x, cy, (if (i == firstFuture) 11f else 7f) * dp, dot)
            if (i == firstFuture) {
                dot.style = Paint.Style.STROKE
                dot.strokeWidth = 3f * dp
                cv.drawCircle(x, cy, 18f * dp, dot)
            }

            val dayY = if (up) ly - 62f * dp else ly + 20f * dp
            val timeY = if (up) ly - 36f * dp else ly + 46f * dp
            val titleY = if (up) ly - 16f * dp else ly + 66f * dp

            txt.textAlign = Paint.Align.CENTER

            txt.typeface = Typeface.DEFAULT
            txt.textSize = 12f * dp
            txt.color = if (past) C.PAST else C.LILAC
            cv.drawText(fmtDay.format(Date(time)), x, dayY, txt)

            txt.typeface = Typeface.DEFAULT_BOLD
            txt.textSize = 22f * dp
            txt.color = if (past) C.PAST else C.TEXT
            cv.drawText(fmtHour.format(Date(time)), x, timeY, txt)

            txt.typeface = Typeface.DEFAULT
            txt.textSize = 14f * dp
            val shown = TextUtils.ellipsize(task.title, txt, step - 12f * dp, TextUtils.TruncateAt.END)
            cv.drawText(shown.toString(), x, titleY, txt)
        }
    }
}

// ---------------------------------------------------------------- tela principal
class MainActivity : Activity() {
    private lateinit var tl: TimelineView
    private lateinit var hsv: HorizontalScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        try {
            build()
        } catch (e: Throwable) {
            val tv = TextView(this)
            tv.text = "Erro ao abrir o app:\n\n" + android.util.Log.getStackTraceString(e)
            tv.setTextIsSelectable(true)
            tv.setPadding(40, 60, 40, 40)
            val sv = ScrollView(this)
            sv.addView(tv)
            setContentView(sv)
        }
    }

    override fun onResume() {
        super.onResume()
        if (::tl.isInitialized) refresh()
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun build() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C.BG)
        root.setPadding(dp(16), dp(8), dp(16), dp(8))

        val bar = LinearLayout(this)
        bar.orientation = LinearLayout.HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL

        val title = TextView(this)
        title.text = "TIME LINE"
        title.setTextColor(C.PURPLE)
        title.textSize = 22f
        title.typeface = Typeface.DEFAULT_BOLD
        title.letterSpacing = 0.2f
        bar.addView(title, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bar.addView(barButton("+") { addTask {} })
        bar.addView(barButton("≡") { showList() })
        root.addView(
            bar,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        tl = TimelineView(this)
        hsv = HorizontalScrollView(this)
        hsv.isFillViewport = true
        hsv.isHorizontalScrollBarEnabled = false
        hsv.addView(
            tl,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )
        root.addView(hsv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        setContentView(root)
        window.statusBarColor = C.BG
        window.navigationBarColor = C.BG
        refresh()
    }

    private fun barButton(label: String, onClick: () -> Unit): TextView {
        val b = TextView(this)
        b.text = label
        b.textSize = 28f
        b.setTextColor(C.PURPLE)
        b.setPadding(dp(18), dp(2), dp(18), dp(2))
        b.setOnClickListener { onClick() }
        return b
    }

    private fun refresh() {
        val now = System.currentTimeMillis()
        val from = now - 7L * 86400000L
        val to = now + 60L * 86400000L
        val ev = mutableListOf<Pair<Long, Task>>()
        for (t in Store.load(this)) {
            for (x in Plan.between(t, from, to)) ev.add(Pair(x, t))
        }
        ev.sortBy { it.first }
        tl.events = ev
        hsv.post {
            val x = tl.xOf(tl.focusIndex()) - hsv.width / 3f
            hsv.scrollTo(maxOf(0, x.toInt()), 0)
        }
    }

    // ---------- lista de tarefas
    private fun showList() {
        val dlg = Dialog(this, android.R.style.Theme_DeviceDefault_NoActionBar_Fullscreen)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(C.BG)
        root.setPadding(dp(20), dp(10), dp(20), dp(10))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val ttl = TextView(this)
        ttl.text = "TAREFAS E HORÁRIOS"
        ttl.setTextColor(C.PURPLE)
        ttl.textSize = 20f
        ttl.typeface = Typeface.DEFAULT_BOLD
        head.addView(ttl, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL

        head.addView(barButton("+") { addTask { fillList(box) } })
        head.addView(barButton("X") { dlg.dismiss() })
        root.addView(
            head,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )

        val sv = ScrollView(this)
        sv.addView(box)
        root.addView(sv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))

        fillList(box)
        dlg.setContentView(root)
        dlg.show()
    }

    private fun fillList(box: LinearLayout) {
        box.removeAllViews()
        val list = Store.load(this).sortedWith(compareBy<Task>({ it.hour }, { it.minute }))
        if (list.isEmpty()) {
            val e = TextView(this)
            e.text = "Nenhuma tarefa ainda. Toque em + para adicionar."
            e.setTextColor(C.PAST)
            e.textSize = 16f
            e.setPadding(0, dp(20), 0, 0)
            box.addView(e)
        }
        for (t in list) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            row.setPadding(0, dp(10), 0, dp(10))

            val info = TextView(this)
            info.text = String.format(Locale.US, "%02d:%02d   ", t.hour, t.minute) + t.title + "\n" +
                REPEAT_NAMES[t.repeat] + " · início " +
                String.format(Locale.US, "%02d/%02d/%d", t.d, t.m + 1, t.y)
            info.setTextColor(C.TEXT)
            info.textSize = 16f
            row.addView(info, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

            val del = TextView(this)
            del.text = "Excluir"
            del.setTextColor(C.PURPLE)
            del.textSize = 15f
            del.setPadding(dp(16), dp(8), dp(16), dp(8))
            del.setOnClickListener {
                val all = Store.load(this)
                all.removeAll { it.id == t.id }
                Store.save(this, all)
                Alarms.cancel(this, t.id)
                refresh()
                fillList(box)
            }
            row.addView(del)
            box.addView(row)

            val sep = View(this)
            sep.setBackgroundColor(C.DIM)
            box.addView(sep, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
        }
    }

    // ---------- nova tarefa
    private fun addTask(onDone: () -> Unit) {
        val now = Calendar.getInstance()
        var hour = now.get(Calendar.HOUR_OF_DAY)
        var minute = now.get(Calendar.MINUTE)
        var y = now.get(Calendar.YEAR)
        var m = now.get(Calendar.MONTH)
        var d = now.get(Calendar.DAY_OF_MONTH)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(10), dp(20), dp(10))

        val et = EditText(this)
        et.hint = "O que fazer?"
        box.addView(et)

        val bTime = Button(this)
        bTime.text = String.format(Locale.US, "Hora: %02d:%02d", hour, minute)
        bTime.setOnClickListener {
            TimePickerDialog(this, { _, h, mi ->
                hour = h
                minute = mi
                bTime.text = String.format(Locale.US, "Hora: %02d:%02d", hour, minute)
            }, hour, minute, true).show()
        }
        box.addView(bTime)

        val bDate = Button(this)
        bDate.text = String.format(Locale.US, "Data: %02d/%02d/%d", d, m + 1, y)
        bDate.setOnClickListener {
            DatePickerDialog(this, { _, yy, mm, dd ->
                y = yy
                m = mm
                d = dd
                bDate.text = String.format(Locale.US, "Data: %02d/%02d/%d", d, m + 1, y)
            }, y, m, d).show()
        }
        box.addView(bDate)

        val sp = Spinner(this)
        sp.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, REPEAT_NAMES)
        box.addView(sp)

        val sv = ScrollView(this)
        sv.addView(box)

        AlertDialog.Builder(this, android.R.style.Theme_DeviceDefault_Dialog_Alert)
            .setTitle("Nova tarefa")
            .setView(sv)
            .setNegativeButton("Cancelar", null)
            .setPositiveButton("Salvar") { _, _ ->
                val name = et.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(this, "Escreva o que fazer.", Toast.LENGTH_SHORT).show()
                } else {
                    val t = Task(System.currentTimeMillis(), name, hour, minute, y, m, d, sp.selectedItemPosition)
                    val all = Store.load(this)
                    all.add(t)
                    Store.save(this, all)
                    Alarms.schedule(this, t)
                    if (!Alarms.canExact(this)) askExactAlarm()
                    refresh()
                    onDone()
                }
            }
            .show()
    }

    private fun askExactAlarm() {
        Toast.makeText(
            this, "Ative \"Alarmes e lembretes\" para o aviso chegar na hora certa.", Toast.LENGTH_LONG
        ).show()
        startActivity(
            Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + packageName))
        )
    }
}

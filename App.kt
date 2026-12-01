package com.vitor.timeline

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import java.util.Calendar
import org.json.JSONArray
import org.json.JSONObject

// ---------------------------------------------------------------- cores
object C {
    val BG = 0xFF000000.toInt()
    val PURPLE = 0xFFB04CFF.toInt()
    val LILAC = 0xFFDDB8FF.toInt()
    val DIM = 0xFF5B3A7A.toInt()
    val TEXT = 0xFFF3E8FF.toInt()
    val PAST = 0xFF7E6A93.toInt()
}

val REPEAT_NAMES = arrayOf("Não repete", "Todo dia", "Toda semana", "Todo mês", "Todo ano")

// ---------------------------------------------------------------- dados
data class Task(
    val id: Long,
    val title: String,
    val hour: Int,
    val minute: Int,
    val y: Int,
    val m: Int,   // mês 0-11
    val d: Int,
    val repeat: Int  // 0 nenhuma, 1 diária, 2 semanal, 3 mensal, 4 anual
)

object Store {
    private fun prefs(c: Context) = c.getSharedPreferences("timeline", Context.MODE_PRIVATE)

    fun load(c: Context): MutableList<Task> {
        val out = mutableListOf<Task>()
        try {
            val arr = JSONArray(prefs(c).getString("tasks", "[]"))
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                out.add(
                    Task(
                        o.getLong("id"), o.getString("title"), o.getInt("h"), o.getInt("min"),
                        o.getInt("y"), o.getInt("m"), o.getInt("d"), o.getInt("r")
                    )
                )
            }
        } catch (e: Exception) {
        }
        return out
    }

    fun save(c: Context, list: List<Task>) {
        val arr = JSONArray()
        for (t in list) {
            val o = JSONObject()
            o.put("id", t.id)
            o.put("title", t.title)
            o.put("h", t.hour)
            o.put("min", t.minute)
            o.put("y", t.y)
            o.put("m", t.m)
            o.put("d", t.d)
            o.put("r", t.repeat)
            arr.put(o)
        }
        prefs(c).edit().putString("tasks", arr.toString()).apply()
    }
}

// ---------------------------------------------------------------- datas
object Plan {
    // n-ésima ocorrência da tarefa (sempre calculada a partir da data inicial)
    fun at(t: Task, n: Int): Long {
        val c = Calendar.getInstance()
        c.set(t.y, t.m, t.d, t.hour, t.minute, 0)
        c.set(Calendar.MILLISECOND, 0)
        when (t.repeat) {
            1 -> c.add(Calendar.DAY_OF_YEAR, n)
            2 -> c.add(Calendar.DAY_OF_YEAR, 7 * n)
            3 -> c.add(Calendar.MONTH, n)
            4 -> c.add(Calendar.YEAR, n)
        }
        return c.timeInMillis
    }

    fun next(t: Task, after: Long): Long? {
        if (t.repeat == 0) {
            val x = at(t, 0)
            return if (x > after) x else null
        }
        var n = 0
        while (n < 20000) {
            val x = at(t, n)
            if (x > after) return x
            n++
        }
        return null
    }

    fun between(t: Task, from: Long, to: Long): List<Long> {
        val out = mutableListOf<Long>()
        var n = 0
        while (n < 20000) {
            val x = at(t, n)
            if (x > to) break
            if (x >= from) out.add(x)
            if (t.repeat == 0) break
            n++
        }
        return out
    }
}

// ---------------------------------------------------------------- alarmes
object Alarms {
    fun canExact(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return c.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()
    }

    private fun pi(c: Context, id: Long): PendingIntent {
        val i = Intent(c, AlarmReceiver::class.java)
        i.putExtra("id", id)
        return PendingIntent.getBroadcast(
            c, (id and 0x7FFFFFFFL).toInt(), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun schedule(c: Context, t: Task, margin: Long = 0L) {
        val at = Plan.next(t, System.currentTimeMillis() + margin) ?: return
        val am = c.getSystemService(AlarmManager::class.java)
        if (canExact(c)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, t.id))
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi(c, t.id))
        }
    }

    fun cancel(c: Context, id: Long) {
        c.getSystemService(AlarmManager::class.java).cancel(pi(c, id))
    }

    fun scheduleAll(c: Context) {
        for (t in Store.load(c)) schedule(c, t)
    }
}

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val id = i.getLongExtra("id", -1L)
        val t = Store.load(c).firstOrNull { it.id == id } ?: return
        Alert.show(c, t)
        Alarms.schedule(c, t, 30000L)  // agenda a próxima repetição, se houver
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        if (i.action == Intent.ACTION_BOOT_COMPLETED) Alarms.scheduleAll(c)
    }
}

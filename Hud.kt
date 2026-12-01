package com.vitor.timeline

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import java.util.Locale

// ---------------------------------------------------------------- aviso estilizado
object Hud {
    private fun cut(l: Float, t: Float, r: Float, b: Float, k: Float): Path {
        val p = Path()
        p.moveTo(l + k, t)
        p.lineTo(r - k, t)
        p.lineTo(r, t + k)
        p.lineTo(r, b - k)
        p.lineTo(r - k, b)
        p.lineTo(l + k, b)
        p.lineTo(l, b - k)
        p.lineTo(l, t + k)
        p.close()
        return p
    }

    private fun stroke(width: Float, color: Int, glow: Float): Paint {
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.style = Paint.Style.STROKE
        p.strokeWidth = width
        p.color = color
        if (glow > 0f) p.setShadowLayer(glow, 0f, 0f, color)
        return p
    }

    private fun mark(cv: Canvas, box: RectF, size: Float) {
        cv.drawRect(box, stroke(4f, C.LILAC, 10f))
        val tp = Paint(Paint.ANTI_ALIAS_FLAG)
        tp.color = C.TEXT
        tp.textSize = size
        tp.typeface = Typeface.DEFAULT_BOLD
        tp.textAlign = Paint.Align.CENTER
        val fm = tp.fontMetrics
        cv.drawText("!", box.centerX(), box.centerY() - (fm.ascent + fm.descent) / 2f, tp)
    }

    fun window(time: String, msg: String): Bitmap {
        val w = 1000
        val h = 500
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.drawColor(0xFF000000.toInt())

        val outer = cut(24f, 24f, w - 24f, h - 24f, 44f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.shader = LinearGradient(
            0f, 0f, 0f, h.toFloat(), 0xFF1E0C36.toInt(), 0xFF07030F.toInt(), Shader.TileMode.CLAMP
        )
        cv.drawPath(outer, fill)
        cv.drawPath(outer, stroke(7f, C.PURPLE, 22f))
        cv.drawPath(cut(48f, 48f, w - 48f, h - 48f, 30f), stroke(2f, 0x99DDB8FF.toInt(), 0f))

        mark(cv, RectF(84f, 84f, 164f, 164f), 62f)

        val title = Paint(Paint.ANTI_ALIAS_FLAG)
        title.color = C.TEXT
        title.textSize = 52f
        title.typeface = Typeface.DEFAULT_BOLD
        title.letterSpacing = 0.12f
        val label = "ALERTA"
        val tw = title.measureText(label)
        val tag = RectF(184f, 84f, 184f + tw + 60f, 164f)
        cv.drawRect(tag, stroke(4f, C.LILAC, 10f))
        val fm = title.fontMetrics
        cv.drawText(label, 214f, tag.centerY() - (fm.ascent + fm.descent) / 2f, title)

        val big = Paint(Paint.ANTI_ALIAS_FLAG)
        big.color = C.LILAC
        big.textSize = 84f
        big.typeface = Typeface.DEFAULT_BOLD
        big.textAlign = Paint.Align.RIGHT
        big.setShadowLayer(16f, 0f, 0f, C.PURPLE)
        cv.drawText(time, w - 90f, 160f, big)

        val body = TextPaint(Paint.ANTI_ALIAS_FLAG)
        body.color = C.TEXT
        body.textSize = 46f
        val layout = StaticLayout.Builder
            .obtain(msg, 0, msg.length, body, w - 168)
            .setMaxLines(3)
            .setEllipsize(TextUtils.TruncateAt.END)
            .setLineSpacing(0f, 1.2f)
            .build()
        cv.save()
        cv.translate(84f, 214f)
        layout.draw(cv)
        cv.restore()
        return bmp
    }

    fun icon(): Bitmap {
        val s = 192
        val bmp = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        val frame = cut(12f, 12f, s - 12f, s - 12f, 30f)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        fill.color = 0xFF12071F.toInt()
        cv.drawPath(frame, fill)
        cv.drawPath(frame, stroke(8f, C.PURPLE, 12f))
        mark(cv, RectF(58f, 58f, s - 58f, s - 58f), 70f)
        return bmp
    }
}

object Alert {
    const val CHANNEL = "timeline_alert"

    fun show(c: Context, t: Task) {
        val nm = c.getSystemService(NotificationManager::class.java)
        val ch = NotificationChannel(CHANNEL, "Avisos da Time Line", NotificationManager.IMPORTANCE_HIGH)
        ch.enableVibration(true)
        ch.lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        nm.createNotificationChannel(ch)

        val hhmm = String.format(Locale.US, "%02d:%02d", t.hour, t.minute)
        val open = PendingIntent.getActivity(
            c, 0, Intent(c, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = Notification.Builder(c, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setColor(C.PURPLE)
            .setLargeIcon(Hud.icon())
            .setContentTitle("É HORA! " + hhmm)
            .setContentText(t.title)
            .setStyle(
                Notification.BigPictureStyle()
                    .bigPicture(Hud.window(hhmm, t.title))
                    .setSummaryText(t.title)
            )
            .setCategory(Notification.CATEGORY_REMINDER)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(System.currentTimeMillis().toInt(), n)
    }
}

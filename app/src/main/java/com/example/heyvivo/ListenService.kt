package com.example.heyvivo

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Bundle
import android.os.IBinder
import android.telecom.TelecomManager
import android.util.Log
import android.widget.Toast
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import org.vosk.android.StorageService

class ListenService : Service(), RecognitionListener {
    private var model: Model? = null
    private var speech: SpeechService? = null
    private var armedUntil = 0L

    private val wake = Regex("\\b(hey|hay|hi|ok|okay|a)\\s+(vivo|viva|jovi|vivi|vivu|vevo|wivo)\\b")
    private val callWord = Regex("\\b(call|phone|dial|kol|call to)\\b")

    override fun onBind(i: Intent?): IBinder? = null

    override fun onStartCommand(i: Intent?, f: Int, id: Int): Int {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("vivo", "Voice listening", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "vivo")
            .setContentTitle("Hey Vivo listening")
            .setContentText("Bolo: Hey Vivo, call <naam>")
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true).build()
        startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        if (speech == null) {
            StorageService.unpack(this, "model", "model",
                { m -> model = m; begin() },
                { e -> Log.e("Vivo", "model error", e) })
        }
        return START_STICKY
    }

    private fun begin() {
        val m = model ?: return
        speech = SpeechService(Recognizer(m, 16000f), 16000f).also { it.startListening(this) }
    }

    private fun handle(text: String) {
        if (text.isBlank()) return
        val now = System.currentTimeMillis()
        val w = wake.find(text)
        var rest = text
        if (w != null) { rest = text.substring(w.range.last + 1).trim(); armedUntil = now + 7000 }
        else if (now > armedUntil) return
        val c = callWord.find(rest)
        val name = (if (c != null) rest.substring(c.range.last + 1) else if (w == null) rest else "").trim()
        if (name.isEmpty()) return
        armedUntil = 0
        val contact = ContactMatcher.best(this, name)
        if (contact == null) {
            Toast.makeText(this, "Contact nahi mila: $name", Toast.LENGTH_SHORT).show(); return
        }
        Toast.makeText(this, "Calling ${contact.name}", Toast.LENGTH_SHORT).show()
        try {
            getSystemService(TelecomManager::class.java)
                .placeCall(Uri.fromParts("tel", contact.number, null), Bundle())
        } catch (e: SecurityException) { Log.e("Vivo", "call perm", e) }
    }

    override fun onResult(h: String?) { h?.let { handle(JSONObject(it).optString("text")) } }
    override fun onFinalResult(h: String?) { h?.let { handle(JSONObject(it).optString("text")) } }
    override fun onPartialResult(h: String?) {}
    override fun onError(e: Exception?) { Log.e("Vivo", "err", e) }
    override fun onTimeout() { speech?.startListening(this) }

    override fun onDestroy() {
        speech?.stop(); speech?.shutdown(); model?.close()
        super.onDestroy()
    }
}

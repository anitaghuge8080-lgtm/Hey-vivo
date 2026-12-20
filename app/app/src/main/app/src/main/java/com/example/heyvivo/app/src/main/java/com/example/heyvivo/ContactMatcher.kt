package com.example.heyvivo

import android.content.Context
import android.provider.ContactsContract

data class Contact(val name: String, val number: String)

object ContactMatcher {
    private var cache: List<Contact> = emptyList()
    private var loadedAt = 0L

    fun load(ctx: Context): List<Contact> {
        if (System.currentTimeMillis() - loadedAt < 60_000 && cache.isNotEmpty()) return cache
        val out = ArrayList<Contact>()
        ctx.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, null
        )?.use {
            while (it.moveToNext()) {
                val n = it.getString(0) ?: continue
                val num = it.getString(1) ?: continue
                out.add(Contact(n, num))
            }
        }
        cache = out; loadedAt = System.currentTimeMillis()
        return out
    }

    // Sound-alike normalisation so "Rahool"/"Rahul", "Vikaas"/"Vikas" match
    private fun phon(s: String): String {
        var x = s.lowercase().filter { it.isLetter() }
        x = x.replace("oo", "u").replace("ee", "i").replace("aa", "a")
            .replace("w", "v").replace("ph", "f").replace("kh", "k")
            .replace("th", "t").replace("sh", "s").replace("z", "j")
            .replace("h", "").replace("y", "i")
        return x.replace(Regex("(.)\\1+"), "$1")
    }

    private fun lev(a: String, b: String): Int {
        val d = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            var prev = d[0]; d[0] = i
            for (j in 1..b.length) {
                val t = d[j]
                d[j] = minOf(d[j] + 1, d[j - 1] + 1, prev + if (a[i - 1] == b[j - 1]) 0 else 1)
                prev = t
            }
        }
        return d[b.length]
    }

    private fun sim(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        return 1.0 - lev(a, b).toDouble() / maxOf(a.length, b.length)
    }

    fun best(ctx: Context, spoken: String): Contact? {
        val q = phon(spoken)
        if (q.isEmpty()) return null
        var best: Contact? = null; var bestScore = 0.0
        for (c in load(ctx)) {
            val full = phon(c.name)
            var s = sim(q, full)
            for (w in c.name.split(" ")) s = maxOf(s, sim(q, phon(w)) * 0.97)
            if (s > bestScore) { bestScore = s; best = c }
        }
        return if (bestScore >= 0.6) best else null
    }
}

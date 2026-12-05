package de.uekala.spotlight.handy

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Gespeicherte Angaben: wo der Stick zu Hause und unterwegs (Tailscale) erreichbar ist, und das Token. */
class HandyPrefs(context: Context) {
    private val p = context.getSharedPreferences("spotlight_handy", Context.MODE_PRIVATE)

    var zuHause: String
        get() = p.getString("zu_hause", "")!!
        set(v) = p.edit().putString("zu_hause", v.trim()).apply()

    var unterwegs: String
        get() = p.getString("unterwegs", "")!!
        set(v) = p.edit().putString("unterwegs", v.trim()).apply()

    var token: String
        get() = p.getString("token", "")!!
        set(v) = p.edit().putString("token", v.trim()).apply()

    /** Grundadresse, unter der der Stick zuletzt geantwortet hat. */
    var zuletzt: String
        get() = p.getString("zuletzt", "")!!
        set(v) = p.edit().putString("zuletzt", v).apply()

    val eingerichtet: Boolean
        get() = HandyLogik.grundadresse(zuHause) != null || HandyLogik.grundadresse(unterwegs) != null
}

/** Antwort des Sticks: [code] 0 heißt, er war unter keiner Adresse erreichbar. */
class Antwort(val code: Int, val text: String, val ueber: String?) {
    val ok: Boolean get() = code in 200..299

    /** Kurzer Satz für den Nutzer, wenn es nicht geklappt hat; sonst null. */
    fun problem(): String? = when {
        ok -> null
        code == 0 -> "Spotlight ist nicht erreichbar. Läuft der Stick, und bist du im WLAN oder in Tailscale?"
        code == 403 -> "Spotlight verlangt ein Token. Trag es unter „Einrichtung“ bei „Verbindung“ ein."
        else -> "Das hat nicht geklappt: " + (HandyLogik.fehler(text) ?: "Fehler $code")
    }
}

/**
 * Spricht mit der App auf dem Stick. Probiert zuerst die zuletzt erreichte Adresse, dann die
 * andere (zu Hause im WLAN, unterwegs über Tailscale). Nur aus einem Hintergrund-Thread aufrufen.
 */
class Verbindung(private val prefs: HandyPrefs) {

    fun senden(pfad: String, context: Context? = null): Antwort {
        val adressen = HandyLogik.reihenfolge(listOf(prefs.zuHause, prefs.unterwegs), prefs.zuletzt)
        val heim = HandyLogik.grundadresse(prefs.zuHause)
        for (basis in adressen) {
            // Die Adresse im Heimnetz direkt übers WLAN ansprechen, damit Tailscale (Exit-Node,
            // Subnetz-Routen) sie nicht umleitet; geht das nicht, auf dem normalen Weg.
            val wlanNetz = if (basis == heim && context != null) wlanFuer(context, HandyLogik.host(basis)) else null
            val a = (if (wlanNetz != null) sicher { abrufen(basis + pfad, prefs.token, 2500, 8000, wlanNetz) } else null)
                ?: abrufen(basis + pfad, prefs.token, verbinden = 2500, lesen = 8000)
                ?: continue
            if (prefs.zuletzt != basis) prefs.zuletzt = basis
            return Antwort(a.first, a.second, basis)
        }
        return Antwort(0, "", null)
    }

    /**
     * Lädt eine Datei vom Stick nach [ziel] (z. B. die Handy-App). Gibt den HTTP-Code zurück
     * (0 = nicht erreichbar) und bei einem Fehler den Text der Antwort.
     */
    fun laden(pfad: String, ziel: File, context: Context? = null): Antwort {
        val adressen = HandyLogik.reihenfolge(listOf(prefs.zuHause, prefs.unterwegs), prefs.zuletzt)
        val heim = HandyLogik.grundadresse(prefs.zuHause)
        for (basis in adressen) {
            val wlanNetz = if (basis == heim && context != null) wlanFuer(context, HandyLogik.host(basis)) else null
            val a = (if (wlanNetz != null) sicher { dateiAbrufen(basis + pfad, prefs.token, ziel, wlanNetz) } else null)
                ?: dateiAbrufen(basis + pfad, prefs.token, ziel)
                ?: continue
            return Antwort(a.first, a.second, basis)
        }
        return Antwort(0, "", null)
    }

    /** Wie die Adresse heißt, über die es geklappt hat. */
    fun weg(basis: String?): String = when (basis) {
        null -> ""
        HandyLogik.grundadresse(prefs.zuHause) -> "im WLAN"
        HandyLogik.grundadresse(prefs.unterwegs) -> "über Tailscale"
        else -> ""
    }

    companion object {
        /** Code und Text der Antwort, oder null, wenn unter der Adresse niemand antwortet. */
        fun abrufen(adresse: String, token: String, verbinden: Int, lesen: Int, netz: Network? = null): Pair<Int, String>? {
            val c = try {
                // Mit [netz] direkt übers WLAN, auch wenn ein VPN (Tailscale mit Exit-Node) den übrigen Verkehr umleitet.
                (netz?.openConnection(URL(adresse)) ?: URL(adresse).openConnection()) as HttpURLConnection
            } catch (e: IOException) {
                return null
            }
            return try {
                c.connectTimeout = verbinden
                c.readTimeout = lesen
                c.instanceFollowRedirects = false
                c.setRequestProperty("Accept", "application/json")
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                val code = c.responseCode
                val strom = if (code >= 400) c.errorStream else c.inputStream
                val text = strom?.bufferedReader()?.use { it.readText().take(64 * 1024) }.orEmpty()
                code to text
            } catch (e: IOException) {
                null
            } finally {
                c.disconnect()
            }
        }

        /** Wie [abrufen], schreibt bei Erfolg (200) aber den Inhalt nach [ziel]. */
        private fun dateiAbrufen(adresse: String, token: String, ziel: File, netz: Network? = null): Pair<Int, String>? {
            val c = try {
                (netz?.openConnection(URL(adresse)) ?: URL(adresse).openConnection()) as HttpURLConnection
            } catch (e: IOException) {
                return null
            }
            return try {
                c.connectTimeout = 2500
                c.readTimeout = 60_000
                c.instanceFollowRedirects = false
                if (token.isNotEmpty()) c.setRequestProperty("Authorization", "Bearer $token")
                val code = c.responseCode
                if (code == 200) {
                    c.inputStream.use { ein -> ziel.outputStream().use { ein.copyTo(it) } }
                    code to ""
                } else {
                    val strom = if (code >= 400) c.errorStream else c.inputStream
                    code to strom?.bufferedReader()?.use { it.readText().take(64 * 1024) }.orEmpty()
                }
            } catch (e: IOException) {
                null
            } finally {
                c.disconnect()
            }
        }

        private fun <T> sicher(f: () -> T?): T? = try { f() } catch (e: SecurityException) { null }

        /** Ein Netz des Handys: Art (WLAN, LAN, VPN, Mobilfunk) und seine IPv4-Adressen. */
        class Netz(val netz: Network, val art: String, val adressen: List<String>) {
            val heimnetz: Boolean get() = art == "WLAN" || art == "LAN"
        }

        @Suppress("DEPRECATION")
        fun netze(context: Context): List<Netz> {
            val cm = context.getSystemService(ConnectivityManager::class.java) ?: return emptyList()
            return cm.allNetworks.mapNotNull { netz ->
                val f = cm.getNetworkCapabilities(netz) ?: return@mapNotNull null
                val art = when {
                    f.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
                    f.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobilfunk"
                    f.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WLAN"
                    f.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN"
                    else -> "anderes"
                }
                val adressen = cm.getLinkProperties(netz)?.linkAddresses.orEmpty()
                    .map { it.address }
                    .filterIsInstance<Inet4Address>()
                    .mapNotNull { it.hostAddress }
                Netz(netz, art, adressen)
            }
        }

        /** Heimnetz-Adressen des Handys im WLAN/LAN, beste zuerst (192.168.x vor 172.x vor 10.x). */
        private fun heimAdressen(context: Context): List<Pair<Network, String>> =
            netze(context).filter { it.heimnetz }
                .flatMap { n -> n.adressen.map { n.netz to it } }
                .filter { HandyLogik.heimnetzRang(it.second) != null }
                .sortedBy { HandyLogik.heimnetzRang(it.second) }

        /** Das WLAN, das zu [ziel] passt (gleiches /24-Netz), sonst das beste WLAN; null ohne WLAN. */
        private fun wlanFuer(context: Context, ziel: String?): Network? {
            val alle = heimAdressen(context)
            val netz = HandyLogik.netz24(ziel)
            return (alle.firstOrNull { HandyLogik.netz24(it.second) == netz } ?: alle.firstOrNull())?.first
        }

        /** Beste eigene Heimnetz-Adresse des Handys, sonst null. */
        fun eigeneWlanAdresse(context: Context): String? = heimAdressen(context).firstOrNull()?.second

        /** Kurze Übersicht der Netze des Handys für die Fehlersuche, z. B. „WLAN 192.168.178.12 · VPN 100.x“. */
        fun netzUebersicht(context: Context): String =
            netze(context).filter { it.adressen.isNotEmpty() }
                .joinToString(" · ") { it.art + " " + it.adressen.joinToString(", ") }

        /** Ergebnis der Suche: gefundene IP (oder null) und welche Netze durchsucht wurden. */
        /** [ueberRouter]: Der Stick antwortet unter der gespeicherten Adresse, obwohl er in einem anderen Netz als das Handy ist. */
        class Suche(val ip: String?, val netze: List<String>, val ueberRouter: Boolean = false)

        /**
         * Sucht Spotlight in allen Heimnetzen des Handys (je alle Adressen des /24-Netzes, Port 8765),
         * jeweils direkt über das passende WLAN.
         */
        fun suchen(context: Context, token: String, gespeichert: String = ""): Suche {
            val kandidaten = heimAdressen(context).distinctBy { HandyLogik.netz24(it.second) }.take(3)
            val netzNamen = kandidaten.map { HandyLogik.netz24(it.second) + ".x" }
            // Zuerst die gespeicherte Adresse: Viele Router verbinden mehrere Heimnetze (z. B. 192.168.1.x
            // und 192.168.178.x). Antwortet der Stick dort, ist alles in Ordnung, auch wenn das Netz ein anderes ist.
            val bekannt = HandyLogik.host(HandyLogik.grundadresse(gespeichert))
            if (bekannt != null && kandidaten.isNotEmpty()) {
                val adresse = "http://$bekannt:${HandyLogik.PORT}/status"
                val netz = wlanFuer(context, bekannt)
                val a = (if (netz != null) sicher { abrufen(adresse, token, verbinden = 1500, lesen = 3000, netz = netz) } else null)
                    ?: abrufen(adresse, token, verbinden = 1500, lesen = 3000)
                if (a != null && (HandyLogik.istSpotlight(a.second) || (a.first == 403 && "token" in a.second))) {
                    val fremd = netzNamen.none { it == HandyLogik.netz24(bekannt) + ".x" }
                    return Suche(bekannt, netzNamen, ueberRouter = fremd)
                }
            }
            val pool = Executors.newFixedThreadPool(48)
            val treffer = AtomicReference<String?>(null)
            for ((netz, eigene) in kandidaten) {
                for (ip in HandyLogik.nachbarn(eigene)) {
                    pool.execute {
                        if (treffer.get() != null) return@execute
                        val adresse = "http://$ip:${HandyLogik.PORT}/status"
                        val a = sicher { abrufen(adresse, token, verbinden = 800, lesen = 2000, netz = netz) }
                            ?: abrufen(adresse, token, verbinden = 800, lesen = 2000)
                        // Mit falschem Token antwortet Spotlight 403 – gefunden ist es trotzdem.
                        if (a != null && (HandyLogik.istSpotlight(a.second) || (a.first == 403 && "token" in a.second))) {
                            treffer.compareAndSet(null, ip)
                        }
                    }
                }
            }
            pool.shutdown()
            pool.awaitTermination(45, TimeUnit.SECONDS)
            pool.shutdownNow()
            return Suche(treffer.get(), netzNamen)
        }
    }
}

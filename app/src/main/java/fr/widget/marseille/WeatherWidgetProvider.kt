package fr.widget.marseille

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.Manifest
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.location.Geocoder
import android.content.SharedPreferences
import android.widget.RemoteViews
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.concurrent.thread

class WeatherWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { id -> showLoading(context, manager, id) }
        refresh(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) refresh(context)
    }

    private fun showLoading(context: Context, manager: AppWidgetManager, id: Int) {
        val views = RemoteViews(context.packageName, R.layout.widget_weather)
        attachRefresh(context, views)
        manager.updateAppWidget(id, views)
    }

    companion object {
        private const val ACTION_REFRESH = "fr.widget.marseille.REFRESH"
        private const val DEFAULT_LAT = 43.2965
        private const val DEFAULT_LON = 5.3698
        private const val DEFAULT_CITY = "Marseille"
        private const val PREFS = "weather_location"
        private const val KEY_LAT = "lat"
        private const val KEY_LON = "lon"
        private const val KEY_CITY = "city"
        private const val KEY_TIME = "saved_at"
        private const val MAX_AGE_MS = 24L * 60L * 60L * 1000L

        private data class WeatherLocation(val lat: Double, val lon: Double, val city: String)

        fun refresh(context: Context) {
            thread(name = "weather-fetch") {
                try {
                    val location = resolveLocation(context)
                    val data = downloadWeather(location)
                    val manager = AppWidgetManager.getInstance(context)
                    val component = ComponentName(context, WeatherWidgetProvider::class.java)
                    val ids = manager.getAppWidgetIds(component)
                    ids.forEach { id -> render(context, manager, id, data, location) }
                } catch (_: Exception) {
                    val manager = AppWidgetManager.getInstance(context)
                    val ids = manager.getAppWidgetIds(ComponentName(context, WeatherWidgetProvider::class.java))
                    ids.forEach { id ->
                        val views = RemoteViews(context.packageName, R.layout.widget_weather)
                        views.setTextViewText(R.id.source, "Météo indisponible · toucher pour réessayer")
                        attachRefresh(context, views)
                        manager.updateAppWidget(id, views)
                    }
                }
            }
        }

        private fun resolveLocation(context: Context): WeatherLocation {
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val now = System.currentTimeMillis()
            val freshCached = cachedLocation(prefs, now)

            // Lecture passive des derniers correctifs déjà connus par Android : aucun GPS n'est lancé.
            val fine = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            val coarse = context.checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (fine || coarse) {
                val manager = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                val candidates = mutableListOf<Location>()
                listOf(
                    LocationManager.PASSIVE_PROVIDER,
                    LocationManager.NETWORK_PROVIDER,
                    LocationManager.GPS_PROVIDER
                ).forEach { provider ->
                    try {
                        manager.getLastKnownLocation(provider)?.let { candidates.add(it) }
                    } catch (_: SecurityException) {
                    } catch (_: IllegalArgumentException) {
                    }
                }
                val best = candidates
                    .filter { now - it.time <= MAX_AGE_MS && it.time <= now + 60_000L }
                    .maxByOrNull { it.time }

                if (best != null) {
                    val city = reverseGeocode(context, best.latitude, best.longitude) ?: "Position actuelle"
                    val result = WeatherLocation(best.latitude, best.longitude, city)
                    prefs.edit()
                        .putString(KEY_LAT, result.lat.toString())
                        .putString(KEY_LON, result.lon.toString())
                        .putString(KEY_CITY, result.city)
                        .putLong(KEY_TIME, best.time)
                        .apply()
                    return result
                }
            }

            // Si le réglage de localisation est coupé, utiliser le dernier point mémorisé par l'app.
            if (freshCached != null) return freshCached
            return WeatherLocation(DEFAULT_LAT, DEFAULT_LON, DEFAULT_CITY)
        }

        private fun cachedLocation(prefs: SharedPreferences, now: Long): WeatherLocation? {
            val lat = prefs.getString(KEY_LAT, null)?.toDoubleOrNull() ?: return null
            val lon = prefs.getString(KEY_LON, null)?.toDoubleOrNull() ?: return null
            val savedAt = prefs.getLong(KEY_TIME, 0L)
            if (savedAt <= 0L || now - savedAt > MAX_AGE_MS || savedAt > now + 60_000L) return null
            return WeatherLocation(lat, lon, prefs.getString(KEY_CITY, "Position précédente") ?: "Position précédente")
        }

        @Suppress("DEPRECATION")
        private fun reverseGeocode(context: Context, lat: Double, lon: Double): String? {
            return try {
                if (!Geocoder.isPresent()) return null
                val addresses = Geocoder(context, Locale.FRENCH).getFromLocation(lat, lon, 1)
                val address = addresses?.firstOrNull()
                address?.locality ?: address?.subAdminArea ?: address?.adminArea
            } catch (_: Exception) {
                null
            }
        }

        private fun downloadWeather(location: WeatherLocation): JSONObject {
            val lat = location.lat
            val lon = location.lon
            val url = URL(
                "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                    "&current=temperature_2m,weather_code" +
                    "&daily=weather_code,temperature_2m_max,temperature_2m_min,sunrise,sunset" +
                    "&timezone=Europe%2FParis&forecast_days=7"
            )
            val connection = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 10000
                requestMethod = "GET"
                setRequestProperty("User-Agent", "MarseilleWeatherWidget/1.0")
            }
            return try {
                if (connection.responseCode !in 200..299) error("HTTP ${connection.responseCode}")
                JSONObject(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }

        private fun render(context: Context, manager: AppWidgetManager, id: Int, json: JSONObject, location: WeatherLocation) {
            val views = RemoteViews(context.packageName, R.layout.widget_weather)
            attachRefresh(context, views)

            val current = json.getJSONObject("current")
            val daily = json.getJSONObject("daily")
            val dates = daily.getJSONArray("time")
            val codes = daily.getJSONArray("weather_code")
            val highs = daily.getJSONArray("temperature_2m_max")
            val lows = daily.getJSONArray("temperature_2m_min")
            val sunrises = daily.getJSONArray("sunrise")
            val sunsets = daily.getJSONArray("sunset")

            val now = Date()
            val locale = Locale.FRENCH
            val dateFormat = SimpleDateFormat("EEEE d MMM", locale).apply {
                timeZone = TimeZone.getTimeZone("Europe/Paris")
            }
            val dateLabel = dateFormat.format(now).replaceFirstChar { it.uppercase(locale) }
            views.setTextViewText(R.id.date_text, dateLabel)
            views.setTextViewText(R.id.current_temp, "${current.getDouble("temperature_2m").toInt()}°")
            views.setTextViewText(R.id.current_icon, weatherEmoji(current.getInt("weather_code")))

            val todayMax = highs.getDouble(0).toInt()
            val todayMin = lows.getDouble(0).toInt()
            views.setTextViewText(R.id.high_low, "$todayMax° / $todayMin°")

            val nowSeconds = System.currentTimeMillis() / 1000L
            val eventParser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("Europe/Paris")
            }
            val sunEvents = (0 until sunrises.length()).flatMap { i ->
                listOf(
                    "Lever du soleil" to (eventParser.parse(sunrises.getString(i))?.time?.div(1000L) ?: 0L),
                    "Coucher du soleil" to (eventParser.parse(sunsets.getString(i))?.time?.div(1000L) ?: 0L)
                )
            }
            val nextSunEvent = sunEvents.filter { it.second > nowSeconds && it.second - nowSeconds <= 7200L }
                .minByOrNull { it.second }
            val sunLabel = nextSunEvent?.let {
                val time = SimpleDateFormat("HH:mm", Locale.FRANCE).apply {
                    timeZone = TimeZone.getTimeZone("Europe/Paris")
                }.format(Date(it.second * 1000L))
                "${it.first} $time"
            } ?: ""
            views.setTextViewText(R.id.sunrise, sunLabel)
            views.setTextViewText(R.id.city, location.city)

            val row = RemoteViews(context.packageName, R.layout.widget_weather)
            val dayViews = mutableListOf<RemoteViews>()
            for (i in 1 until minOf(dates.length(), 7)) {
                val date = dates.getString(i)
                val parsed = SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(date)
                val dayName = parsed?.let {
                    SimpleDateFormat("EEE", locale).format(it).replace(".", "").replaceFirstChar { c -> c.uppercase(locale) }
                } ?: "—"
                val item = RemoteViews(context.packageName, R.layout.forecast_day)
                item.setTextViewText(R.id.day_name, dayName)
                item.setTextViewText(R.id.day_icon, weatherEmoji(codes.getInt(i)))
                item.setTextViewText(R.id.day_temps, "${highs.getDouble(i).toInt()}°/${lows.getDouble(i).toInt()}°")
                dayViews.add(item)
            }
            // Le layout de prévision est alimenté en RemoteViews enfants.
            views.removeAllViews(R.id.forecast_row)
            dayViews.forEach { views.addView(R.id.forecast_row, it) }

            val updated = SimpleDateFormat("HH:mm", locale).format(now)
            views.setTextViewText(R.id.source, "Màj $updated · Open-Meteo")
            manager.updateAppWidget(id, views)
        }

        private fun attachRefresh(context: Context, views: RemoteViews) {
            val intent = Intent(context, WeatherWidgetProvider::class.java).apply { action = ACTION_REFRESH }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
            val pending = PendingIntent.getBroadcast(context, 1001, intent, flags)
            views.setOnClickPendingIntent(R.id.widget_card, pending)
        }

        private fun weatherEmoji(code: Int): String = when (code) {
            0 -> "☀️"
            1, 2 -> "🌤️"
            3 -> "☁️"
            45, 48 -> "🌫️"
            51, 53, 55, 56, 57 -> "🌦️"
            61, 63, 65, 66, 67, 80, 81, 82 -> "🌧️"
            71, 73, 75, 77, 85, 86 -> "❄️"
            95, 96, 99 -> "⛈️"
            else -> "🌤️"
        }
    }
}

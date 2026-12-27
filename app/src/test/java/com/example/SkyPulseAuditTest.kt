package com.example

import com.example.weather.astronomy.LunarAstronomyEngine
import com.example.weather.data.provider.InsightEngine
import com.example.weather.model.AirQualityData
import com.example.weather.model.CityLocation
import com.example.weather.model.CurrentWeather
import com.example.weather.model.DailyForecastPoint
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.InsightCategory
import com.example.weather.model.RadarFrame
import com.example.weather.model.RadarTimeline
import com.example.weather.model.SkyMood
import com.example.weather.model.TempUnit
import com.example.weather.model.WeatherFormatter
import com.example.weather.model.WindUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlin.math.abs

class SkyPulseAuditTest {

    private val friscoTx = CityLocation(
        id = "test_frisco",
        name = "Frisco",
        admin1 = "Texas",
        country = "United States",
        latitude = 33.1507,
        longitude = -96.8236,
        timezone = "America/Chicago"
    )

    private val tiruppurTn = CityLocation(
        id = "test_tiruppur",
        name = "Tiruppur",
        admin1 = "Tamil Nadu",
        country = "India",
        latitude = 11.1085,
        longitude = 77.3411,
        timezone = "Asia/Kolkata"
    )

    private fun epochForLocal(tzId: String, year: Int, monthZero: Int, day: Int, hour: Int, minute: Int = 0): Long {
        val tz = TimeZone.getTimeZone(tzId)
        return Calendar.getInstance(tz).apply {
            clear()
            set(year, monthZero, day, hour, minute, 0)
        }.timeInMillis
    }

    @Test
    fun frisco_winterAndSummer_astronomyAccuracyAndDst() {
        val tz = LunarAstronomyEngine.resolveTimeZone(friscoTx)
        assertEquals("America/Chicago", tz.id)

        // Winter solstice (CST, UTC-6): daylight ~10h
        val winterMs = epochForLocal("America/Chicago", 2026, Calendar.DECEMBER, 21, 12, 0)
        val winterSnap = LunarAstronomyEngine.computeCompleteSnapshot(friscoTx, winterMs)
        assertFalse("Winter Frisco should be CST (not DST)", tz.inDaylightTime(Date(winterMs)))
        assertNotNull(winterSnap.solar.sunriseMillis)
        assertNotNull(winterSnap.solar.sunsetMillis)
        assertTrue(
            "Winter daylight in Frisco (~33N) should be 9h45m-10h15m, was ${winterSnap.solar.daylightMinutes}m",
            winterSnap.solar.daylightMinutes in 585..615
        )
        // Check sunrise hour local is ~7 AM CST and sunset ~5 PM CST
        val wRiseHour = Calendar.getInstance(tz).apply { timeInMillis = winterSnap.solar.sunriseMillis!! }.get(Calendar.HOUR_OF_DAY)
        val wSetHour = Calendar.getInstance(tz).apply { timeInMillis = winterSnap.solar.sunsetMillis!! }.get(Calendar.HOUR_OF_DAY)
        assertTrue("Frisco winter sunrise should be 7 AM hour, got $wRiseHour", wRiseHour == 7)
        assertTrue("Frisco winter sunset should be 5 PM hour (17), got $wSetHour", wSetHour == 17)

        // Summer solstice (CDT, UTC-5): daylight ~14h20m
        val summerMs = epochForLocal("America/Chicago", 2026, Calendar.JUNE, 21, 12, 0)
        val summerSnap = LunarAstronomyEngine.computeCompleteSnapshot(friscoTx, summerMs)
        assertTrue("Summer Frisco should be CDT (DST)", tz.inDaylightTime(Date(summerMs)))
        assertEquals("CDT", tz.getDisplayName(tz.inDaylightTime(Date(summerMs)), TimeZone.SHORT))
        assertTrue(
            "Summer daylight in Frisco (~33N) should be 14h05m-14h35m, was ${summerSnap.solar.daylightMinutes}m",
            summerSnap.solar.daylightMinutes in 845..875
        )
    }

    @Test
    fun frisco_dstTransitionDays_springForwardAndFallBack() {
        val tz = LunarAstronomyEngine.resolveTimeZone(friscoTx)

        // Spring Forward 2026: March 8 (23-hour civil day)
        val springMs = epochForLocal("America/Chicago", 2026, Calendar.MARCH, 8, 12, 0)
        val springSolar = LunarAstronomyEngine.computeSolarAstronomy(springMs, friscoTx.latitude, friscoTx.longitude, tz)
        val springMoon = LunarAstronomyEngine.computeMoonDayEvents(springMs, friscoTx.latitude, friscoTx.longitude, tz)
        assertNotNull(springSolar.sunriseMillis)
        assertNotNull(springSolar.sunsetMillis)
        assertTrue(springMoon.samples.last().hourOfDay in 22.9..23.1)

        // Fall Back 2026: November 1 (25-hour civil day)
        val fallMs = epochForLocal("America/Chicago", 2026, Calendar.NOVEMBER, 1, 12, 0)
        val fallSolar = LunarAstronomyEngine.computeSolarAstronomy(fallMs, friscoTx.latitude, friscoTx.longitude, tz)
        val fallMoon = LunarAstronomyEngine.computeMoonDayEvents(fallMs, friscoTx.latitude, friscoTx.longitude, tz)
        assertNotNull(fallSolar.sunriseMillis)
        assertNotNull(fallSolar.sunsetMillis)
        assertTrue(fallMoon.samples.last().hourOfDay in 24.9..25.1)
    }

    @Test
    fun tiruppur_halfHourOffsetTimezone_astronomyAndCalendarConsistency() {
        val tz = LunarAstronomyEngine.resolveTimeZone(tiruppurTn)
        assertEquals("Asia/Kolkata", tz.id)
        assertEquals(19_800_000, tz.rawOffset) // +05:30

        val middayMs = epochForLocal("Asia/Kolkata", 2026, Calendar.DECEMBER, 23, 12, 0)
        val snap = LunarAstronomyEngine.computeCompleteSnapshot(tiruppurTn, middayMs)
        assertNotNull(snap.solar.sunriseMillis)
        assertNotNull(snap.solar.sunsetMillis)
        assertTrue(
            "Tiruppur (~11N) winter daylight should be ~11h15m-11h45m, was ${snap.solar.daylightMinutes}m",
            snap.solar.daylightMinutes in 670..710
        )

        val riseHour = Calendar.getInstance(tz).apply { timeInMillis = snap.solar.sunriseMillis!! }.get(Calendar.HOUR_OF_DAY)
        val setHour = Calendar.getInstance(tz).apply { timeInMillis = snap.solar.sunsetMillis!! }.get(Calendar.HOUR_OF_DAY)
        assertTrue("Tiruppur winter sunrise should be 6 AM hour IST, got $riseHour", riseHour == 6)
        assertTrue("Tiruppur winter sunset should be 5-6 PM hour IST, got $setHour", setHour in 17..18)

        // Calendar day 23 must match snapshot illumination & phase at midday
        val decDays = LunarAstronomyEngine.computeMonthlyLunarCalendar(2026, Calendar.DECEMBER, tiruppurTn, tz)
        assertEquals(31, decDays.size)
        val day23 = decDays.first { it.dayOfMonth == 23 }
        assertEquals(snap.instant.illuminationPct, day23.illuminationPct)
        assertTrue(abs(snap.instant.lunarAgeDays - day23.lunarAgeDays) < 0.05)
    }

    @Test
    fun singleSourceOfTruth_solarIsoMatchesFormattedAstronomy() {
        val tz = LunarAstronomyEngine.resolveTimeZone(friscoTx)
        val nowMs = epochForLocal("America/Chicago", 2026, Calendar.DECEMBER, 23, 15, 0)
        val snap = LunarAstronomyEngine.computeCompleteSnapshot(friscoTx, nowMs, use24HourTime = false)
        val sunriseIso = LunarAstronomyEngine.formatIsoLocalDateTime(snap.solar.sunriseMillis!!, tz)
        val sunsetIso = LunarAstronomyEngine.formatIsoLocalDateTime(snap.solar.sunsetMillis!!, tz)

        // Home Bento tile reads WeatherFormatter.formatIsoClock; MoonDetail/SunriseCard read LunarAstronomyEngine.formatTime
        assertEquals(
            LunarAstronomyEngine.formatTime(snap.solar.sunriseMillis, tz, false),
            WeatherFormatter.formatIsoClock(sunriseIso, false)
        )
        assertEquals(
            LunarAstronomyEngine.formatTime(snap.solar.sunsetMillis, tz, false),
            WeatherFormatter.formatIsoClock(sunsetIso, false)
        )
        assertEquals(
            LunarAstronomyEngine.formatTime(snap.solar.sunriseMillis, tz, true),
            WeatherFormatter.formatIsoClock(sunriseIso, true)
        )
        assertEquals(
            LunarAstronomyEngine.formatTime(snap.solar.sunsetMillis, tz, true),
            WeatherFormatter.formatIsoClock(sunsetIso, true)
        )
    }

    @Test
    fun upcomingPhases_daysFromNowUpdatesDynamicallyWithin6HourBucket() {
        val t1 = epochForLocal("UTC", 2026, Calendar.DECEMBER, 23, 0, 10)
        val t2 = epochForLocal("UTC", 2026, Calendar.DECEMBER, 23, 5, 10) // same 6h bucket, 5h later
        val s1 = LunarAstronomyEngine.computeCompleteSnapshot(friscoTx, t1)
        val s2 = LunarAstronomyEngine.computeCompleteSnapshot(friscoTx, t2)
        val deltaDays = s1.nextFullMoon.daysFromNow - s2.nextFullMoon.daysFromNow
        assertTrue(
            "daysFromNow should advance by ~5/24 (~0.208d) inside cached bucket, got $deltaDays",
            abs(deltaDays - (5.0 / 24.0)) < 0.01
        )
    }

    @Test
    fun insightEngine_respectsWindUnit_noContradiction_activeRain() {
        val rainyCurrent = CurrentWeather(
            observationTimeIso = "2026-12-23T14:00",
            temperatureC = 18.0,
            feelsLikeC = 17.0,
            humidityPct = 92,
            dewPointC = 16.5,
            windSpeedKmh = 28.0,
            windGustsKmh = 48.0,
            windDirectionDeg = 180,
            pressureHpa = 1004.0,
            visibilityKm = 4.0,
            uvIndex = 1.0,
            cloudCoverPct = 100,
            precipitationMm = 3.2,
            weatherCode = 65,
            isDay = true,
            sunriseIso = "2026-12-23T07:24",
            sunsetIso = "2026-12-23T17:25",
            todayHighC = 20.0,
            todayLowC = 11.0,
            timezone = "America/Chicago",
            utcOffsetSeconds = -21600
        )
        val hourly = listOf(
            HourlyForecastPoint("2026-12-23T14:00", 18.0, 17.0, 95, 3.2, 65, 28.0, 180, 1.0, true, 100, 4.0, 16.5),
            HourlyForecastPoint("2026-12-23T15:00", 17.0, 16.0, 80, 1.2, 61, 35.0, 180, 0.5, true, 95, 6.0, 15.5)
        )
        val daily = listOf(
            DailyForecastPoint("2026-12-23", 65, 20.0, 11.0, 95, 14.0, 2.0, 48.0, "2026-12-23T07:24", "2026-12-23T17:25", 36000.0, "Heavy rain")
        )
        val aqi = AirQualityData(
            usAqi = 125,
            europeanAqi = null, // must remain null, never faked
            pm25 = 42.0,
            pm10 = 60.0,
            ozone = null,
            nitrogenDioxide = null,
            sulphurDioxide = null,
            carbonMonoxide = null,
            category = "Unhealthy for Sensitive",
            healthRecommendation = "Limit prolonged outdoor exertion."
        )
        assertNull(aqi.europeanAqi)

        val insightsMph = InsightEngine.generateInsights(
            current = rainyCurrent,
            hourly = hourly,
            daily = daily,
            airQuality = aqi,
            tempUnit = TempUnit.FAHRENHEIT,
            windUnit = WindUnit.MPH,
            use24Hour = false
        )
        assertTrue(insightsMph.any { it.category == InsightCategory.RAIN && it.title.contains("currently active") })
        assertFalse("Should never recommend outdoor activity during active heavy rain", insightsMph.any { it.id == "insight_outdoor" })
        val windInsightMph = insightsMph.first { it.category == InsightCategory.WIND }
        assertTrue("Wind insight must use mph when WindUnit.MPH is selected: ${windInsightMph.detail}", windInsightMph.detail.contains("mph"))
        assertFalse("Wind insight must not hardcode km/h when MPH selected", windInsightMph.detail.contains("km/h"))

        // SkyMood during active rain must be RAINY, never clear or partly cloudy
        assertEquals(SkyMood.RAINY, WeatherFormatter.determineSkyMood(rainyCurrent))

        // Switch to °C and km/h
        val insightsKmh = InsightEngine.generateInsights(
            current = rainyCurrent,
            hourly = hourly,
            daily = daily,
            airQuality = aqi,
            tempUnit = TempUnit.CELSIUS,
            windUnit = WindUnit.KMH,
            use24Hour = true
        )
        val windInsightKmh = insightsKmh.first { it.category == InsightCategory.WIND }
        assertTrue("Wind insight must use km/h when WindUnit.KMH is selected", windInsightKmh.detail.contains("km/h"))
    }

    @Test
    fun radarFreshness_honestLiveVsCachedVsStaleVsEmpty() {
        val nowMs = 1_766_500_000_000L
        val nowSec = nowMs / 1000L
        val frame = RadarFrame(timeEpoch = nowSec - 300, path = "/v2/radar/123", isForecast = false)

        val live = RadarTimeline("https://tilecache.rainviewer.com", listOf(frame), nowSec - 120, nowMs, isFromCache = false)
        assertTrue(live.isFreshLive(nowMs))

        val cached = live.copy(isFromCache = true)
        assertFalse(cached.isFreshLive(nowMs))

        val stale = live.copy(generatedEpoch = nowSec - 3600) // 1 hour old
        assertFalse(stale.isFreshLive(nowMs))

        val empty = live.copy(frames = emptyList())
        assertFalse(empty.isFreshLive(nowMs))
    }

    @Test
    fun temperatureAndWindFormatting_unitSwitching() {
        assertEquals("32°F", WeatherFormatter.formatTemp(0.0, TempUnit.FAHRENHEIT, true))
        assertEquals("0°C", WeatherFormatter.formatTemp(0.0, TempUnit.CELSIUS, true))
        assertEquals("212°F", WeatherFormatter.formatTemp(100.0, TempUnit.FAHRENHEIT, true))
        assertEquals("100°C", WeatherFormatter.formatTemp(100.0, TempUnit.CELSIUS, true))
        assertEquals("62 mph", WeatherFormatter.formatWind(100.0, WindUnit.MPH))
        assertEquals("100 km/h", WeatherFormatter.formatWind(100.0, WindUnit.KMH))
    }
}

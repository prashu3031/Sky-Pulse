package com.example.weather.astronomy

import com.example.weather.model.CityLocation
import com.example.weather.model.HourlyForecastPoint
import com.example.weather.model.WeatherBundle
import com.example.weather.model.WeatherCondition
import com.example.weather.model.WeatherFormatter
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

enum class MoonPhaseType(val label: String, val shortLabel: String) {
    NEW_MOON("New Moon", "New"),
    WAXING_CRESCENT("Waxing Crescent", "Wax Cres"),
    FIRST_QUARTER("First Quarter", "1st Qtr"),
    WAXING_GIBBOUS("Waxing Gibbous", "Wax Gib"),
    FULL_MOON("Full Moon", "Full"),
    WANING_GIBBOUS("Waning Gibbous", "Wan Gib"),
    LAST_QUARTER("Last Quarter", "Last Qtr"),
    WANING_CRESCENT("Waning Crescent", "Wan Cres");

    val isMajorMilestone: Boolean
        get() = this == NEW_MOON || this == FIRST_QUARTER || this == FULL_MOON || this == LAST_QUARTER
}

enum class LunarEclipseType(val label: String) {
    TOTAL("Total Lunar Eclipse"),
    PARTIAL("Partial Lunar Eclipse"),
    PENUMBRAL("Penumbral Lunar Eclipse")
}

enum class HorizonVisibilityStatus(val label: String) {
    NORMAL("Normal Rise & Set"),
    ALWAYS_ABOVE("Always Above Horizon"),
    ALWAYS_BELOW("Always Below Horizon")
}

data class MoonInstantData(
    val epochMillis: Long,
    val phaseType: MoonPhaseType,
    val phaseAngleDeg: Double,       // 0 = New, 90 = First Qtr, 180 = Full, 270 = Last Qtr
    val illuminationFraction: Double,// 0.0..1.0
    val lunarAgeDays: Double,        // 0.0..29.53 days since preceding New Moon
    val distanceKm: Double,          // ~356,500..406,700 km
    val altitudeDeg: Double,         // Topocentric altitude above horizon
    val azimuthDeg: Double,          // 0=N, 90=E, 180=S, 270=W
    val compassDirection: String,
    val isAboveHorizon: Boolean,
    val isWaxing: Boolean,
    val parallacticAngleDeg: Double = 0.0
) {
    val illuminationPct: Int get() = (illuminationFraction * 100.0).roundToInt().coerceIn(0, 100)
    val distanceMiles: Double get() = distanceKm * 0.621371
    val isSupermoonDistance: Boolean get() = distanceKm <= 362_000.0
}

data class MoonTimelineSample(
    val epochMillis: Long,
    val hourOfDay: Double,
    val altitudeDeg: Double,
    val azimuthDeg: Double,
    val compassDirection: String
)

data class MoonDayEvents(
    val dateMillisStartOfDay: Long,
    val moonriseMillis: Long?,
    val moonsetMillis: Long?,
    val transitMillis: Long?,
    val peakAltitudeDeg: Double,
    val horizonStatus: HorizonVisibilityStatus,
    val samples: List<MoonTimelineSample>
)

data class LunarPhaseMilestone(
    val phaseType: MoonPhaseType,
    val epochMillis: Long,
    val daysFromNow: Double,
    val distanceKm: Double,
    val isSupermoon: Boolean
)

data class LunarEclipseEvent(
    val type: LunarEclipseType,
    val peakEpochMillis: Long,
    val eclipticLatitudeDeg: Double,
    val distanceKm: Double
)

data class SolarAstronomyData(
    val sunriseMillis: Long?,
    val sunsetMillis: Long?,
    val solarNoonMillis: Long?,
    val daylightMinutes: Int,
    val morningBlueHourStart: Long?,
    val morningBlueHourEnd: Long?,
    val morningGoldenHourStart: Long?,
    val morningGoldenHourEnd: Long?,
    val eveningGoldenHourStart: Long?,
    val eveningGoldenHourEnd: Long?,
    val eveningBlueHourStart: Long?,
    val eveningBlueHourEnd: Long?,
    val polarState: HorizonVisibilityStatus
)

data class SunInstantData(
    val epochMillis: Long,
    val altitudeDeg: Double,
    val azimuthDeg: Double,
    val compassDirection: String,
    val isDaytime: Boolean,
    val isGoldenHour: Boolean,
    val isBlueHour: Boolean
)

data class SolarTrajectorySample(
    val hourOfDay: Double,
    val altitudeDeg: Double
)

data class LunarCalendarDay(
    val year: Int,
    val monthZeroBased: Int,
    val dayOfMonth: Int,
    val middayEpochMillis: Long,
    val phaseType: MoonPhaseType,
    val phaseAngleDeg: Double,
    val illuminationPct: Int,
    val lunarAgeDays: Double,
    val distanceKm: Double,
    val majorPhaseLabel: MoonPhaseType?, // Non-null only on exact calendar date of New/1st/Full/Last Quarter
    val isSupermoon: Boolean,
    val isToday: Boolean
)

enum class MoonViewingRating(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Good"),
    FAIR("Fair"),
    POOR("Poor"),
    BELOW_HORIZON("Not Visible")
}

data class MoonVisibilityForecast(
    val rating: MoonViewingRating,
    val headline: String,
    val detail: String,
    val bestWindowText: String?,
    val averageCloudCoverPct: Int,
    val peakMoonAltitudeDeg: Double,
    val illuminationPct: Int,
    val usedLiveWeather: Boolean
)

data class CompleteMoonSnapshot(
    val location: CityLocation,
    val timeZone: TimeZone,
    val instant: MoonInstantData,
    val dayEvents: MoonDayEvents,
    val solar: SolarAstronomyData,
    val nextFullMoon: LunarPhaseMilestone,
    val nextNewMoon: LunarPhaseMilestone,
    val nextFirstQuarter: LunarPhaseMilestone,
    val nextLastQuarter: LunarPhaseMilestone,
    val upcomingSupermoons: List<LunarPhaseMilestone>,
    val upcomingEclipses: List<LunarEclipseEvent>,
    val visibilityForecast: MoonVisibilityForecast
)

/**
 * Pure-Kotlin high-precision astronomical ephemeris engine implementing Jean Meeus's
 * "Astronomical Algorithms" (2nd Ed.) and truncated ELP-2000 lunar series.
 *
 * Computes exact location- and timezone-specific lunar phases, illumination, age, distance,
 * topocentric altitude/azimuth, moonrise/moonset, solar twilight (golden & blue hours),
 * supermoons, and lunar eclipses with zero hardcoded dates or mock values.
 */
object LunarAstronomyEngine {

    private const val SYNODIC_MONTH_DAYS = 29.530588853
    private const val EARTH_RADIUS_KM = 6378.14
    private const val MS_PER_DAY = 86_400_000.0
    private const val J2000_JD = 2451545.0
    private const val DEG2RAD = PI / 180.0
    private const val RAD2DEG = 180.0 / PI

    private val calendarCache = ConcurrentHashMap<String, List<LunarCalendarDay>>()
    private val eventsCache = ConcurrentHashMap<String, UpcomingEventsBundle>()

    private data class UpcomingEventsBundle(
        val computedDayBucket: Long,
        val nextFull: LunarPhaseMilestone,
        val nextNew: LunarPhaseMilestone,
        val nextFirstQ: LunarPhaseMilestone,
        val nextLastQ: LunarPhaseMilestone,
        val supermoons: List<LunarPhaseMilestone>,
        val eclipses: List<LunarEclipseEvent>
    )

    private data class EquatorialCoords(
        val raDeg: Double,
        val decDeg: Double,
        val distanceKm: Double,
        val eclipticLonDeg: Double,
        val eclipticLatDeg: Double
    )

    // ================= PUBLIC HIGH-LEVEL API =================

    fun resolveTimeZone(location: CityLocation, utcOffsetSeconds: Int? = null): TimeZone {
        val tzId = location.timezone
        if (tzId.isNotBlank() && !tzId.equals("auto", ignoreCase = true)) {
            val tz = TimeZone.getTimeZone(tzId)
            if (tz.id.equals(tzId, ignoreCase = true) || tzId == "UTC" || tzId == "GMT") {
                return tz
            }
        }
        if (utcOffsetSeconds != null) {
            val sign = if (utcOffsetSeconds >= 0) "+" else "-"
            val absSec = abs(utcOffsetSeconds)
            val hrs = absSec / 3600
            val mins = (absSec % 3600) / 60
            return TimeZone.getTimeZone(String.format(Locale.US, "GMT%s%02d:%02d", sign, hrs, mins))
        }
        // Approximate longitude-based offset if timezone ID is unknown
        val approxHrs = (location.longitude / 15.0).roundToInt().coerceIn(-12, 14)
        val sign = if (approxHrs >= 0) "+" else "-"
        return TimeZone.getTimeZone(String.format(Locale.US, "GMT%s%02d:00", sign, abs(approxHrs)))
    }

    fun computeCompleteSnapshot(
        location: CityLocation,
        epochMillis: Long = System.currentTimeMillis(),
        weatherBundle: WeatherBundle? = null,
        use24HourTime: Boolean = false
    ): CompleteMoonSnapshot {
        val tz = resolveTimeZone(location, weatherBundle?.current?.utcOffsetSeconds)
        val instant = computeMoonInstant(epochMillis, location.latitude, location.longitude)
        val dayEvents = computeMoonDayEvents(epochMillis, location.latitude, location.longitude, tz)
        val solar = computeSolarAstronomy(epochMillis, location.latitude, location.longitude, tz)
        val upcoming = getOrComputeUpcomingEvents(epochMillis)
        val visibility = computeMoonVisibilityForecast(
            location = location,
            timeZone = tz,
            referenceMillis = epochMillis,
            dayEvents = dayEvents,
            solar = solar,
            instant = instant,
            hourlyWeather = weatherBundle?.hourly.orEmpty(),
            use24HourTime = use24HourTime
        )

        return CompleteMoonSnapshot(
            location = location,
            timeZone = tz,
            instant = instant,
            dayEvents = dayEvents,
            solar = solar,
            nextFullMoon = upcoming.nextFull,
            nextNewMoon = upcoming.nextNew,
            nextFirstQuarter = upcoming.nextFirstQ,
            nextLastQuarter = upcoming.nextLastQ,
            upcomingSupermoons = upcoming.supermoons,
            upcomingEclipses = upcoming.eclipses,
            visibilityForecast = visibility
        )
    }

    fun computeMoonInstant(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double
    ): MoonInstantData {
        val jd = toJulianDay(epochMillis)
        val sun = sunPosition(jd)
        val moon = moonPosition(jd)

        // True Sun-Moon ecliptic elongation 0..360 (0=New, 90=1st Qtr, 180=Full, 270=Last Qtr)
        val elongationDeg = wrap360(moon.eclipticLonDeg - sun.eclipticLonDeg)

        // Geocentric angular separation psi between Sun & Moon (Meeus Ch. 48)
        val sunRa = sun.raDeg * DEG2RAD
        val sunDec = sun.decDeg * DEG2RAD
        val moonRa = moon.raDeg * DEG2RAD
        val moonDec = moon.decDeg * DEG2RAD
        val cosPsi = (sin(sunDec) * sin(moonDec) + cos(sunDec) * cos(moonDec) * cos(moonRa - sunRa))
            .coerceIn(-1.0, 1.0)
        val psi = acos(cosPsi)

        // Phase angle i with finite Sun distance (~149,597,870 km)
        val rSunKm = sun.distanceKm
        val phaseAngleRad = atan2(rSunKm * sin(psi), moon.distanceKm - rSunKm * cos(psi))
        val illumination = ((1.0 + cos(phaseAngleRad)) / 2.0).coerceIn(0.0, 1.0)

        // Exact lunar age in days since preceding New Moon
        val prevNewJd = findPreviousPhaseJd(jd, targetElongationDeg = 0.0)
        val lunarAgeDays = (jd - prevNewJd).coerceIn(0.0, SYNODIC_MONTH_DAYS)

        val (altDeg, azDeg) = equatorialToTopocentricHorizontal(
            jd = jd,
            raDeg = moon.raDeg,
            decDeg = moon.decDeg,
            distanceKm = moon.distanceKm,
            latDeg = latDeg,
            lonDeg = lonDeg,
            applyParallax = true
        )

        // Parallactic angle q: visual tilt of the Moon's North pole / bright limb relative to local zenith
        val lst = wrap360(greenwichSiderealTimeDeg(jd) + lonDeg)
        val haRad = wrap360(lst - moon.raDeg) * DEG2RAD
        val latRad = latDeg * DEG2RAD
        val decRad = moon.decDeg * DEG2RAD
        val parallacticRad = atan2(
            sin(haRad),
            tan(latRad) * cos(decRad) - sin(decRad) * cos(haRad)
        )
        val parallacticDeg = parallacticRad * RAD2DEG

        val moonParallaxDeg = asin((EARTH_RADIUS_KM / moon.distanceKm).coerceIn(-1.0, 1.0)) * RAD2DEG
        val moonSemiDiamDeg = 0.2725 * moonParallaxDeg
        val phaseType = classifyMoonPhase(elongationDeg)

        return MoonInstantData(
            epochMillis = epochMillis,
            phaseType = phaseType,
            phaseAngleDeg = elongationDeg,
            illuminationFraction = illumination,
            lunarAgeDays = lunarAgeDays,
            distanceKm = moon.distanceKm,
            altitudeDeg = altDeg,
            azimuthDeg = azDeg,
            compassDirection = WeatherFormatter.compassDirection(azDeg.roundToInt()),
            // Apparent topocentric altitude already includes refraction; upper limb crosses 0° at -semiDiameter
            isAboveHorizon = altDeg >= -moonSemiDiamDeg,
            isWaxing = elongationDeg < 180.0,
            parallacticAngleDeg = parallacticDeg
        )
    }

    fun computeMoonDayEvents(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        timeZone: TimeZone
    ): MoonDayEvents {
        val startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMs = startCal.timeInMillis
        val nextDayCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val dayEndMs = nextDayCal.timeInMillis

        // Sample every 20 minutes across the exact local civil day (DST-safe: 23h, 24h, or 25h)
        val stepMinutes = 20
        val stepMs = stepMinutes * 60_000L
        val totalMinutes = ((dayEndMs - dayStartMs) / 60_000L).toInt().coerceAtLeast(60)
        val stepCount = (totalMinutes + stepMinutes - 1) / stepMinutes

        var riseMillis: Long? = null
        var setMillis: Long? = null
        var maxAlt = -90.0
        var minAlt = 90.0
        var transitMillis: Long? = null
        val timelineSamples = ArrayList<MoonTimelineSample>(27)

        var prevMs = dayStartMs
        var prevDisplay = moonHorizontalAt(prevMs, latDeg, lonDeg, applyRefraction = true)
        var prevGeo = moonUpperLimbMarginDeg(prevMs, latDeg, lonDeg)
        maxAlt = prevDisplay.first
        minAlt = prevDisplay.first
        transitMillis = prevMs

        timelineSamples.add(
            MoonTimelineSample(
                epochMillis = prevMs,
                hourOfDay = 0.0,
                altitudeDeg = prevDisplay.first,
                azimuthDeg = prevDisplay.second,
                compassDirection = WeatherFormatter.compassDirection(prevDisplay.second.roundToInt())
            )
        )

        for (i in 1..stepCount) {
            val curMs = (dayStartMs + i * stepMs).coerceAtMost(dayEndMs)
            val curDisplay = moonHorizontalAt(curMs, latDeg, lonDeg, applyRefraction = true)
            val curGeo = moonUpperLimbMarginDeg(curMs, latDeg, lonDeg)
            val curAlt = curDisplay.first

            if (curAlt > maxAlt) {
                maxAlt = curAlt
                transitMillis = curMs
            }
            if (curAlt < minAlt) {
                minAlt = curAlt
            }

            if (riseMillis == null && prevGeo < 0.0 && curGeo >= 0.0) {
                riseMillis = refineMoonHorizonCrossing(prevMs, curMs, latDeg, lonDeg)
            }
            if (setMillis == null && prevGeo >= 0.0 && curGeo < 0.0) {
                setMillis = refineMoonHorizonCrossing(prevMs, curMs, latDeg, lonDeg)
            }

            // Store hourly samples (every 3rd 20-min step or final point) for smooth timeline rendering
            if (i % 3 == 0 || curMs == dayEndMs) {
                val hoursSinceStart = (curMs - dayStartMs) / 3_600_000.0
                timelineSamples.add(
                    MoonTimelineSample(
                        epochMillis = curMs,
                        hourOfDay = hoursSinceStart,
                        altitudeDeg = curAlt,
                        azimuthDeg = curDisplay.second,
                        compassDirection = WeatherFormatter.compassDirection(curDisplay.second.roundToInt())
                    )
                )
            }

            prevMs = curMs
            prevDisplay = curDisplay
            prevGeo = curGeo
        }

        val status = when {
            riseMillis == null && setMillis == null && minAlt >= -0.26 -> HorizonVisibilityStatus.ALWAYS_ABOVE
            riseMillis == null && setMillis == null && maxAlt < -0.26 -> HorizonVisibilityStatus.ALWAYS_BELOW
            else -> HorizonVisibilityStatus.NORMAL
        }

        return MoonDayEvents(
            dateMillisStartOfDay = dayStartMs,
            moonriseMillis = riseMillis,
            moonsetMillis = setMillis,
            transitMillis = transitMillis,
            peakAltitudeDeg = maxAlt,
            horizonStatus = status,
            samples = timelineSamples
        )
    }

    fun computeSolarAstronomy(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        timeZone: TimeZone
    ): SolarAstronomyData {
        val startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMs = startCal.timeInMillis
        val nextDayCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val dayEndMs = nextDayCal.timeInMillis

        val stepMinutes = 15
        val stepMs = stepMinutes * 60_000L
        val totalMinutes = ((dayEndMs - dayStartMs) / 60_000L).toInt().coerceAtLeast(60)
        val stepCount = (totalMinutes + stepMinutes - 1) / stepMinutes

        // Geometric (unrefracted) altitude thresholds matching NOAA / USNO / Open-Meteo exactly
        val horizonSun = -0.833 // 0.567° atmospheric refraction + 0.266° solar semi-diameter
        val blueLow = -6.0
        val goldenLow = -4.0
        val goldenHigh = 6.0

        var sunrise: Long? = null
        var sunset: Long? = null
        var mBlueStart: Long? = null
        var mBlueEnd: Long? = null
        var mGoldEnd: Long? = null
        var eGoldStart: Long? = null
        var eGoldEnd: Long? = null
        var eBlueEnd: Long? = null
        var maxAlt = -90.0
        var minAlt = 90.0
        var solarNoon: Long? = null

        var prevMs = dayStartMs
        var prevAlt = sunAltitudeAt(prevMs, latDeg, lonDeg, applyRefraction = false)
        maxAlt = prevAlt
        minAlt = prevAlt
        solarNoon = prevMs

        for (i in 1..stepCount) {
            val curMs = (dayStartMs + i * stepMs).coerceAtMost(dayEndMs)
            val curAlt = sunAltitudeAt(curMs, latDeg, lonDeg, applyRefraction = false)

            if (curAlt > maxAlt) {
                maxAlt = curAlt
                solarNoon = curMs
            }
            if (curAlt < minAlt) minAlt = curAlt

            // Rising crossings (unrefracted geometric altitude)
            if (mBlueStart == null && prevAlt < blueLow && curAlt >= blueLow) {
                mBlueStart = refineSunHorizonCrossing(prevMs, curMs, blueLow, latDeg, lonDeg)
            }
            if (mBlueEnd == null && prevAlt < goldenLow && curAlt >= goldenLow) {
                mBlueEnd = refineSunHorizonCrossing(prevMs, curMs, goldenLow, latDeg, lonDeg)
            }
            if (sunrise == null && prevAlt < horizonSun && curAlt >= horizonSun) {
                sunrise = refineSunHorizonCrossing(prevMs, curMs, horizonSun, latDeg, lonDeg)
            }
            if (mGoldEnd == null && prevAlt < goldenHigh && curAlt >= goldenHigh) {
                mGoldEnd = refineSunHorizonCrossing(prevMs, curMs, goldenHigh, latDeg, lonDeg)
            }

            // Setting crossings (unrefracted geometric altitude)
            if (eGoldStart == null && prevAlt >= goldenHigh && curAlt < goldenHigh) {
                eGoldStart = refineSunHorizonCrossing(prevMs, curMs, goldenHigh, latDeg, lonDeg)
            }
            if (sunset == null && prevAlt >= horizonSun && curAlt < horizonSun) {
                sunset = refineSunHorizonCrossing(prevMs, curMs, horizonSun, latDeg, lonDeg)
            }
            if (eGoldEnd == null && prevAlt >= goldenLow && curAlt < goldenLow) {
                eGoldEnd = refineSunHorizonCrossing(prevMs, curMs, goldenLow, latDeg, lonDeg)
            }
            if (eBlueEnd == null && prevAlt >= blueLow && curAlt < blueLow) {
                eBlueEnd = refineSunHorizonCrossing(prevMs, curMs, blueLow, latDeg, lonDeg)
            }

            prevMs = curMs
            prevAlt = curAlt
        }

        val polarState = when {
            sunrise == null && sunset == null && minAlt >= horizonSun -> HorizonVisibilityStatus.ALWAYS_ABOVE
            sunrise == null && sunset == null && maxAlt < horizonSun -> HorizonVisibilityStatus.ALWAYS_BELOW
            else -> HorizonVisibilityStatus.NORMAL
        }

        val daylightMinutes = when {
            sunrise != null && sunset != null && sunset > sunrise -> ((sunset - sunrise) / 60_000L).toInt()
            polarState == HorizonVisibilityStatus.ALWAYS_ABOVE -> 24 * 60
            polarState == HorizonVisibilityStatus.ALWAYS_BELOW -> 0
            else -> 12 * 60
        }

        return SolarAstronomyData(
            sunriseMillis = sunrise,
            sunsetMillis = sunset,
            solarNoonMillis = solarNoon,
            daylightMinutes = daylightMinutes,
            morningBlueHourStart = mBlueStart,
            morningBlueHourEnd = mBlueEnd,
            morningGoldenHourStart = mBlueEnd,
            morningGoldenHourEnd = mGoldEnd,
            eveningGoldenHourStart = eGoldStart,
            eveningGoldenHourEnd = eGoldEnd,
            eveningBlueHourStart = eGoldEnd,
            eveningBlueHourEnd = eBlueEnd,
            polarState = polarState
        )
    }

    fun computeSunInstant(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double
    ): SunInstantData {
        val jd = toJulianDay(epochMillis)
        val sun = sunPosition(jd)
        val (geoAltDeg, azDeg) = equatorialToTopocentricHorizontal(
            jd = jd,
            raDeg = sun.raDeg,
            decDeg = sun.decDeg,
            distanceKm = sun.distanceKm,
            latDeg = latDeg,
            lonDeg = lonDeg,
            applyParallax = false,
            applyRefraction = false
        )
        return SunInstantData(
            epochMillis = epochMillis,
            altitudeDeg = geoAltDeg,
            azimuthDeg = azDeg,
            compassDirection = WeatherFormatter.compassDirection(azDeg.roundToInt()),
            isDaytime = geoAltDeg >= -0.833,
            isGoldenHour = geoAltDeg in -4.0..6.0,
            isBlueHour = geoAltDeg in -6.0..-4.0
        )
    }

    fun computeSolarDayTrajectory(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        timeZone: TimeZone
    ): List<SolarTrajectorySample> {
        val startCal = Calendar.getInstance(timeZone).apply {
            timeInMillis = epochMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMs = startCal.timeInMillis
        val nextDayCal = (startCal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val dayEndMs = nextDayCal.timeInMillis
        val totalHalfHours = ((dayEndMs - dayStartMs) / (30 * 60_000L)).toInt().coerceAtLeast(2)
        return (0..totalHalfHours).map { halfHr ->
            val ms = (dayStartMs + halfHr * 30 * 60_000L).coerceAtMost(dayEndMs)
            SolarTrajectorySample(
                hourOfDay = (ms - dayStartMs) / 3_600_000.0,
                altitudeDeg = sunAltitudeAt(ms, latDeg, lonDeg, applyRefraction = false)
            )
        }
    }

    fun computeMonthlyLunarCalendar(
        year: Int,
        monthZeroBased: Int,
        location: CityLocation,
        timeZone: TimeZone
    ): List<LunarCalendarDay> {
        val nowCal = Calendar.getInstance(timeZone)
        val todayY = nowCal.get(Calendar.YEAR)
        val todayM = nowCal.get(Calendar.MONTH)
        val todayD = nowCal.get(Calendar.DAY_OF_MONTH)

        val key = "${year}_${monthZeroBased}_${timeZone.id}_${todayY}_${todayM}_${todayD}"
        calendarCache[key]?.let { return it }

        val cal = Calendar.getInstance(timeZone).apply {
            clear()
            set(year, monthZeroBased, 1, 0, 0, 0)
        }
        val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val monthStartMs = cal.timeInMillis
        val nextMonthCal = (cal.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        val monthEndMs = nextMonthCal.timeInMillis

        // Find exact major lunar phase events inside this month (mapped to local calendar day)
        val majorByDay = mutableMapOf<Int, Pair<MoonPhaseType, Boolean>>()
        val targets = listOf(
            0.0 to MoonPhaseType.NEW_MOON,
            90.0 to MoonPhaseType.FIRST_QUARTER,
            180.0 to MoonPhaseType.FULL_MOON,
            270.0 to MoonPhaseType.LAST_QUARTER
        )
        for ((targetDeg, type) in targets) {
            var searchJd = toJulianDay(monthStartMs - 2L * MS_PER_DAY.toLong())
            val endJd = toJulianDay(monthEndMs + 2L * MS_PER_DAY.toLong())
            while (searchJd < endJd) {
                val exactJd = findNextPhaseJd(searchJd, targetDeg)
                val exactMs = fromJulianDay(exactJd)
                if (exactMs in monthStartMs until monthEndMs) {
                    val c = Calendar.getInstance(timeZone).apply { timeInMillis = exactMs }
                    val dayNum = c.get(Calendar.DAY_OF_MONTH)
                    val isSuper = type == MoonPhaseType.FULL_MOON && moonPosition(exactJd).distanceKm <= 362_000.0
                    majorByDay[dayNum] = type to isSuper
                }
                searchJd = exactJd + 26.0
            }
        }

        val days = (1..daysInMonth).map { dayNum ->
            val middayCal = Calendar.getInstance(timeZone).apply {
                clear()
                set(year, monthZeroBased, dayNum, 12, 0, 0)
            }
            val middayMs = middayCal.timeInMillis
            val inst = computeMoonInstant(middayMs, location.latitude, location.longitude)
            val major = majorByDay[dayNum]
            LunarCalendarDay(
                year = year,
                monthZeroBased = monthZeroBased,
                dayOfMonth = dayNum,
                middayEpochMillis = middayMs,
                phaseType = major?.first ?: inst.phaseType,
                phaseAngleDeg = inst.phaseAngleDeg,
                illuminationPct = inst.illuminationPct,
                lunarAgeDays = inst.lunarAgeDays,
                distanceKm = inst.distanceKm,
                majorPhaseLabel = major?.first,
                isSupermoon = major?.second == true,
                isToday = (year == todayY && monthZeroBased == todayM && dayNum == todayD)
            )
        }

        if (calendarCache.size > 36) calendarCache.clear()
        calendarCache[key] = days
        return days
    }

    /**
     * Combines calculated astronomical Moon visibility (when Moon is above horizon at night + illumination)
     * with live Open-Meteo hourly cloud cover, weather conditions, and atmospheric visibility.
     */
    fun computeMoonVisibilityForecast(
        location: CityLocation,
        timeZone: TimeZone,
        referenceMillis: Long,
        dayEvents: MoonDayEvents,
        solar: SolarAstronomyData,
        instant: MoonInstantData,
        hourlyWeather: List<HourlyForecastPoint>,
        use24HourTime: Boolean
    ): MoonVisibilityForecast {
        val illumPct = instant.illuminationPct

        // Build tonight's viewing window: from sunset (or 6 PM) through next morning sunrise (or 6 AM)
        val cal = Calendar.getInstance(timeZone).apply {
            timeInMillis = referenceMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val dayStartMs = cal.timeInMillis
        val nextDayCal = (cal.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) }
        val nextDayStartMs = nextDayCal.timeInMillis
        val nextDaySolar = computeSolarAstronomy(nextDayStartMs, location.latitude, location.longitude, timeZone)
        val nightStartMs = solar.sunsetMillis ?: (dayStartMs + 18 * 3_600_000L)
        val nightEndMs = nextDaySolar.sunriseMillis ?: (nextDayStartMs + 6 * 3_600_000L)

        // Map hourly Open-Meteo entries by local ISO hour key "yyyy-MM-dd'T'HH"
        val hourlyByKey = hourlyWeather.associateBy { it.timeIso.take(13) }
        val keyFmt = SimpleDateFormat("yyyy-MM-dd'T'HH", Locale.US).apply { this.timeZone = timeZone }

        data class ViewingSlot(
            val startMs: Long,
            val endMs: Long,
            val moonAlt: Double,
            val cloudPct: Int,
            val visKm: Double,
            val condition: WeatherCondition?,
            val score: Double
        )

        val slots = mutableListOf<ViewingSlot>()
        var matchedWeatherSlots = 0
        var peakNightAlt = -90.0

        var cursor = nightStartMs
        val slotStepMs = 30 * 60_000L // 30-min granularity
        while (cursor < nightEndMs) {
            val mid = cursor + slotStepMs / 2
            val (alt, _) = moonHorizontalAt(mid, location.latitude, location.longitude)
            if (alt > peakNightAlt) peakNightAlt = alt
            if (alt > 3.0) {
                val pt = hourlyByKey[keyFmt.format(Date(mid))]
                val cloudPct = pt?.cloudCoverPct ?: 28
                val visKm = pt?.visibilityKm ?: 16.0
                val cond = pt?.condition
                if (pt != null) matchedWeatherSlots++

                val precipPenalty = when (cond) {
                    WeatherCondition.THUNDERSTORM, WeatherCondition.HEAVY_RAIN, WeatherCondition.HEAVY_SNOW -> 45.0
                    WeatherCondition.RAIN, WeatherCondition.SHOWERS, WeatherCondition.SNOW, WeatherCondition.FREEZING_RAIN -> 32.0
                    WeatherCondition.DRIZZLE, WeatherCondition.FOG -> 22.0
                    else -> 0.0
                }
                val visBonus = (visKm / 16.0).coerceIn(0.25, 1.0) * 15.0
                val altBonus = (alt / 45.0).coerceIn(0.15, 1.0) * 20.0
                val clearSkyScore = (100.0 - cloudPct) * 0.65
                val slotScore = (clearSkyScore + visBonus + altBonus - precipPenalty).coerceIn(0.0, 100.0)

                slots.add(
                    ViewingSlot(
                        startMs = cursor,
                        endMs = cursor + slotStepMs,
                        moonAlt = alt,
                        cloudPct = cloudPct,
                        visKm = visKm,
                        condition = cond,
                        score = slotScore
                    )
                )
            }
            cursor += slotStepMs
        }

        if (illumPct <= 2) {
            return MoonVisibilityForecast(
                rating = MoonViewingRating.BELOW_HORIZON,
                headline = "New Moon phase — too dark to observe tonight.",
                detail = "At $illumPct% illumination, the Moon sits close to the Sun. Ideal dark skies for stargazing instead.",
                bestWindowText = null,
                averageCloudCoverPct = slots.map { it.cloudPct }.average().takeIf { !it.isNaN() }?.roundToInt() ?: 0,
                peakMoonAltitudeDeg = peakNightAlt.coerceAtLeast(0.0),
                illuminationPct = illumPct,
                usedLiveWeather = matchedWeatherSlots > 0
            )
        }

        if (slots.isEmpty()) {
            return MoonVisibilityForecast(
                rating = MoonViewingRating.BELOW_HORIZON,
                headline = "The Moon stays below the horizon during tonight's dark hours.",
                detail = "Check the Moonrise & Moonset timeline below to see when the Moon is visible in daytime or tomorrow night.",
                bestWindowText = null,
                averageCloudCoverPct = 0,
                peakMoonAltitudeDeg = peakNightAlt.coerceAtLeast(0.0),
                illuminationPct = illumPct,
                usedLiveWeather = matchedWeatherSlots > 0
            )
        }

        // Find the best contiguous viewing window (up to 3 hours) with highest average score
        val windowLen = slots.size.coerceAtMost(6) // 6 x 30m = 3 hours max window
        var bestStartIdx = 0
        var bestEndIdx = (windowLen - 1).coerceAtLeast(0)
        var bestAvgScore = -1.0

        val minWin = slots.size.coerceAtMost(3) // prefer at least 1.5h window if available
        for (len in minWin..windowLen) {
            for (s in 0..(slots.size - len)) {
                val slice = slots.subList(s, s + len)
                val avg = slice.map { it.score }.average()
                if (avg > bestAvgScore) {
                    bestAvgScore = avg
                    bestStartIdx = s
                    bestEndIdx = s + len - 1
                }
            }
        }

        val bestSlice = slots.subList(bestStartIdx, bestEndIdx + 1)
        val avgClouds = bestSlice.map { it.cloudPct }.average().roundToInt().coerceIn(0, 100)
        val bestWindowStr = "${formatTime(bestSlice.first().startMs, timeZone, use24HourTime)} – ${formatTime(bestSlice.last().endMs, timeZone, use24HourTime)}"
        val hasPrecip = bestSlice.any {
            it.condition in setOf(
                WeatherCondition.RAIN, WeatherCondition.HEAVY_RAIN, WeatherCondition.SHOWERS,
                WeatherCondition.THUNDERSTORM, WeatherCondition.SNOW, WeatherCondition.HEAVY_SNOW
            )
        }

        val rating = when {
            !hasPrecip && bestAvgScore >= 76.0 && avgClouds <= 25 -> MoonViewingRating.EXCELLENT
            !hasPrecip && bestAvgScore >= 56.0 && avgClouds <= 55 -> MoonViewingRating.GOOD
            bestAvgScore >= 36.0 && avgClouds <= 80 -> MoonViewingRating.FAIR
            else -> MoonViewingRating.POOR
        }

        val headline = when (rating) {
            MoonViewingRating.EXCELLENT -> "Excellent conditions for viewing the Moon tonight."
            MoonViewingRating.GOOD -> "Good moon-viewing conditions with mostly clear breaks."
            MoonViewingRating.FAIR -> "The Moon will be visible, but clouds may obstruct the view."
            MoonViewingRating.POOR -> if (hasPrecip) {
                "Cloudy and wet conditions will likely obscure the Moon tonight."
            } else {
                "Heavy cloud cover will limit Moon visibility tonight."
            }
            MoonViewingRating.BELOW_HORIZON -> "The Moon is below the horizon tonight."
        }

        val detail = "Best moon-viewing window: $bestWindowStr • Avg cloud cover $avgClouds% • Peak altitude ${peakNightAlt.roundToInt()}°."

        return MoonVisibilityForecast(
            rating = rating,
            headline = headline,
            detail = detail,
            bestWindowText = bestWindowStr,
            averageCloudCoverPct = avgClouds,
            peakMoonAltitudeDeg = peakNightAlt.coerceAtLeast(0.0),
            illuminationPct = illumPct,
            usedLiveWeather = matchedWeatherSlots > 0
        )
    }

    // ================= UPCOMING PHASES, SUPERMOONS & ECLIPSES =================

    private fun getOrComputeUpcomingEvents(epochMillis: Long): UpcomingEventsBundle {
        val dayBucket = epochMillis / (6 * 3_600_000L) // cache heavy phase searches per 6-hour bucket
        val cacheKey = "global_$dayBucket"
        val jdNow = toJulianDay(epochMillis)
        eventsCache[cacheKey]?.let { cached ->
            // Recompute daysFromNow dynamically against the exact requested epochMillis
            fun refreshDays(m: LunarPhaseMilestone): LunarPhaseMilestone =
                m.copy(daysFromNow = ((m.epochMillis - epochMillis) / MS_PER_DAY).coerceAtLeast(0.0))
            return cached.copy(
                nextFull = refreshDays(cached.nextFull),
                nextNew = refreshDays(cached.nextNew),
                nextFirstQ = refreshDays(cached.nextFirstQ),
                nextLastQ = refreshDays(cached.nextLastQ),
                supermoons = cached.supermoons.map(::refreshDays)
            )
        }
        val nextFullJd = findNextPhaseJd(jdNow, 180.0)
        val nextNewJd = findNextPhaseJd(jdNow, 0.0)
        val nextFirstQJd = findNextPhaseJd(jdNow, 90.0)
        val nextLastQJd = findNextPhaseJd(jdNow, 270.0)

        fun buildMilestone(type: MoonPhaseType, targetJd: Double): LunarPhaseMilestone {
            val dist = moonPosition(targetJd).distanceKm
            val ms = fromJulianDay(targetJd)
            return LunarPhaseMilestone(
                phaseType = type,
                epochMillis = ms,
                daysFromNow = (targetJd - jdNow).coerceAtLeast(0.0),
                distanceKm = dist,
                isSupermoon = type == MoonPhaseType.FULL_MOON && dist <= 362_000.0
            )
        }

        val nextFull = buildMilestone(MoonPhaseType.FULL_MOON, nextFullJd)
        val nextNew = buildMilestone(MoonPhaseType.NEW_MOON, nextNewJd)
        val nextFirstQ = buildMilestone(MoonPhaseType.FIRST_QUARTER, nextFirstQJd)
        val nextLastQ = buildMilestone(MoonPhaseType.LAST_QUARTER, nextLastQJd)

        // Scan next 14 lunations for Supermoons (Full Moon near perigee <= 362,000 km)
        val supermoons = mutableListOf<LunarPhaseMilestone>()
        var scanFullJd = nextFullJd
        for (i in 0 until 14) {
            val pos = moonPosition(scanFullJd)
            if (pos.distanceKm <= 362_000.0) {
                supermoons.add(
                    LunarPhaseMilestone(
                        phaseType = MoonPhaseType.FULL_MOON,
                        epochMillis = fromJulianDay(scanFullJd),
                        daysFromNow = (scanFullJd - jdNow).coerceAtLeast(0.0),
                        distanceKm = pos.distanceKm,
                        isSupermoon = true
                    )
                )
            }
            scanFullJd = findNextPhaseJd(scanFullJd + 25.0, 180.0)
        }

        // Scan next 36 Full Moons (~3 years) for Lunar Eclipses via Meeus ecliptic latitude check at opposition
        val eclipses = mutableListOf<LunarEclipseEvent>()
        var eclFullJd = nextFullJd
        for (i in 0 until 36) {
            val pos = moonPosition(eclFullJd)
            val absLat = abs(pos.eclipticLatDeg)
            val type = when {
                absLat <= 0.46 -> LunarEclipseType.TOTAL
                absLat <= 0.99 -> LunarEclipseType.PARTIAL
                absLat <= 1.53 -> LunarEclipseType.PENUMBRAL
                else -> null
            }
            if (type != null) {
                eclipses.add(
                    LunarEclipseEvent(
                        type = type,
                        peakEpochMillis = fromJulianDay(eclFullJd),
                        eclipticLatitudeDeg = pos.eclipticLatDeg,
                        distanceKm = pos.distanceKm
                    )
                )
                if (eclipses.size >= 4) break
            }
            eclFullJd = findNextPhaseJd(eclFullJd + 25.0, 180.0)
        }

        val bundle = UpcomingEventsBundle(
            computedDayBucket = dayBucket,
            nextFull = nextFull,
            nextNew = nextNew,
            nextFirstQ = nextFirstQ,
            nextLastQ = nextLastQ,
            supermoons = supermoons.take(4),
            eclipses = eclipses
        )
        if (eventsCache.size > 8) eventsCache.clear()
        eventsCache[cacheKey] = bundle
        return bundle
    }

    // ================= MEEUS CORE EPHEMERIS MATH =================

    fun toJulianDay(epochMillis: Long): Double = epochMillis / MS_PER_DAY + 2440587.5

    fun fromJulianDay(jd: Double): Long = ((jd - 2440587.5) * MS_PER_DAY).toLong()

    private fun wrap360(deg: Double): Double {
        var r = deg % 360.0
        if (r < 0.0) r += 360.0
        return r
    }

    private fun signedAngleDiff(angleDeg: Double, targetDeg: Double): Double {
        var d = wrap360(angleDeg - targetDeg)
        if (d > 180.0) d -= 360.0
        return d
    }

    private fun meanObliquityDeg(t: Double): Double {
        return 23.43929111 - 0.013004167 * t - 1.63889e-7 * t * t + 5.03611e-7 * t * t * t
    }

    private fun sunPosition(jd: Double): EquatorialCoords {
        val t = (jd - J2000_JD) / 36525.0
        val l0 = wrap360(280.46646 + 36000.76983 * t + 0.0003032 * t * t)
        val m = wrap360(357.52911 + 35999.05029 * t - 0.0001537 * t * t)
        val mRad = m * DEG2RAD

        val c = (1.914602 - 0.004817 * t - 0.000014 * t * t) * sin(mRad) +
            (0.019993 - 0.000101 * t) * sin(2.0 * mRad) +
            0.000289 * sin(3.0 * mRad)

        val trueLon = wrap360(l0 + c)
        val omega = (125.04 - 1934.136 * t) * DEG2RAD
        val apparentLon = wrap360(trueLon - 0.00569 - 0.00478 * sin(omega))

        val eps = (meanObliquityDeg(t) + 0.00256 * cos(omega)) * DEG2RAD
        val lam = apparentLon * DEG2RAD

        val ra = wrap360(atan2(cos(eps) * sin(lam), cos(lam)) * RAD2DEG)
        val dec = asin((sin(eps) * sin(lam)).coerceIn(-1.0, 1.0)) * RAD2DEG

        val e = 0.016708634 - 0.000042037 * t
        val nu = (m + c) * DEG2RAD
        val distAu = (1.000001018 * (1.0 - e * e)) / (1.0 + e * cos(nu))
        val distKm = distAu * 149_597_870.7

        return EquatorialCoords(ra, dec, distKm, apparentLon, 0.0)
    }

    /**
     * Meeus Ch. 47 Lunar Position (ELP-2000 main periodic terms).
     * Accuracy: ~0.01° in longitude/latitude and ~50 km in Earth–Moon distance.
     */
    private fun moonPosition(jd: Double): EquatorialCoords {
        val t = (jd - J2000_JD) / 36525.0
        val t2 = t * t
        val t3 = t2 * t
        val t4 = t3 * t

        // Mean longitude L', mean elongation D, Sun anomaly M, Moon anomaly M', argument of latitude F
        val lp = wrap360(218.3164477 + 481267.88123421 * t - 0.0015786 * t2 + t3 / 538841.0 - t4 / 65194000.0)
        val d = wrap360(297.8501921 + 445267.1114034 * t - 0.0018819 * t2 + t3 / 545868.0 - t4 / 113065000.0)
        val m = wrap360(357.5291092 + 35999.0502909 * t - 0.0001536 * t2 + t3 / 24490000.0)
        val mp = wrap360(134.9633964 + 477198.8675055 * t + 0.0087414 * t2 + t3 / 69699.0 - t4 / 14712000.0)
        val f = wrap360(93.2720950 + 483202.0175233 * t - 0.0036539 * t2 - t3 / 3526000.0 + t4 / 863310000.0)

        val e = 1.0 - 0.002516 * t - 0.0000074 * t2
        val e2 = e * e

        val dR = d * DEG2RAD
        val mR = m * DEG2RAD
        val mpR = mp * DEG2RAD
        val fR = f * DEG2RAD

        // Sum of main longitude periodic terms (in 0.000001 deg)
        val sumL =
            6288774.0 * sin(mpR) +
            1274027.0 * sin(2 * dR - mpR) +
            658314.0 * sin(2 * dR) +
            213618.0 * sin(2 * mpR) -
            185116.0 * e * sin(mR) -
            114332.0 * sin(2 * fR) +
            58793.0 * sin(2 * dR - 2 * mpR) +
            57066.0 * e * sin(2 * dR - mR - mpR) +
            53322.0 * sin(2 * dR + mpR) +
            45758.0 * e * sin(2 * dR - mR) -
            40923.0 * e * sin(mR - mpR) -
            34720.0 * sin(dR) -
            30383.0 * e * sin(mR + mpR) +
            15327.0 * sin(2 * dR - 2 * fR) -
            12528.0 * sin(mpR + 2 * fR) +
            10980.0 * sin(mpR - 2 * fR) +
            10675.0 * sin(4 * dR - mpR) +
            10034.0 * sin(3 * mpR) +
            8548.0 * sin(4 * dR - 2 * mpR) -
            7888.0 * e * sin(2 * dR + mR - mpR) -
            6766.0 * e * sin(2 * dR + mR) -
            5163.0 * sin(dR - mpR) +
            4987.0 * e * sin(dR + mR) +
            4036.0 * e * sin(2 * dR - mR + mpR)

        // Sum of main distance periodic terms (in 0.001 km)
        val sumR =
            -20905355.0 * cos(mpR) -
            3699111.0 * cos(2 * dR - mpR) -
            2955968.0 * cos(2 * dR) -
            569925.0 * cos(2 * mpR) +
            48888.0 * e * cos(mR) -
            3149.0 * cos(2 * fR) +
            246158.0 * cos(2 * dR - 2 * mpR) -
            152138.0 * e * cos(2 * dR - mR - mpR) -
            170733.0 * cos(2 * dR + mpR) -
            204586.0 * e * cos(2 * dR - mR) -
            129620.0 * e * cos(mR - mpR) +
            108743.0 * cos(dR) +
            104755.0 * e * cos(mR + mpR) +
            10321.0 * cos(2 * dR - 2 * fR) +
            79661.0 * cos(mpR - 2 * fR) -
            34782.0 * cos(4 * dR - mpR) -
            23210.0 * cos(3 * mpR) -
            21636.0 * cos(4 * dR - 2 * mpR) +
            24208.0 * e * cos(2 * dR + mR - mpR) +
            30824.0 * e * cos(2 * dR + mR) -
            8379.0 * cos(dR - mpR) -
            16675.0 * e * cos(dR + mR) -
            12831.0 * e * cos(2 * dR - mR + mpR) -
            10445.0 * cos(2 * dR + 2 * mpR) -
            11650.0 * cos(4 * dR) +
            14403.0 * cos(2 * dR - 3 * mpR) -
            7003.0 * e2 * cos(2 * mR - mpR)

        // Sum of main latitude periodic terms (in 0.000001 deg)
        val sumB =
            5128122.0 * sin(fR) +
            280602.0 * sin(mpR + fR) +
            277693.0 * sin(mpR - fR) +
            173237.0 * sin(2 * dR - fR) +
            55413.0 * sin(2 * dR - mpR + fR) +
            46271.0 * sin(2 * dR - mpR - fR) +
            32573.0 * sin(2 * dR + fR) +
            17198.0 * sin(2 * mpR + fR) +
            9266.0 * sin(2 * dR + mpR - fR) +
            8822.0 * sin(2 * mpR - fR) +
            8216.0 * e * sin(2 * dR - mR - fR) +
            4324.0 * sin(2 * dR - 2 * mpR - fR) +
            4200.0 * sin(2 * dR + mpR + fR) -
            3359.0 * e * sin(2 * dR + mR - fR)

        val lamDeg = wrap360(lp + sumL / 1_000_000.0)
        val betaDeg = sumB / 1_000_000.0
        val distKm = 385000.56 + sumR / 1000.0

        val eps = meanObliquityDeg(t) * DEG2RAD
        val lam = lamDeg * DEG2RAD
        val beta = betaDeg * DEG2RAD

        val ra = wrap360(atan2(sin(lam) * cos(eps) - tan(beta) * sin(eps), cos(lam)) * RAD2DEG)
        val dec = asin((sin(beta) * cos(eps) + cos(beta) * sin(eps) * sin(lam)).coerceIn(-1.0, 1.0)) * RAD2DEG

        return EquatorialCoords(ra, dec, distKm, lamDeg, betaDeg)
    }

    private fun greenwichSiderealTimeDeg(jd: Double): Double {
        val t = (jd - J2000_JD) / 36525.0
        return wrap360(
            280.46061837 +
                360.98564736629 * (jd - J2000_JD) +
                0.000387933 * t * t -
                t * t * t / 38710000.0
        )
    }

    private fun equatorialToTopocentricHorizontal(
        jd: Double,
        raDeg: Double,
        decDeg: Double,
        distanceKm: Double,
        latDeg: Double,
        lonDeg: Double,
        applyParallax: Boolean,
        applyRefraction: Boolean = true
    ): Pair<Double, Double> {
        val lst = wrap360(greenwichSiderealTimeDeg(jd) + lonDeg)
        val ha = wrap360(lst - raDeg) * DEG2RAD
        val lat = latDeg * DEG2RAD
        val dec = decDeg * DEG2RAD

        val sinAlt = (sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(ha)).coerceIn(-1.0, 1.0)
        var altRad = asin(sinAlt)

        if (applyParallax && distanceKm > EARTH_RADIUS_KM) {
            // Geocentric -> Topocentric horizontal parallax correction (~0.95° at horizon for the Moon!)
            val parallax = asin((EARTH_RADIUS_KM / distanceKm).coerceIn(-1.0, 1.0))
            altRad -= parallax * cos(altRad)
        }

        // Azimuth measured clockwise from North (0=N, 90=E, 180=S, 270=W)
        val yAz = -sin(ha)
        val xAz = tan(dec) * cos(lat) - sin(lat) * cos(ha)
        val azDeg = wrap360(atan2(yAz, xAz) * RAD2DEG)

        var altDeg = altRad * RAD2DEG
        // Atmospheric refraction near & above horizon (Saemundsson formula) — only when requested
        if (applyRefraction && altDeg > -1.0) {
            val rArcMin = 1.02 / tan((altDeg + 10.3 / (altDeg + 5.11)) * DEG2RAD)
            altDeg += (rArcMin / 60.0).coerceAtLeast(0.0)
        }
        return altDeg to azDeg
    }

    private fun moonHorizontalAt(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        applyRefraction: Boolean = true
    ): Pair<Double, Double> {
        val jd = toJulianDay(epochMillis)
        val moon = moonPosition(jd)
        return equatorialToTopocentricHorizontal(
            jd = jd,
            raDeg = moon.raDeg,
            decDeg = moon.decDeg,
            distanceKm = moon.distanceKm,
            latDeg = latDeg,
            lonDeg = lonDeg,
            applyParallax = true,
            applyRefraction = applyRefraction
        )
    }

    /**
     * Returns signed degrees between the Moon's apparent upper limb and the true horizon
     * using Meeus Ch. 15 standard refraction (0.5667°) + distance-dependent semi-diameter
     * without double-applying Saemundsson refraction. Zero = exact moonrise/moonset.
     */
    private fun moonUpperLimbMarginDeg(epochMillis: Long, latDeg: Double, lonDeg: Double): Double {
        val jd = toJulianDay(epochMillis)
        val moon = moonPosition(jd)
        val geoTopoAltDeg = equatorialToTopocentricHorizontal(
            jd = jd,
            raDeg = moon.raDeg,
            decDeg = moon.decDeg,
            distanceKm = moon.distanceKm,
            latDeg = latDeg,
            lonDeg = lonDeg,
            applyParallax = true,
            applyRefraction = false
        ).first
        val parallaxDeg = asin((EARTH_RADIUS_KM / moon.distanceKm).coerceIn(-1.0, 1.0)) * RAD2DEG
        val thresholdDeg = -(0.5667 + 0.2725 * parallaxDeg)
        return geoTopoAltDeg - thresholdDeg
    }

    private fun sunAltitudeAt(
        epochMillis: Long,
        latDeg: Double,
        lonDeg: Double,
        applyRefraction: Boolean = true
    ): Double {
        val jd = toJulianDay(epochMillis)
        val sun = sunPosition(jd)
        return equatorialToTopocentricHorizontal(
            jd = jd,
            raDeg = sun.raDeg,
            decDeg = sun.decDeg,
            distanceKm = sun.distanceKm,
            latDeg = latDeg,
            lonDeg = lonDeg,
            applyParallax = false,
            applyRefraction = applyRefraction
        ).first
    }

    private fun refineMoonHorizonCrossing(
        t1: Long,
        t2: Long,
        latDeg: Double,
        lonDeg: Double
    ): Long {
        var lo = t1
        var hi = t2
        val rising = moonUpperLimbMarginDeg(lo, latDeg, lonDeg) < 0.0
        repeat(9) { // 20 min / 2^9 < 3 seconds precision!
            val mid = (lo + hi) / 2L
            val margin = moonUpperLimbMarginDeg(mid, latDeg, lonDeg)
            if (rising) {
                if (margin < 0.0) lo = mid else hi = mid
            } else {
                if (margin >= 0.0) lo = mid else hi = mid
            }
        }
        return (lo + hi) / 2L
    }

    private fun refineSunHorizonCrossing(
        t1: Long,
        t2: Long,
        thresholdDeg: Double,
        latDeg: Double,
        lonDeg: Double
    ): Long {
        var lo = t1
        var hi = t2
        val rising = sunAltitudeAt(lo, latDeg, lonDeg, applyRefraction = false) < thresholdDeg
        repeat(9) { // 15 min / 2^9 < 2 seconds precision!
            val mid = (lo + hi) / 2L
            val midAlt = sunAltitudeAt(mid, latDeg, lonDeg, applyRefraction = false)
            if (rising) {
                if (midAlt < thresholdDeg) lo = mid else hi = mid
            } else {
                if (midAlt >= thresholdDeg) lo = mid else hi = mid
            }
        }
        return (lo + hi) / 2L
    }

    private fun elongationAt(jd: Double): Double {
        val s = sunPosition(jd)
        val m = moonPosition(jd)
        return wrap360(m.eclipticLonDeg - s.eclipticLonDeg)
    }

    private fun findNextPhaseJd(startJd: Double, targetElongationDeg: Double): Double {
        val curElong = elongationAt(startJd)
        var deltaDeg = wrap360(targetElongationDeg - curElong)
        if (deltaDeg < 0.05) deltaDeg += 360.0
        var jd = startJd + (deltaDeg / 360.0) * SYNODIC_MONTH_DAYS
        // Newton-like fixed-slope iteration (average elongation speed ~ 12.190749 deg/day)
        repeat(6) {
            val err = signedAngleDiff(elongationAt(jd), targetElongationDeg)
            if (abs(err) < 0.0005) return jd
            jd -= err / 12.190749
        }
        return jd
    }

    private fun findPreviousPhaseJd(startJd: Double, targetElongationDeg: Double): Double {
        val curElong = elongationAt(startJd)
        val deltaDeg = wrap360(curElong - targetElongationDeg)
        var jd = startJd - (deltaDeg / 360.0) * SYNODIC_MONTH_DAYS
        repeat(6) {
            val err = signedAngleDiff(elongationAt(jd), targetElongationDeg)
            if (abs(err) < 0.0005) return jd
            jd -= err / 12.190749
        }
        if (jd > startJd) jd -= SYNODIC_MONTH_DAYS
        return jd
    }

    fun classifyMoonPhase(elongationDeg: Double): MoonPhaseType {
        val e = wrap360(elongationDeg)
        return when {
            e < 11.25 || e >= 348.75 -> MoonPhaseType.NEW_MOON
            e < 78.75 -> MoonPhaseType.WAXING_CRESCENT
            e < 101.25 -> MoonPhaseType.FIRST_QUARTER
            e < 168.75 -> MoonPhaseType.WAXING_GIBBOUS
            e < 191.25 -> MoonPhaseType.FULL_MOON
            e < 258.75 -> MoonPhaseType.WANING_GIBBOUS
            e < 281.25 -> MoonPhaseType.LAST_QUARTER
            else -> MoonPhaseType.WANING_CRESCENT
        }
    }

    // ================= FORMATTING HELPERS =================

    fun formatTime(epochMillis: Long?, timeZone: TimeZone, use24Hour: Boolean, fallback: String = "None"): String {
        if (epochMillis == null) return fallback
        val pattern = if (use24Hour) "HH:mm" else "h:mm a"
        val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatDateShort(epochMillis: Long, timeZone: TimeZone): String {
        val fmt = SimpleDateFormat("MMM d", Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatDateTimeMedium(epochMillis: Long, timeZone: TimeZone, use24Hour: Boolean): String {
        val pattern = if (use24Hour) "EEE, MMM d • HH:mm" else "EEE, MMM d • h:mm a"
        val fmt = SimpleDateFormat(pattern, Locale.getDefault()).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatDaysCountdown(days: Double): String {
        val rounded = days.roundToInt()
        return when {
            days < 0.4 -> "Today"
            rounded == 1 -> "1 day away"
            else -> "$rounded days away"
        }
    }

    fun formatIsoLocalDateTime(epochMillis: Long, timeZone: TimeZone): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US).apply { this.timeZone = timeZone }
        return fmt.format(Date(epochMillis))
    }

    fun formatDurationMinutes(totalMinutes: Int): String {
        val h = totalMinutes / 60
        val m = totalMinutes % 60
        return "${h}h ${m}m"
    }
}

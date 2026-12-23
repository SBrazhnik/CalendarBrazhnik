package app.calstats.health

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.PermissionController
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.request.AggregateGroupByPeriodRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import app.calstats.work.HealthSnapshot
import app.calstats.work.Workout
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.ZoneId

/**
 * Health Connect — системное хранилище данных о здоровье Android.
 * Samsung Health пишет туда шаги, сон, пульс, вес и тренировки (Samsung Health → Настройки → Health Connect).
 */
object HealthLink {
    const val PROVIDER = "com.google.android.apps.healthdata"
    const val HISTORY_PERMISSION = "android.permission.health.READ_HEALTH_DATA_HISTORY"

    enum class Status { AVAILABLE, NEEDS_UPDATE, UNAVAILABLE }

    val permissions: Set<String> = setOf(
        HealthPermission.getReadPermission(StepsRecord::class),
        HealthPermission.getReadPermission(SleepSessionRecord::class),
        HealthPermission.getReadPermission(HeartRateRecord::class),
        HealthPermission.getReadPermission(RestingHeartRateRecord::class),
        HealthPermission.getReadPermission(WeightRecord::class),
        HealthPermission.getReadPermission(ExerciseSessionRecord::class),
        HealthPermission.getReadPermission(ActiveCaloriesBurnedRecord::class),
        HISTORY_PERMISSION,
    )

    fun status(ctx: Context): Status = when (HealthConnectClient.getSdkStatus(ctx, PROVIDER)) {
        HealthConnectClient.SDK_AVAILABLE -> Status.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> Status.NEEDS_UPDATE
        else -> Status.UNAVAILABLE
    }

    fun permissionContract() = PermissionController.createRequestPermissionResultContract()

    suspend fun granted(ctx: Context): Set<String> =
        if (status(ctx) != Status.AVAILABLE) emptySet()
        else runCatching { HealthConnectClient.getOrCreate(ctx).permissionController.getGrantedPermissions() }.getOrDefault(emptySet())

    /** Установить/обновить Health Connect (на Android 13 и ниже это отдельное приложение). */
    fun installIntent(): Intent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$PROVIDER&url=healthconnect%3A%2F%2Fonboarding"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun settingsIntent(): Intent = Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    /** Читает все страницы: по умолчанию Health Connect отдаёт максимум 1000 записей за раз. */
    private suspend fun <T : Record> readAll(
        client: HealthConnectClient,
        recordType: kotlin.reflect.KClass<T>,
        timeRangeFilter: TimeRangeFilter,
        pageSize: Int = 1000,
    ): List<T> {
        val out = ArrayList<T>()
        var token: String? = null
        var pages = 0
        do {
            val resp = client.readRecords(
                ReadRecordsRequest(recordType = recordType, timeRangeFilter = timeRangeFilter, pageSize = pageSize, pageToken = token),
            )
            out += resp.records
            token = resp.pageToken
            pages++
        } while (token != null && pages < 50)
        return out
    }

    /** Данные за последние [days] дней (включая сегодня). Каждый блок читается отдельно — нет разрешения, нет и блока. */
    suspend fun load(ctx: Context, days: Int = 14): HealthSnapshot {
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = granted(ctx)
        val historyGranted = HISTORY_PERMISSION in granted
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val first = today.minusDays(days - 1L)
        val dayList = (0 until days).map { first.plusDays(it.toLong()) }
        val startLdt = first.atStartOfDay()
        val endLdt = today.plusDays(1).atStartOfDay()

        fun has(r: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) =
            HealthPermission.getReadPermission(r) in granted

        val steps = LongArray(days)
        val active = DoubleArray(days)
        if (has(StepsRecord::class)) runCatching {
            client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(StepsRecord.COUNT_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startLdt, endLdt),
                    timeRangeSlicer = Period.ofDays(1),
                ),
            ).forEach { g ->
                val i = (g.startTime.toLocalDate().toEpochDay() - first.toEpochDay()).toInt()
                if (i in 0 until days) steps[i] = g.result[StepsRecord.COUNT_TOTAL] ?: 0
            }
        }
        if (has(ActiveCaloriesBurnedRecord::class)) runCatching {
            client.aggregateGroupByPeriod(
                AggregateGroupByPeriodRequest(
                    metrics = setOf(ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL),
                    timeRangeFilter = TimeRangeFilter.between(startLdt, endLdt),
                    timeRangeSlicer = Period.ofDays(1),
                ),
            ).forEach { g ->
                val i = (g.startTime.toLocalDate().toEpochDay() - first.toEpochDay()).toInt()
                if (i in 0 until days) active[i] = g.result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories ?: 0.0
            }
        }

        // Сон относим к дню пробуждения.
        val sleep = LongArray(days)
        if (has(SleepSessionRecord::class)) runCatching {
            // Без READ_HEALTH_DATA_HISTORY Health Connect не отдаёт записи старше 30 дней
            // и может отклонить весь запрос. Для свежего сна читаем доступный период.
            val from = if (historyGranted) first.minusDays(1).atStartOfDay(zone).toInstant()
            else today.minusDays(29).atStartOfDay(zone).toInstant()
            readAll(client, SleepSessionRecord::class, TimeRangeFilter.between(from, Instant.now())).forEach { s ->
                val wake = s.endTime.atZone(zone).toLocalDate()
                val i = (wake.toEpochDay() - first.toEpochDay()).toInt()
                val awake = s.stages.filter { it.stage == SleepSessionRecord.STAGE_TYPE_AWAKE || it.stage == SleepSessionRecord.STAGE_TYPE_OUT_OF_BED }
                    .sumOf { Duration.between(it.startTime, it.endTime).toMinutes() }
                if (i in 0 until days) sleep[i] += (Duration.between(s.startTime, s.endTime).toMinutes() - awake).coerceAtLeast(0)
            }
        }

        var resting: Int? = null
        if (has(RestingHeartRateRecord::class)) runCatching {
            resting = readAll(
                client, RestingHeartRateRecord::class,
                TimeRangeFilter.between(today.minusDays(7).atStartOfDay(zone).toInstant(), Instant.now()),
            ).maxByOrNull { it.time }?.beatsPerMinute?.toInt()
        }
        var avg: Int? = null
        if (has(HeartRateRecord::class)) runCatching {
            avg = client.aggregate(
                AggregateRequest(
                    metrics = setOf(HeartRateRecord.BPM_AVG),
                    timeRangeFilter = TimeRangeFilter.between(today.atStartOfDay(zone).toInstant(), Instant.now()),
                ),
            )[HeartRateRecord.BPM_AVG]?.toInt()
        }
        var weight: Double? = null
        if (has(WeightRecord::class)) runCatching {
            weight = readAll(
                client, WeightRecord::class,
                TimeRangeFilter.between(today.minusDays(60).atStartOfDay(zone).toInstant(), Instant.now()),
            ).maxByOrNull { it.time }?.weight?.inKilograms
        }
        val workouts = ArrayList<Workout>()
        if (has(ExerciseSessionRecord::class)) runCatching {
            readAll(
                client, ExerciseSessionRecord::class,
                TimeRangeFilter.between(first.atStartOfDay(zone).toInstant(), Instant.now()),
            ).sortedByDescending { it.startTime }.forEach { e ->
                workouts += Workout(
                    e.title?.takeIf { it.isNotBlank() } ?: exerciseName(e.exerciseType),
                    e.startTime.atZone(zone).toLocalDate(),
                    Duration.between(e.startTime, e.endTime).toMinutes(),
                )
            }
        }
        return HealthSnapshot(
            days = dayList, steps = steps.toList(), activeKcal = active.toList(), sleepMin = sleep.toList(),
            restingHr = resting, avgHr = avg, weightKg = weight, workouts = workouts, loadedAt = System.currentTimeMillis(),
        )
    }

    private fun exerciseName(t: Int): String = when (t) {
        ExerciseSessionRecord.EXERCISE_TYPE_WALKING -> "Ходьба"
        ExerciseSessionRecord.EXERCISE_TYPE_RUNNING, ExerciseSessionRecord.EXERCISE_TYPE_RUNNING_TREADMILL -> "Бег"
        ExerciseSessionRecord.EXERCISE_TYPE_BIKING, ExerciseSessionRecord.EXERCISE_TYPE_BIKING_STATIONARY -> "Велосипед"
        ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_POOL, ExerciseSessionRecord.EXERCISE_TYPE_SWIMMING_OPEN_WATER -> "Плавание"
        ExerciseSessionRecord.EXERCISE_TYPE_HIKING -> "Поход"
        ExerciseSessionRecord.EXERCISE_TYPE_YOGA -> "Йога"
        ExerciseSessionRecord.EXERCISE_TYPE_PILATES -> "Пилатес"
        ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING, ExerciseSessionRecord.EXERCISE_TYPE_WEIGHTLIFTING -> "Силовая"
        ExerciseSessionRecord.EXERCISE_TYPE_HIGH_INTENSITY_INTERVAL_TRAINING -> "Интервальная"
        ExerciseSessionRecord.EXERCISE_TYPE_ELLIPTICAL -> "Эллипс"
        ExerciseSessionRecord.EXERCISE_TYPE_ROWING_MACHINE -> "Гребля"
        ExerciseSessionRecord.EXERCISE_TYPE_DANCING -> "Танцы"
        ExerciseSessionRecord.EXERCISE_TYPE_SKIING -> "Лыжи"
        ExerciseSessionRecord.EXERCISE_TYPE_TENNIS -> "Теннис"
        ExerciseSessionRecord.EXERCISE_TYPE_SOCCER -> "Футбол"
        ExerciseSessionRecord.EXERCISE_TYPE_STRETCHING -> "Растяжка"
        else -> "Тренировка"
    }

    /** Приложение-источник данных в Health Connect (Samsung Health, Google Fit, Garmin Connect…). */
    data class Source(val packageName: String, val label: String, val kinds: List<String>)

    data class Diagnostics(
        val title: String,
        val permissionGranted: Boolean,
        val lastAt: Instant? = null,
        val source: String? = null,
        val packageName: String? = null,
        val device: String? = null,
    )

    /** Последняя запись по каждому типу — для диагностики Health Connect. */
    suspend fun diagnostics(ctx: Context): List<Diagnostics> {
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = granted(ctx)
        val from = Instant.now().minusSeconds(365L * 24 * 3600)
        val to = Instant.now()
        suspend fun <T : Record> latest(
            k: kotlin.reflect.KClass<T>,
            title: String,
            timeOf: (T) -> Instant,
        ): Diagnostics {
            if (HealthPermission.getReadPermission(k) !in granted) return Diagnostics(title, false)
            val rec = runCatching {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = k,
                        timeRangeFilter = TimeRangeFilter.between(from, to),
                        ascendingOrder = false,
                        pageSize = 1,
                    ),
                ).records.firstOrNull()
            }.getOrNull() ?: return Diagnostics(title, true)
            val pkg = rec.metadata.dataOrigin.packageName
            val device = rec.metadata.device?.let { d ->
                listOfNotNull(
                    d.manufacturer?.takeIf { it.isNotBlank() },
                    d.model?.takeIf { it.isNotBlank() },
                ).joinToString(" ").ifBlank { null }
            }
            return Diagnostics(title, true, timeOf(rec), sourceLabel(ctx, pkg), pkg, device)
        }
        return listOf(
            latest(StepsRecord::class, "Шаги") { it.endTime },
            latest(SleepSessionRecord::class, "Сон") { it.endTime },
            latest(HeartRateRecord::class, "Пульс") { it.endTime },
            latest(RestingHeartRateRecord::class, "Пульс в покое") { it.time },
            latest(WeightRecord::class, "Вес") { it.time },
            latest(ExerciseSessionRecord::class, "Тренировки") { it.endTime },
            latest(ActiveCaloriesBurnedRecord::class, "Активные калории") { it.endTime },
        )
    }

    /** Откуда пришли данные за последние дни: читаем метаданные записей Health Connect. */
    suspend fun sources(ctx: Context, days: Int = 14): List<Source> {
        val client = HealthConnectClient.getOrCreate(ctx)
        val granted = granted(ctx)
        val from = LocalDate.now().minusDays(days - 1L).atStartOfDay()
        val to = LocalDate.now().plusDays(1).atStartOfDay()
        val filter = TimeRangeFilter.between(from, to)
        val map = LinkedHashMap<String, LinkedHashSet<String>>()
        suspend fun scan(kind: String, k: kotlin.reflect.KClass<out androidx.health.connect.client.records.Record>) {
            if (HealthPermission.getReadPermission(k) !in granted) return
            runCatching {
                var token: String? = null
                var pages = 0
                do {
                    val resp = client.readRecords(
                        ReadRecordsRequest(recordType = k, timeRangeFilter = filter, pageSize = 1000, pageToken = token),
                    )
                    resp.records.forEach { r -> map.getOrPut(r.metadata.dataOrigin.packageName) { LinkedHashSet() } += kind }
                    token = resp.pageToken
                    pages++
                } while (token != null && pages < 5)
            }
        }
        scan("Шаги", StepsRecord::class)
        scan("Сон", SleepSessionRecord::class)
        scan("Пульс", HeartRateRecord::class)
        scan("Вес", WeightRecord::class)
        scan("Тренировки", ExerciseSessionRecord::class)
        scan("Калории", ActiveCaloriesBurnedRecord::class)
        return map.map { (pkg, kinds) ->
            Source(pkg, sourceLabel(ctx, pkg), kinds.toList())
        }.sortedBy { it.label }
    }

    private fun sourceLabel(ctx: Context, pkg: String): String {
        val pm = ctx.packageManager
        return runCatching { pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString() }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: friendlySource(pkg)
    }

    fun friendlySource(pkg: String): String = when {
        pkg.startsWith("com.android.healthconnect.phone") || pkg == "android" -> "Health Connect · шаги телефона"
        pkg.contains("shealth") -> "Samsung Health"
        pkg.contains("fitness") -> "Google Fit"
        pkg.contains("connectmobile") || pkg.contains("garmin") -> "Garmin Connect"
        pkg.contains("healthconnect") || pkg.contains("healthdata") -> "Health Connect"
        pkg.contains("fitbit") -> "Fitbit"
        pkg.contains("strava") -> "Strava"
        pkg.contains("huawei") -> "Huawei Health"
        pkg.contains("xiaomi") || pkg.contains("wearable") -> "Mi Fitness"
        pkg.contains("zepp") || pkg.contains("huami") -> "Zepp"
        pkg.contains("whoop") -> "WHOOP"
        pkg.contains("oura") -> "Oura"
        else -> pkg
    }
}

package app.grindquest.phone

import android.content.Context
import android.util.Log
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.request.AggregateGroupByDurationRequest
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.grindquest.common.grind
import app.grindquest.core.Quest
import app.grindquest.core.RawSleep
import app.grindquest.core.SleepMath
import app.grindquest.core.SleepPart
import app.grindquest.core.Stage
import app.grindquest.core.StepsDay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Steps and sleep from Samsung Health, which hands them over through Health Connect. */
class Health(private val context: Context, private val quest: Quest) {
    enum class Link { Missing, NotAllowed, Allowed }

    data class Status(val link: Link, val readAt: Long? = null, val problem: Boolean = false)

    private val state = MutableStateFlow(Status(Link.NotAllowed))
    val status: StateFlow<Status> get() = state
    private val lock = Mutex()

    private val installed: Boolean
        get() = HealthConnectClient.getSdkStatus(context) == HealthConnectClient.SDK_AVAILABLE
    private val client by lazy { HealthConnectClient.getOrCreate(context) }

    /** What to ask for. Reading in the background is asked for only where the phone knows it. */
    fun wanted(): Set<String> = needed + listOfNotNull(
        HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND.takeIf {
            client.features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_IN_BACKGROUND) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        },
    )

    /** Reads the last week again: a night can arrive hours late, when the watch reaches the phone. */
    suspend fun refresh() = lock.withLock { read() }

    private suspend fun read() {
        if (!installed) {
            state.value = Status(Link.Missing)
            return
        }
        try {
            if (!client.permissionController.getGrantedPermissions().containsAll(needed)) {
                state.value = Status(Link.NotAllowed)
                return
            }
            val zone = ZoneId.systemDefault()
            val today = LocalDate.now(zone)
            readSteps(today, zone)
            readSleep(today, zone)
            state.value = Status(Link.Allowed, System.currentTimeMillis())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("grindquest", "Couldn't read Health Connect", e)
            state.value = state.value.copy(problem = true)
        }
    }

    private suspend fun readSteps(today: LocalDate, zone: ZoneId) {
        for (back in 0L..6L) {
            val day = today.minusDays(back)
            val start = day.atStartOfDay(zone).toInstant()
            val end = minOf(day.plusDays(1).atStartOfDay(zone).toInstant(), Instant.now())
            if (!end.isAfter(start)) continue
            val range = TimeRangeFilter.between(start, end)
            // Health Connect counts steps once when both the phone and the watch recorded them.
            val total = client.aggregate(AggregateRequest(setOf(StepsRecord.COUNT_TOTAL), range))[StepsRecord.COUNT_TOTAL] ?: continue
            val halfHours = if (back > 0) emptyList() else {
                val slots = MutableList(48) { 0 }
                val request = AggregateGroupByDurationRequest(setOf(StepsRecord.COUNT_TOTAL), range, Duration.ofMinutes(30))
                for (part in client.aggregateGroupByDuration(request)) {
                    val slot = (Duration.between(start, part.startTime).toMinutes() / 30).toInt()
                    if (slot in 0..47) slots[slot] = (part.result[StepsRecord.COUNT_TOTAL] ?: 0L).toInt()
                }
                slots
            }
            quest.setSteps(day, StepsDay(total.toInt(), halfHours))
        }
    }

    private suspend fun readSleep(today: LocalDate, zone: ZoneId) {
        val from = today.minusDays(7).atStartOfDay(zone).toInstant()
        val range = TimeRangeFilter.between(from, Instant.now())
        val sessions = client.readRecords(ReadRecordsRequest(SleepSessionRecord::class, range)).records.map { record ->
            RawSleep(
                source = record.metadata.dataOrigin.packageName,
                start = record.startTime.toEpochMilli(),
                end = record.endTime.toEpochMilli(),
                parts = record.stages.map { SleepPart(stage(it.stage), it.startTime.toEpochMilli(), it.endTime.toEpochMilli()) },
            )
        }
        sessions.groupBy { Instant.ofEpochMilli(it.end).atZone(zone).toLocalDate() }
            .filterKeys { it > today.minusDays(7) }
            .forEach { (day, list) -> SleepMath.night(list)?.let { quest.setNight(day, it) } }
    }

    private fun stage(type: Int) = when (type) {
        SleepSessionRecord.STAGE_TYPE_DEEP -> Stage.Deep
        SleepSessionRecord.STAGE_TYPE_REM -> Stage.Rem
        SleepSessionRecord.STAGE_TYPE_LIGHT -> Stage.Light
        SleepSessionRecord.STAGE_TYPE_AWAKE,
        SleepSessionRecord.STAGE_TYPE_AWAKE_IN_BED,
        SleepSessionRecord.STAGE_TYPE_OUT_OF_BED,
        -> Stage.Awake
        else -> Stage.Asleep
    }

    companion object {
        val needed = setOf(
            HealthPermission.getReadPermission(StepsRecord::class),
            HealthPermission.getReadPermission(SleepSessionRecord::class),
        )
    }
}

/** Keeps the numbers fresh while the app is closed, on phones that allow it. */
class HealthWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        (applicationContext.grind as PhoneApplication).health.refresh()
        return Result.success()
    }

    companion object {
        fun schedule(context: Context) {
            val work = PeriodicWorkRequestBuilder<HealthWorker>(30, TimeUnit.MINUTES).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork("health", ExistingPeriodicWorkPolicy.KEEP, work)
        }
    }
}

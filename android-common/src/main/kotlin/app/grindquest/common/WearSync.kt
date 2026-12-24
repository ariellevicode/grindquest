package app.grindquest.common

import android.content.Context
import android.net.Uri
import android.util.Log
import app.grindquest.core.GrindJson
import app.grindquest.core.Quest
import app.grindquest.core.Record
import app.grindquest.core.SyncPeer
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.PutDataRequest
import com.google.android.gms.wearable.Wearable
import com.google.android.gms.wearable.WearableListenerService
import kotlinx.serialization.builtins.ListSerializer
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * Phone and watch, straight to each other. Each device keeps one item in the system's shared store
 * with its recent records. The system delivers it when the other one is in reach, even hours later,
 * and since the newest record wins it never matters how often or in which order that happens.
 */
class WearSync(private val context: Context, private val quest: Quest) : SyncPeer {
    private val worker = Executors.newSingleThreadScheduledExecutor()
    private val waiting = AtomicBoolean()
    private val client by lazy { Wearable.getDataClient(context) }

    /** Catches up with everything that changed while this app wasn't running. */
    fun start() {
        worker.execute {
            quietly {
                val items = Tasks.await(client.dataItems, 20, TimeUnit.SECONDS)
                try {
                    items.filter { it.uri.path?.startsWith(PATH) == true }.mapNotNull { it.data }.forEach(::take)
                } finally {
                    items.release()
                }
            }
        }
        push(emptyList())
    }

    override fun push(records: List<Record>) {
        if (!waiting.compareAndSet(false, true)) return
        worker.schedule({
            waiting.set(false)
            quietly {
                val id = Tasks.await(Wearable.getNodeClient(context).localNode, 20, TimeUnit.SECONDS).id
                val request = PutDataRequest.create("$PATH/$id").setData(pack()).setUrgent()
                Tasks.await(client.putDataItem(request), 20, TimeUnit.SECONDS)
            }
        }, 250, TimeUnit.MILLISECONDS)
    }

    fun take(data: ByteArray) {
        val records = runCatching { unpack(data) }.onFailure { Log.w(TAG, "Unreadable data", it) }.getOrNull() ?: return
        quest.receive(records, this)
    }

    /** As many days as fit in one item. */
    private fun pack(): ByteArray {
        var days = 21L
        while (true) {
            val packed = pack(quest.recent(days))
            if (packed.size <= LIMIT || days == 0L) return packed
            days /= 2
        }
    }

    private fun quietly(work: () -> Unit) {
        // No watch, no Play services or out of reach: the data stays here and goes out next time.
        runCatching(work).onFailure { Log.i(TAG, "Not synced now: ${it.message}") }
    }

    companion object {
        const val PATH = "/grindquest/records"
        private const val LIMIT = 90_000
        private const val TAG = "grindquest"
        private val format = ListSerializer(Record.serializer())

        fun pack(records: List<Record>): ByteArray {
            val out = ByteArrayOutputStream()
            GZIPOutputStream(out).use { it.write(GrindJson.encodeToString(format, records).toByteArray()) }
            return out.toByteArray()
        }

        fun unpack(data: ByteArray): List<Record> =
            GrindJson.decodeFromString(format, GZIPInputStream(ByteArrayInputStream(data)).use { it.readBytes() }.decodeToString())
    }
}

class SyncService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        val sync = grind.sync
        for (event in events) {
            val uri: Uri = event.dataItem.uri
            if (event.type == DataEvent.TYPE_CHANGED && uri.path?.startsWith(WearSync.PATH) == true) {
                event.dataItem.data?.let(sync::take)
            }
        }
    }
}

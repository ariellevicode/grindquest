package app.grindquest.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/**
 * One stored fact. Everything the app knows is a record, and the newest one for a key wins, so two
 * devices that swap records in any order end up with the same data. A null [body] means deleted.
 */
@Serializable
data class Record(
    val key: String,
    val at: Long,
    val by: String,
    val body: JsonElement? = null,
) {
    fun beats(other: Record?): Boolean =
        other == null || at > other.at || (at == other.at && by > other.by)

    /** Things only this device cares about, such as when it last showed a reminder. */
    val localOnly: Boolean get() = key.startsWith(LOCAL)

    companion object {
        const val LOCAL = "local/"
    }
}

/** Unknown fields are ignored so an older app can read what a newer one wrote. */
val GrindJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
    explicitNulls = false
}

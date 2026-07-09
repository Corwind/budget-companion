package eu.budgetcompanion.app.data.backup

import eu.budgetcompanion.app.domain.backup.BackupCodec
import eu.budgetcompanion.app.domain.backup.BackupData
import eu.budgetcompanion.app.domain.backup.InvalidBackupException
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** JSON-backed [BackupCodec]. */
class DefaultBackupCodec : BackupCodec {

    private val json = Json { ignoreUnknownKeys = true }

    override fun encode(data: BackupData): ByteArray =
        json.encodeToString(BackupData.serializer(), data).toByteArray(Charsets.UTF_8)

    override fun decode(bytes: ByteArray): BackupData {
        try {
            return json.decodeFromString(BackupData.serializer(), bytes.toString(Charsets.UTF_8))
        } catch (e: SerializationException) {
            throw InvalidBackupException("Malformed backup JSON")
        } catch (e: IllegalArgumentException) {
            throw InvalidBackupException("Malformed backup JSON")
        }
    }
}

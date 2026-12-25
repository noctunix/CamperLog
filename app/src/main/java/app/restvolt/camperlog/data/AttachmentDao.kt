package app.restvolt.camperlog.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Room-Zugriff auf die Tabelle `attachments`. */
@Dao
interface AttachmentDao {

    @Query("SELECT * FROM attachments WHERE owner_type = :ownerType AND owner_id = :ownerId ORDER BY id ASC")
    fun observeForOwner(ownerType: String, ownerId: Long): Flow<List<AttachmentEntity>>

    @Query("SELECT * FROM attachments WHERE owner_type = :ownerType AND owner_id = :ownerId ORDER BY id ASC")
    suspend fun forOwner(ownerType: String, ownerId: Long): List<AttachmentEntity>

    @Query("SELECT * FROM attachments ORDER BY owner_type ASC, owner_id ASC, id ASC")
    suspend fun getAll(): List<AttachmentEntity>

    @Insert
    suspend fun insert(attachment: AttachmentEntity): Long

    /** Dateiname des Anhangs [id], für [app.restvolt.camperlog.domain.AttachmentRepository.setLocation]; `null`, wenn er nicht (mehr) existiert. */
    @Query("SELECT file_name FROM attachments WHERE id = :id")
    suspend fun getFileName(id: Long): String?

    /** Setzt die Koordinaten des Anhangs [id]; [sizeBytes] ist die neue Dateigröße, `null` lässt die gespeicherte unverändert. */
    @Query(
        "UPDATE attachments SET latitude = :latitude, longitude = :longitude, size_bytes = COALESCE(:sizeBytes, size_bytes), " +
            "updated_at = :updatedAtMillis WHERE id = :id",
    )
    suspend fun updateLocation(id: Long, latitude: Double, longitude: Double, sizeBytes: Long?, updatedAtMillis: Long)

    @Query("UPDATE attachments SET caption = :caption, updated_at = :updatedAtMillis WHERE id = :id")
    suspend fun updateCaption(id: Long, caption: String, updatedAtMillis: Long)

    @Query("DELETE FROM attachments WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM attachments WHERE owner_type = :ownerType AND owner_id = :ownerId")
    suspend fun deleteForOwner(ownerType: String, ownerId: Long)

    @Query("DELETE FROM attachments WHERE owner_type = :ownerType AND owner_id IN (:ownerIds)")
    suspend fun deleteForOwners(ownerType: String, ownerIds: List<Long>)

    /** Löscht alle Anhänge, für den vollständigen Ersatz beim Sicherungs-Import. */
    @Query("DELETE FROM attachments")
    suspend fun deleteAll()

    /** Übernimmt die änderbaren Felder einer neueren Fassung aus einer Sicherung in den Anhang [id]; [sizeBytes] `null` lässt die gespeicherte Größe unverändert. */
    @Query(
        "UPDATE attachments SET caption = :caption, latitude = :latitude, longitude = :longitude, " +
            "size_bytes = COALESCE(:sizeBytes, size_bytes), updated_at = :updatedAtMillis WHERE id = :id",
    )
    suspend fun updateFromBackup(id: Long, caption: String, latitude: Double?, longitude: Double?, sizeBytes: Long?, updatedAtMillis: Long)

    /** id, Änderungszeit und Koordinaten aller gespeicherten Anhänge nach UUID, für den Abgleich beim Import. */
    @Query("SELECT uuid, id, updated_at, latitude, longitude FROM attachments")
    suspend fun getVersions(): List<AttachmentVersionRow>

    @Query("SELECT file_name FROM attachments")
    suspend fun getAllFileNames(): List<String>
}

/** Stand eines gespeicherten Anhangs für den Import-Abgleich. */
data class AttachmentVersionRow(
    val uuid: String,
    val id: Long,
    @ColumnInfo(name = "updated_at") val updatedAtMillis: Long,
    val latitude: Double?,
    val longitude: Double?,
)

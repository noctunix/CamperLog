package app.restvolt.camperlog.ui

import app.restvolt.camperlog.backup.Backup
import app.restvolt.camperlog.backup.BackupImporter
import app.restvolt.camperlog.backup.ImportMode
import app.restvolt.camperlog.backup.ImportResult
import kotlinx.coroutines.CompletableDeferred

/**
 * Merkt sich Importaufrufe und meldet alle Touren als neu. Ein gesetztes [gate] hält den Import an,
 * bis es abgeschlossen wird; [failure] wird stattdessen geworfen. [importedAttachmentFileNames] ist
 * das, was der Import als übernommene Anhangsdateien meldet, [availableFiles] sammelt die je Aufruf
 * übergebenen verfügbaren Dateinamen.
 */
class FakeBackupImporter : BackupImporter {
    val calls = mutableListOf<Pair<Backup, ImportMode>>()
    val availableFiles = mutableListOf<Set<String>>()
    var gate: CompletableDeferred<Unit>? = null
    var failure: Exception? = null
    var importedAttachmentFileNames: Set<String> = emptySet()

    override suspend fun import(backup: Backup, mode: ImportMode, availableAttachmentFiles: Set<String>): ImportResult {
        calls += backup to mode
        availableFiles += availableAttachmentFiles
        gate?.await()
        failure?.let { throw it }
        return ImportResult(
            backup.tours.size,
            0,
            0,
            backup.rates.size,
            importedAttachmentFileNames = importedAttachmentFileNames,
        )
    }
}

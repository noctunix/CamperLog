package app.restvolt.camperlog.ui.data

import app.restvolt.camperlog.R
import app.restvolt.camperlog.backup.Backup
import app.restvolt.camperlog.backup.BackupAttachment
import app.restvolt.camperlog.backup.BackupError
import app.restvolt.camperlog.backup.BackupReadResult
import app.restvolt.camperlog.backup.BackupVehicle
import app.restvolt.camperlog.backup.BackupVehicleDocument
import app.restvolt.camperlog.backup.ImportMode
import app.restvolt.camperlog.backup.decodeBackup
import app.restvolt.camperlog.backup.encodeBackup
import app.restvolt.camperlog.backup.writeBackupZip
import app.restvolt.camperlog.data.BackupFolderWriter
import app.restvolt.camperlog.domain.Attachment
import app.restvolt.camperlog.domain.AttachmentOwnerType
import app.restvolt.camperlog.domain.DocumentKind
import app.restvolt.camperlog.domain.ExchangeRate
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.Money
import app.restvolt.camperlog.domain.Station
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.Tour
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.VehicleDocument
import app.restvolt.camperlog.share.CsvVocabulary
import app.restvolt.camperlog.ui.FakeAttachmentFileStore
import app.restvolt.camperlog.ui.FakeAttachmentRepository
import app.restvolt.camperlog.ui.FakeBackupImporter
import app.restvolt.camperlog.ui.FakeChecklistRepository
import app.restvolt.camperlog.ui.FakeTrackRepository
import app.restvolt.camperlog.ui.FakeChecklistTemplateRepository
import app.restvolt.camperlog.ui.FakeDiaryEntryRepository
import app.restvolt.camperlog.ui.FakeExchangeRateRepository
import app.restvolt.camperlog.ui.FakeHomeLocationRepository
import app.restvolt.camperlog.ui.FakeLoadPlanRepository
import app.restvolt.camperlog.ui.FakeLogRepository
import app.restvolt.camperlog.ui.FakeStationRepository
import app.restvolt.camperlog.ui.FakeTourRepository
import app.restvolt.camperlog.ui.FakeVehicleDocumentRepository
import app.restvolt.camperlog.ui.FakeVehicleRepository
import app.restvolt.camperlog.ui.defaultVehicle
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.util.Currency

private const val DEFAULT_VEHICLE_NAME = "Mein Wohnmobil"
private const val VEHICLE_UUID = "11111111-1111-4111-8111-111111111111"

@OptIn(ExperimentalCoroutinesApi::class)
class DataViewModelTest {
    private val dispatcher = UnconfinedTestDispatcher()
    private val files = FakeDataFiles()
    private val folderWriter = FakeBackupFolderWriter()
    private val backupSavedAt = mutableListOf<Instant>()
    private val folderResults = mutableListOf<Triple<String, Boolean, Instant?>>()

    @Before
    fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() = Dispatchers.resetMain()


    private val nok = Currency.getInstance("NOK")

    private val tour = Tour(
        uuid = "0b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60",
        startDate = LocalDate.of(2026, 7, 1),
        endDate = LocalDate.of(2026, 7, 3),
        destination = "Lofoten",
        tourType = TourType.VACATION,
        travelDays = 3,
        overnightStays = 2,
        distanceKm = 800,
        costs = listOf(Money(320000, nok)),
        notes = "",
        mapLink = null,
        createdAt = Instant.parse("2026-07-04T08:00:00Z"),
        updatedAt = Instant.parse("2026-07-04T08:00:00Z"),
    )

    @Test
    fun backupJson_containsToursRatesMainCurrencyAndVehicle() = runBlocking {
        val rate = ExchangeRate(nok, BigDecimal("11.5"), LocalDate.of(2026, 10, 1), "EZB")
        val exportedAt = Instant.parse("2026-10-04T12:00:00Z")
        val viewModel = DataViewModel(
            FakeTourRepository(listOf(tour)),
            FakeExchangeRateRepository(listOf(rate), mainCurrency = nok),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1).copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            clock = { exportedAt },
            background = dispatcher,
        )

        val backup = (decodeBackup(viewModel.backupJson()) as BackupReadResult.Success).backup

        assertEquals(exportedAt, backup.exportedAt)
        assertEquals(nok, backup.mainCurrency)
        assertEquals(listOf(rate.currency), backup.rates.map { it.currency })
        assertEquals(0, rate.perEuro.compareTo(backup.rates.single().perEuro))
        assertEquals(listOf(tour), backup.tours)
        assertEquals(mapOf(tour.uuid to VEHICLE_UUID), backup.tourVehicleUuid)
        assertEquals(listOf(VEHICLE_UUID), backup.vehicles.map { it.vehicle.uuid })
        assertEquals(VEHICLE_UUID, backup.currentVehicleUuid)
    }

    @Test
    fun backupJson_containsCheckWeighingsWithTheUuidOfTheirProfile() = runBlocking {
        val profileUuid = "44444444-4444-4444-8444-444444444444"
        fun weighing(id: Long, uuid: String, profileId: Long?) = LoadCheckWeighing(
            id = id,
            uuid = uuid,
            vehicleId = 1,
            profileId = profileId,
            profileName = "Reise",
            weighedOn = LocalDate.of(2026, 7, 1),
            measuredTotalKg = 1865,
            forecastTotalKg = 1820.0,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val withProfile = weighing(5, "55555555-5555-4555-8555-555555555555", profileId = 1).copy(weighedOn = LocalDate.of(2026, 7, 2))
        val withoutProfile = weighing(6, "66666666-6666-4666-8666-666666666666", profileId = null)
        val viewModel = DataViewModel(
            FakeTourRepository(listOf(tour)),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1).copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(
                profiles = listOf(LoadProfile(id = 1, uuid = profileUuid, vehicleId = 1, name = "Reise")),
                checkWeighings = listOf(withProfile, withoutProfile),
            ),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            clock = { Instant.parse("2026-10-04T12:00:00Z") },
            background = dispatcher,
        )

        val backup = (decodeBackup(viewModel.backupJson()) as BackupReadResult.Success).backup

        val written = backup.vehicles.single().loadCheckWeighings
        assertEquals(listOf(profileUuid, null), written.map { it.profileUuid })
        assertEquals(listOf(withProfile.uuid, withoutProfile.uuid), written.map { it.weighing.uuid })
        assertEquals(listOf(1865, 1865), written.map { it.weighing.measuredTotalKg })
    }

    @Test
    fun backupJson_excludesTheDemoTourItsVehicleAndItsStation() = runBlocking {
        val demoVehicleId = 2L
        val demoTour = tour.copy(id = 2, uuid = "22222222-2222-4222-8222-222222222222", vehicleId = demoVehicleId, isDemo = true)
        val demoVehicle = defaultVehicle(id = demoVehicleId, name = "Demo").copy(uuid = "33333333-3333-4333-8333-333333333333", isDemo = true)
        val demoStation = Station(
            vehicleId = demoVehicleId,
            tourId = demoTour.id,
            type = StationType.OVERNIGHT,
            date = LocalDate.of(2026, 7, 1),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val viewModel = DataViewModel(
            FakeTourRepository(listOf(tour.copy(id = 1), demoTour)),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1).copy(uuid = VEHICLE_UUID), demoVehicle)),
            FakeLogRepository(),
            FakeStationRepository(listOf(demoStation)),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            background = dispatcher,
        )

        val backup = (decodeBackup(viewModel.backupJson()) as BackupReadResult.Success).backup

        // decodeBackup setzt id und vehicleId jeder Tour neu (ids sind lokal, vehicleId steckt in
        // tourVehicleUuid) - der Vergleich gilt daher der ursprünglichen, noch ungespeicherten Tour.
        assertEquals(listOf(tour), backup.tours)
        assertEquals(listOf(VEHICLE_UUID), backup.vehicles.map { it.vehicle.uuid })
        assertTrue(backup.stations.isEmpty())
    }

    private val backupText = Backup(Instant.parse("2026-10-04T12:00:00Z"), nok, emptyList(), listOf(tour)).let(::encodeBackup)

    private fun viewModel(
        importer: FakeBackupImporter = FakeBackupImporter(),
        tours: List<Tour> = emptyList(),
        vocabulary: CsvVocabulary = CsvVocabulary.GERMAN,
        fileStore: FakeAttachmentFileStore = FakeAttachmentFileStore(),
    ) =
        DataViewModel(
            FakeTourRepository(tours),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1, name = "Standard").copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            fileStore,
            importer,
            files,
            folderWriter,
            onFolderBackupResult = { uri, includeFiles, at -> folderResults += Triple(uri, includeFiles, at) },
            onBackupSaved = { backupSavedAt += it },
            background = dispatcher,
            vocabulary = { vocabulary },
        ).also { files.sources["backup"] = backupText; files.sources["empty"] = "{}" }

    @Test
    fun loadBackup_validFile_isPendingWithExistingTourCount() = runBlocking {
        val viewModel = viewModel(tours = listOf(tour.copy(id = 1), tour.copy(id = 2)))

        viewModel.loadBackup("backup")

        assertNull(viewModel.message.value)
        assertEquals(false, viewModel.busy.value)
        val pending = viewModel.pendingImport.value!!
        assertEquals(listOf(tour), pending.backup.tours)
        assertEquals(2, pending.existingTours)
    }

    @Test
    fun loadBackup_invalidFile_reportsErrorAndClearsPending() = runBlocking {
        val viewModel = viewModel()
        viewModel.loadBackup("backup")

        viewModel.loadBackup("empty")

        val message = viewModel.message.value as DataMessage.LoadFailed
        assertEquals(BackupError.NOT_A_BACKUP, message.failure.error)
        assertNull(viewModel.pendingImport.value)
    }

    @Test
    fun loadBackup_missingStream_reportsUnreadable() {
        val viewModel = viewModel()

        viewModel.loadBackup("missing")

        assertEquals(DataMessage.Text(R.string.import_unreadable), viewModel.message.value)
        assertNull(viewModel.pendingImport.value)
        assertEquals(false, viewModel.busy.value)
    }

    @Test
    fun exportCsv_withTours_requestsShareAndReportsMissingApp() {
        val viewModel = viewModel(tours = listOf(tour))

        viewModel.exportCsv(DEFAULT_VEHICLE_NAME)

        assertEquals(ShareRequest.Csv("csv:1"), viewModel.share.value)
        assertEquals(1, files.csvExports.size)
        val export = files.csvExports.single()
        assertEquals(listOf(tour.copy(vehicleId = 1)), export.tours)
        assertEquals(mapOf(1L to "Standard"), export.vehicleNames)
        assertEquals(DEFAULT_VEHICLE_NAME, export.defaultVehicleName)
        assertEquals(CsvVocabulary.GERMAN, export.vocabulary)
        viewModel.shareHandled(started = false)
        assertNull(viewModel.share.value)
        assertEquals(DataMessage.Text(R.string.no_share_app), viewModel.message.value)
        viewModel.messageShown()
        assertNull(viewModel.message.value)
    }

    @Test
    fun exportCsv_withEnglishVocabulary_passesItToTheCsvExport() {
        val viewModel = viewModel(tours = listOf(tour), vocabulary = CsvVocabulary.ENGLISH)

        viewModel.exportCsv(DEFAULT_VEHICLE_NAME)

        assertEquals(CsvVocabulary.ENGLISH, files.csvExports.single().vocabulary)
    }

    @Test
    fun exportCsv_withoutTours_reportsNothingToExport() {
        val viewModel = viewModel()

        viewModel.exportCsv(DEFAULT_VEHICLE_NAME)

        assertNull(viewModel.share.value)
        assertEquals(DataMessage.Text(R.string.export_nothing), viewModel.message.value)
        assertTrue(files.csvExports.isEmpty())
    }

    @Test
    fun exportCsv_excludesTheDemoTour() {
        val demoTour = tour.copy(id = 2, uuid = "22222222-2222-4222-8222-222222222222", isDemo = true)
        val viewModel = DataViewModel(
            FakeTourRepository(listOf(tour.copy(id = 1), demoTour)),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1, name = "Standard").copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            background = dispatcher,
        )

        viewModel.exportCsv(DEFAULT_VEHICLE_NAME)

        assertEquals(listOf(tour.copy(id = 1, vehicleId = 1)), files.csvExports.single().tours)
    }

    @Test
    fun exportStationsCsv_withStations_requestsShare() {
        val station = Station(
            vehicleId = 1,
            tourId = null,
            type = StationType.SIGHT,
            date = LocalDate.of(2026, 7, 2),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val repository = FakeTourRepository()
        val viewModel = DataViewModel(
            repository,
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1, name = "Standard").copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(listOf(station)),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            background = dispatcher,
            vocabulary = { CsvVocabulary.ENGLISH },
        )

        viewModel.exportStationsCsv(DEFAULT_VEHICLE_NAME)

        assertEquals(ShareRequest.StationsCsv("stations-csv:1"), viewModel.share.value)
        assertEquals(1, files.stationsCsvExports.size)
        val export = files.stationsCsvExports.single()
        assertEquals(listOf(station), export.stations)
        assertEquals(mapOf(1L to "Standard"), export.vehicleNames)
        assertEquals(DEFAULT_VEHICLE_NAME, export.defaultVehicleName)
        assertEquals(CsvVocabulary.ENGLISH, export.vocabulary)
    }

    @Test
    fun exportStationsCsv_withoutStations_reportsNothingToExport() {
        val viewModel = viewModel()

        viewModel.exportStationsCsv(DEFAULT_VEHICLE_NAME)

        assertNull(viewModel.share.value)
        assertEquals(DataMessage.Text(R.string.export_stations_nothing), viewModel.message.value)
        assertTrue(files.stationsCsvExports.isEmpty())
    }

    @Test
    fun exportStationsCsv_excludesTheStationOfTheDemoVehicle() {
        val station = Station(
            vehicleId = 1,
            tourId = null,
            type = StationType.SIGHT,
            date = LocalDate.of(2026, 7, 2),
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val demoVehicleId = 2L
        val demoStation = station.copy(vehicleId = demoVehicleId)
        val viewModel = DataViewModel(
            FakeTourRepository(),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(
                initial = listOf(
                    defaultVehicle(id = 1, name = "Standard").copy(uuid = VEHICLE_UUID),
                    defaultVehicle(id = demoVehicleId, name = "Demo").copy(isDemo = true),
                ),
            ),
            FakeLogRepository(),
            FakeStationRepository(listOf(station, demoStation)),
            FakeVehicleDocumentRepository(),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            FakeAttachmentFileStore(),
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            background = dispatcher,
        )

        viewModel.exportStationsCsv(DEFAULT_VEHICLE_NAME)

        assertEquals(listOf(station), files.stationsCsvExports.single().stations)
    }

    @Test
    fun saveBackup_writesTargetAndReportsSuccess() {
        val viewModel = viewModel(tours = listOf(tour))

        viewModel.saveBackup("content://target", includeFiles = false)

        val json = files.written.getValue("content://target")
        assertEquals(listOf(tour), (decodeBackup(json) as BackupReadResult.Success).backup.tours)
        assertEquals(DataMessage.Text(R.string.backup_saved), viewModel.message.value)
        assertEquals(1, backupSavedAt.size)
    }

    @Test
    fun saveBackup_withFilesAndLargeAttachment_streamsFileContentInsteadOfBufferingWholeArchive() {
        val fileStore = FakeAttachmentFileStore(java.nio.file.Files.createTempDirectory("backup-stream-test").toFile())
        val fileName = "a1a1a1a1-a1a1-4a1a-8a1a-a1a1a1a1a1a1.jpg"
        val largeContent = ByteArray(300 * 1024) { (it % 256).toByte() }
        fileStore.file(fileName).apply { parentFile?.mkdirs() }.writeBytes(largeContent)
        val document = VehicleDocument(
            id = 1,
            uuid = "11111111-2222-4333-8444-555555555555",
            vehicleId = 1,
            kind = DocumentKind.OTHER,
            title = "Dokument",
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        val attachment = Attachment(
            id = 1,
            uuid = "22222222-3333-4444-8555-666666666666",
            ownerType = AttachmentOwnerType.VEHICLE_DOCUMENT,
            ownerId = 1,
            fileName = fileName,
            mimeType = "image/jpeg",
            sizeBytes = largeContent.size.toLong(),
            createdAt = Instant.EPOCH,
        )
        val viewModel = DataViewModel(
            FakeTourRepository(listOf(tour)),
            FakeExchangeRateRepository(),
            FakeVehicleRepository(initial = listOf(defaultVehicle(id = 1).copy(uuid = VEHICLE_UUID))),
            FakeLogRepository(),
            FakeStationRepository(),
            FakeVehicleDocumentRepository(initial = listOf(document)),
            FakeDiaryEntryRepository(), FakeChecklistTemplateRepository(), FakeChecklistRepository(), FakeTrackRepository(),
            FakeAttachmentRepository(initial = listOf(attachment)),
            FakeHomeLocationRepository(),
            FakeLoadPlanRepository(),
            fileStore,
            FakeBackupImporter(),
            files,
            folderWriter,
            onFolderBackupResult = { _, _, _ -> },
            background = dispatcher,
        )

        viewModel.saveBackup("content://target", includeFiles = true)

        assertEquals(DataMessage.Text(R.string.backup_saved), viewModel.message.value)
        assertTrue(files.writtenZipChunkSizes.isNotEmpty())
        assertTrue(
            "the sink received a chunk as large as the whole attachment, the archive was buffered whole instead of streamed",
            files.writtenZipChunkSizes.all { it < largeContent.size },
        )
    }

    @Test
    fun saveBackup_writeFailure_reportsBackupFailed() {
        files.failure = IOException("voll")
        val viewModel = viewModel()

        viewModel.saveBackup("content://target", includeFiles = false)

        assertEquals(DataMessage.Text(R.string.backup_failed), viewModel.message.value)
        assertEquals(false, viewModel.busy.value)
        assertTrue(backupSavedAt.isEmpty())
    }

    @Test
    fun backUpToFolder_writesTimestampedBackupAndReportsFolderName() {
        folderWriter.folderName = "Sicherungen"
        val viewModel = viewModel(tours = listOf(tour))

        viewModel.backUpToFolder("content://folder")

        assertEquals(1, folderWriter.written.size)
        assertEquals(listOf(tour), (decodeBackup(folderWriter.written.single()) as BackupReadResult.Success).backup.tours)
        assertEquals(1, folderWriter.zipWrites)
        assertEquals(DataMessage.BackedUpToFolder("Sicherungen"), viewModel.message.value)
        assertEquals(Triple("content://folder", true, backupSavedAt.single()), folderResults.single())
        assertEquals(1, backupSavedAt.size)
    }

    @Test
    fun backUpToFolder_inaccessibleFolder_reportsFailureWithoutWriting() {
        folderWriter.accessible = false
        val viewModel = viewModel(tours = listOf(tour))

        viewModel.backUpToFolder("content://folder")

        assertTrue(folderWriter.written.isEmpty())
        assertEquals(DataMessage.Text(R.string.data_backup_folder_failed), viewModel.message.value)
        assertEquals(Triple("content://folder", true, null), folderResults.single())
        assertTrue(backupSavedAt.isEmpty())
    }

    @Test
    fun shareBackup_whileBusy_isIgnored() {
        val gate = CompletableDeferred<Unit>()
        files.gate = gate
        val viewModel = viewModel()

        viewModel.shareBackup(includeFiles = false)
        viewModel.exportCsv(DEFAULT_VEHICLE_NAME)

        assertTrue(viewModel.busy.value)
        gate.complete(Unit)
        assertEquals(ShareRequest.Backup("backup:1"), viewModel.share.value)
        assertEquals(DataMessage.Text(R.string.backup_share_prepared), viewModel.message.value)
        assertEquals(false, viewModel.busy.value)
        assertTrue(backupSavedAt.isEmpty())
    }

    @Test
    fun sharingBackupNeverConfirmsAnExternalBackup() {
        val viewModel = viewModel(tours = listOf(tour))
        viewModel.shareBackup(includeFiles = false)
        assertEquals(ShareRequest.Backup("backup:1"), viewModel.share.value)
        assertTrue(backupSavedAt.isEmpty())

        viewModel.shareHandled(started = true)
        assertTrue(backupSavedAt.isEmpty())
        assertEquals(DataMessage.Text(R.string.backup_share_prepared), viewModel.message.value)

        viewModel.shareBackup(includeFiles = false)
        viewModel.shareHandled(started = false)
        assertTrue(backupSavedAt.isEmpty())
        assertEquals(DataMessage.Text(R.string.no_share_app), viewModel.message.value)
    }

    @Test
    fun startImport_usesChosenModeAndPublishesResult() = runBlocking {
        val importer = FakeBackupImporter()
        val viewModel = viewModel(importer)
        viewModel.loadBackup("backup")

        viewModel.startImport(ImportMode.REPLACE)

        assertEquals(1, (viewModel.message.value as DataMessage.Imported).result.addedTours)
        assertEquals(listOf(ImportMode.REPLACE), importer.calls.map { it.second })
        assertEquals(listOf(emptySet<String>()), importer.availableFiles)
        assertNull(viewModel.pendingImport.value)
        viewModel.messageShown()
        assertNull(viewModel.message.value)
        viewModel.startImport(ImportMode.MERGE)
        assertEquals(1, importer.calls.size)
    }

    private val jpegMagic = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte())

    /** Eine ZIP-Sicherung mit einem Fahrzeugdokument und je einem Foto mit den angegebenen Dateiname-Inhalt-Paaren. */
    private fun zipBackupWithPhotos(photos: Map<String, ByteArray>): ByteArray {
        val documentUuid = "6b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"
        val attachments = photos.entries.mapIndexed { index, (fileName, content) ->
            BackupAttachment(
                Attachment(
                    uuid = "c3c3c3c3-c3c3-4c3c-8c3c-c3c3c3c3c3c$index",
                    ownerType = AttachmentOwnerType.VEHICLE_DOCUMENT,
                    ownerId = 0,
                    fileName = fileName,
                    mimeType = "image/jpeg",
                    sizeBytes = content.size.toLong(),
                    width = 800,
                    height = 600,
                    createdAt = Instant.EPOCH,
                ),
                documentUuid,
                "Documents/Standard/Fahrzeugschein $index.jpg",
            )
        }
        val backup = Backup(
            exportedAt = Instant.parse("2026-10-04T12:00:00Z"),
            mainCurrency = nok,
            rates = emptyList(),
            tours = emptyList(),
            vehicles = listOf(BackupVehicle(Vehicle(uuid = VEHICLE_UUID, name = "Standard", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH), emptyList(), emptyList())),
            documents = listOf(
                BackupVehicleDocument(
                    VehicleDocument(
                        uuid = documentUuid,
                        vehicleId = 0,
                        kind = DocumentKind.REGISTRATION,
                        title = "Fahrzeugschein",
                        createdAt = Instant.EPOCH,
                        updatedAt = Instant.EPOCH,
                    ),
                    VEHICLE_UUID,
                ),
            ),
            attachments = attachments,
        )
        return ByteArrayOutputStream().also { output ->
            writeBackupZip(output, encodeBackup(backup), attachments, includeFiles = true) { fileName -> photos[fileName]?.inputStream() }
        }.toByteArray()
    }

    @Test
    fun startImport_zipBackup_replacesOnlyTheFilesOfImportedAttachmentsAndLeavesOthersUntouched() = runBlocking {
        val wonName = "a1a1a1a1-a1a1-4a1a-8a1a-a1a1a1a1a1a1.jpg"
        val keptName = "b2b2b2b2-b2b2-4b2b-8b2b-b2b2b2b2b2b2.jpg"
        val directory = java.nio.file.Files.createTempDirectory("camperlog-test-attachments").toFile()
        val fileStore = FakeAttachmentFileStore(directory)
        val localWon = jpegMagic + "lokal-alt".toByteArray()
        val localKept = jpegMagic + "lokal-behalten".toByteArray()
        fileStore.file(wonName).writeBytes(localWon)
        fileStore.file(keptName).writeBytes(localKept)
        val incomingWon = jpegMagic + "eingehend-gewinnt".toByteArray()
        val incomingKept = jpegMagic + "eingehend-verliert".toByteArray()
        files.binarySources["zip"] = zipBackupWithPhotos(mapOf(wonName to incomingWon, keptName to incomingKept))
        val importer = FakeBackupImporter().apply { importedAttachmentFileNames = setOf(wonName) }
        val viewModel = viewModel(importer, fileStore = fileStore)
        viewModel.loadBackup("zip")

        viewModel.startImport(ImportMode.MERGE)

        // Die Dateien werden auf Dispatchers.IO verschoben; die Meldung folgt erst danach.
        val message = withTimeout(5_000) { viewModel.message.first { it != null } }
        assertEquals(0, (message as DataMessage.Imported).missingAttachmentFiles)
        assertEquals(listOf(setOf(wonName, keptName)), importer.availableFiles)
        assertEquals(incomingWon.toList(), fileStore.file(wonName).readBytes().toList())
        assertEquals(localKept.toList(), fileStore.file(keptName).readBytes().toList())
    }

    @Test
    fun startImport_zipBackup_failedImportLeavesLocalFilesAlone() = runBlocking {
        val fileName = "a1a1a1a1-a1a1-4a1a-8a1a-a1a1a1a1a1a1.jpg"
        val directory = java.nio.file.Files.createTempDirectory("camperlog-test-attachments").toFile()
        val fileStore = FakeAttachmentFileStore(directory)
        val local = jpegMagic + "lokal".toByteArray()
        fileStore.file(fileName).writeBytes(local)
        files.binarySources["zip"] = zipBackupWithPhotos(mapOf(fileName to jpegMagic + "eingehend".toByteArray()))
        val importer = FakeBackupImporter().apply {
            importedAttachmentFileNames = setOf(fileName)
            failure = IOException("disk")
        }
        val viewModel = viewModel(importer, fileStore = fileStore)
        viewModel.loadBackup("zip")

        viewModel.startImport(ImportMode.MERGE)

        assertTrue(viewModel.pendingImport.value!!.failed)
        assertEquals(local.toList(), fileStore.file(fileName).readBytes().toList())
    }

    @Test
    fun startImport_whileRunning_ignoresRepeatAndCancel() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val importer = FakeBackupImporter().apply { this.gate = gate }
        val viewModel = viewModel(importer)
        viewModel.loadBackup("backup")

        viewModel.startImport(ImportMode.MERGE)
        viewModel.startImport(ImportMode.MERGE)
        viewModel.cancelImport()

        assertTrue(viewModel.pendingImport.value!!.running)
        assertEquals(1, importer.calls.size)
        gate.complete(Unit)
        assertNull(viewModel.pendingImport.value)
        assertEquals(1, (viewModel.message.value as DataMessage.Imported).result.addedTours)
    }

    @Test
    fun startImport_failure_keepsBackupForRetry() = runBlocking {
        val importer = FakeBackupImporter().apply { failure = IOException("disk") }
        val viewModel = viewModel(importer)
        viewModel.loadBackup("backup")

        viewModel.startImport(ImportMode.MERGE)

        val pending = viewModel.pendingImport.value!!
        assertTrue(pending.failed)
        assertEquals(false, pending.running)
        assertNull(viewModel.message.value)
    }

    @Test
    fun cancelImport_discardsWithoutImporting() = runBlocking {
        val importer = FakeBackupImporter()
        val viewModel = viewModel(importer)
        viewModel.loadBackup("backup")

        viewModel.cancelImport()

        assertNull(viewModel.pendingImport.value)
        assertTrue(importer.calls.isEmpty())
    }
}

/**
 * [BackupFolderWriter]-Fake: [folderName] und [accessible] steuern das Ergebnis, [written] sammelt die
 * geschriebenen Sicherungen als JSON-Text - bei einer ZIP-Sicherung wird dafür ihr `backup.json`-Eintrag
 * entpackt, damit bestehende Prüfungen unverändert mit [app.restvolt.camperlog.backup.decodeBackup] weiterlesen können.
 */
private class FakeBackupFolderWriter : BackupFolderWriter {
    var zipWrites = 0
    var folderName: String? = "Ordner"
    var accessible: Boolean = true
    val written = mutableListOf<String>()

    override fun isAccessible(folderUri: String): Boolean = accessible

    override fun folderDisplayName(folderUri: String): String? = folderName

    override suspend fun writeTimestampedBackup(folderUri: String, json: String): String? {
        if (!accessible) return null
        written += json
        return "backup.json"
    }

    override suspend fun writeTimestampedBackupZip(folderUri: String, writeZip: (OutputStream) -> Unit): String? {
        if (!accessible) return null
        val buffer = ByteArrayOutputStream()
        writeZip(buffer)
        zipWrites++
        written += extractBackupJson(buffer.toByteArray())
        return "backup.zip"
    }
}

/** Entpackt den `backup.json`-Eintrag einer ZIP-Sicherung. */
private fun extractBackupJson(zipBytes: ByteArray): String {
    java.util.zip.ZipInputStream(zipBytes.inputStream()).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: error("backup.json nicht in der ZIP-Datei gefunden")
            if (entry.name == "backup.json") return zip.readBytes().toString(Charsets.UTF_8)
        }
    }
}

/** Ein über [FakeDataFiles.writeCsvExport] erfasster Export der Touren-CSV. */
private data class CsvExport(val tours: List<Tour>, val vehicleNames: Map<Long, String>, val defaultVehicleName: String, val vocabulary: CsvVocabulary)

/** Ein über [FakeDataFiles.writeStationsCsvExport] erfasster Export der Stationen-CSV. */
private data class StationsCsvExport(
    val stations: List<Station>,
    val vehicleNames: Map<Long, String>,
    val defaultVehicleName: String,
    val vocabulary: CsvVocabulary,
)

/** Speichert Exporte im Speicher; [gate] hält Exporte an, [failure] lässt Schreibzugriffe scheitern. */
private class FakeDataFiles : DataFiles {
    val sources = mutableMapOf<String, String>()
    val binarySources = mutableMapOf<String, ByteArray>()
    val written = mutableMapOf<String, String>()
    val csvExports = mutableListOf<CsvExport>()
    val stationsCsvExports = mutableListOf<StationsCsvExport>()
    var gate: CompletableDeferred<Unit>? = null
    var failure: IOException? = null
    private var backups = 0

    /** Größe jedes einzelnen `write`-Aufrufs beim letzten [writeBackupZip]; prüft, dass die ZIP-Sicherung gestreamt statt als Ganzes gepuffert wird. */
    val writtenZipChunkSizes = mutableListOf<Int>()

    override suspend fun writeCsvExport(
        tours: List<Tour>,
        stations: List<Station>,
        vehicleNames: Map<Long, String>,
        defaultVehicleName: String,
        vocabulary: CsvVocabulary,
    ): String {
        gate?.await()
        failure?.let { throw it }
        csvExports += CsvExport(tours, vehicleNames, defaultVehicleName, vocabulary)
        return "csv:${csvExports.size}"
    }

    override suspend fun writeStationsCsvExport(
        stations: List<Station>,
        tourNames: Map<Long, String>,
        vehicleNames: Map<Long, String>,
        defaultVehicleName: String,
        vocabulary: CsvVocabulary,
    ): String {
        gate?.await()
        failure?.let { throw it }
        stationsCsvExports += StationsCsvExport(stations, vehicleNames, defaultVehicleName, vocabulary)
        return "stations-csv:${stationsCsvExports.size}"
    }

    override suspend fun writeBackupExport(json: String): String {
        gate?.await()
        failure?.let { throw it }
        return "backup:${++backups}"
    }

    override suspend fun writeBackup(target: String, json: String) {
        failure?.let { throw it }
        written[target] = json
    }

    override suspend fun writeBackupZipExport(writeZip: (OutputStream) -> Unit): String {
        gate?.await()
        failure?.let { throw it }
        return "backup-zip:${++backups}"
    }

    override suspend fun writeBackupZip(target: String, writeZip: (OutputStream) -> Unit) {
        failure?.let { throw it }
        val capture = ByteArrayOutputStream()
        writtenZipChunkSizes.clear()
        val tracking = object : OutputStream() {
            override fun write(b: Int) {
                capture.write(b)
                writtenZipChunkSizes += 1
            }

            override fun write(b: ByteArray, off: Int, len: Int) {
                capture.write(b, off, len)
                writtenZipChunkSizes += len
            }
        }
        writeZip(tracking)
        written[target] = extractBackupJson(capture.toByteArray())
    }

    override fun open(source: String): InputStream? = binarySources[source]?.inputStream() ?: sources[source]?.byteInputStream()

    override fun newImportStagingDir(): File =
        java.nio.file.Files.createTempDirectory("camperlog-test-staging").toFile().also { stagingDirs += it }

    val stagingDirs = mutableListOf<File>()
}

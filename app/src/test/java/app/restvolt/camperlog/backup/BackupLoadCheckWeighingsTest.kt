package app.restvolt.camperlog.backup

import app.restvolt.camperlog.domain.EUR
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.MAX_LOAD_CHECK_NOTE_LENGTH
import app.restvolt.camperlog.domain.MAX_WEIGHT_KG
import app.restvolt.camperlog.domain.Vehicle
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class BackupLoadCheckWeighingsTest {

    private val vehicleUuid = "2b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"
    private val otherVehicleUuid = "2c6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"
    private val profileUuid = "7b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"
    private val firstUuid = "8b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"
    private val secondUuid = "8c6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"

    private fun vehicle(uuid: String = vehicleUuid) = Vehicle(
        uuid = uuid,
        name = "Bulli",
        createdAt = Instant.parse("2018-05-01T08:00:00Z"),
        updatedAt = Instant.parse("2026-01-01T09:30:00Z"),
    )

    private fun weighing(
        uuid: String = firstUuid,
        total: Int? = 1865,
        front: Int? = null,
        rear: Int? = null,
        note: String = "Waage Süd",
    ) = LoadCheckWeighing(
        uuid = uuid,
        vehicleId = 0,
        profileId = null,
        profileName = "Langreise",
        weighedOn = LocalDate.of(2026, 7, 1),
        measuredFrontAxleKg = front,
        measuredRearAxleKg = rear,
        measuredTotalKg = total,
        forecastFrontAxleKg = 900.25,
        forecastRearAxleKg = null,
        forecastTotalKg = 1820.5,
        note = note,
        createdAt = Instant.parse("2026-07-01T10:00:00Z"),
        updatedAt = Instant.parse("2026-07-02T10:30:00.123Z"),
    )

    private fun backup(
        weighings: List<BackupLoadCheckWeighing>,
        secondVehicleWeighings: List<BackupLoadCheckWeighing>? = null,
    ) = Backup(
        exportedAt = Instant.parse("2026-10-04T12:00:00Z"),
        mainCurrency = EUR,
        rates = emptyList(),
        tours = emptyList(),
        vehicles = listOfNotNull(
            BackupVehicle(
                vehicle = vehicle(),
                repairs = emptyList(),
                logEntries = emptyList(),
                loadProfiles = listOf(LoadProfile(uuid = profileUuid, vehicleId = 0, name = "Langreise")),
                loadCheckWeighings = weighings,
            ),
            secondVehicleWeighings?.let { BackupVehicle(vehicle(otherVehicleUuid), emptyList(), emptyList(), loadCheckWeighings = it) },
        ),
    )

    private fun success(text: String) = (decodeBackup(text) as BackupReadResult.Success).backup

    private fun failure(text: String) = decodeBackup(text) as? BackupReadResult.Failure

    private fun invalid(number: Int) = BackupReadResult.Failure(BackupError.INVALID_DATA, vehicleNumber = 1, loadCheckWeighingNumber = number)

    /** Kodiert [source] und ändert die Kontrollwiegung an Position [index] des ersten Fahrzeugs direkt im JSON. */
    private fun encodedWithChangedWeighing(source: Backup, index: Int, change: (MutableMap<String, JsonElement>) -> Unit): String {
        val root = Json.parseToJsonElement(encodeBackup(source)).jsonObject
        val vehicles = root.getValue("vehicles").jsonArray
        val vehicle = vehicles[0].jsonObject
        val weighings = vehicle.getValue("loadCheckWeighings").jsonArray.toMutableList()
        weighings[index] = JsonObject(weighings[index].jsonObject.toMutableMap().also(change))
        val changedVehicle = JsonObject(vehicle + ("loadCheckWeighings" to JsonArray(weighings)))
        return JsonObject(root + ("vehicles" to JsonArray(listOf<JsonElement>(changedVehicle) + vehicles.drop(1)))).toString()
    }

    @Test
    fun roundTrip_keepsEveryValueAndTheProfileLink() {
        val withAxles = weighing(secondUuid, total = null, front = 905, rear = 960)
        val entries = listOf(BackupLoadCheckWeighing(weighing(), profileUuid), BackupLoadCheckWeighing(withAxles, null))

        val decoded = success(encodeBackup(backup(entries)))

        assertEquals(entries, decoded.vehicles.single().loadCheckWeighings)
    }

    @Test
    fun encode_writesTheCurrentFormatVersion() {
        assertEquals(31, BACKUP_SCHEMA_VERSION)
        assertTrue("\"schemaVersion\": 31" in encodeBackup(backup(emptyList())))
    }

    @Test
    fun read_importsFormatVersion30BackupsWithoutCheckWeighings() {
        val text = """
            {
              "format": "camperlog-backup",
              "schemaVersion": 30,
              "exportedAt": "2026-10-04T12:00:00Z",
              "mainCurrency": "EUR",
              "exchangeRates": [],
              "tours": [],
              "vehicles": [
                {
                  "uuid": "$vehicleUuid",
                  "createdAt": "2018-05-01T08:00:00Z",
                  "updatedAt": "2026-01-01T09:30:00Z",
                  "loadProfiles": [{"uuid": "$profileUuid", "name": "Langreise", "sortOrder": 0}]
                }
              ]
            }
        """.trimIndent()

        val vehicle = success(text).vehicles.single()

        assertEquals(emptyList<BackupLoadCheckWeighing>(), vehicle.loadCheckWeighings)
        assertEquals(1, vehicle.loadProfiles.size)
    }

    @Test
    fun read_keepsAWeighingWhoseProfileIsUnknownToTheBackup() {
        val unknownProfile = "9b6f5e2a-6c1d-4e8a-9f3b-2d7c1a4e5f60"

        val decoded = success(encodeBackup(backup(listOf(BackupLoadCheckWeighing(weighing(), unknownProfile)))))

        val entry = decoded.vehicles.single().loadCheckWeighings.single()
        assertEquals(unknownProfile, entry.profileUuid)
        assertEquals("Langreise", entry.weighing.profileName)
    }

    @Test
    fun read_acceptsAWeighingWithoutForecastValues() {
        val withoutForecast = weighing().copy(forecastFrontAxleKg = null, forecastTotalKg = null)

        val decoded = success(encodeBackup(backup(listOf(BackupLoadCheckWeighing(withoutForecast, profileUuid)))))

        assertEquals(withoutForecast, decoded.vehicles.single().loadCheckWeighings.single().weighing)
    }

    private val twoWeighings = backup(
        listOf(
            BackupLoadCheckWeighing(weighing(), profileUuid),
            BackupLoadCheckWeighing(weighing(secondUuid, total = 1999, note = "zweite"), profileUuid),
        ),
    )

    @Test
    fun decode_rejectsAnInvalidWeighingAndNamesItsPosition() {
        val changes = mapOf<String, (MutableMap<String, JsonElement>) -> Unit>(
            "total zero" to { it["measuredTotalKg"] = JsonPrimitive(0) },
            "total too large" to { it["measuredTotalKg"] = JsonPrimitive(MAX_WEIGHT_KG + 1) },
            "front without rear" to { it["measuredFrontAxleKg"] = JsonPrimitive(900) },
            "nothing weighed" to { it["measuredTotalKg"] = JsonPrimitive(null as String?) },
            "profile uuid malformed" to { it["profileUuid"] = JsonPrimitive("kein-uuid") },
            "note too long" to { it["note"] = JsonPrimitive("x".repeat(MAX_LOAD_CHECK_NOTE_LENGTH + 1)) },
            "uuid malformed" to { it["uuid"] = JsonPrimitive("kein-uuid") },
            "uuid duplicate" to { it["uuid"] = JsonPrimitive(firstUuid) },
            "forecast out of range" to { it["forecastTotalKg"] = JsonPrimitive(2_000_000.0) },
            "forecast not a number" to { it["forecastTotalKg"] = JsonPrimitive("viel") },
            "date not parsable" to { it["weighedOn"] = JsonPrimitive("morgen") },
            "date missing" to { it.remove("weighedOn") },
            "created not parsable" to { it["createdAt"] = JsonPrimitive("gestern") },
            "updated missing" to { it.remove("updatedAt") },
        )

        changes.forEach { (name, change) ->
            assertEquals(name, invalid(2), failure(encodedWithChangedWeighing(twoWeighings, index = 1, change)))
        }
    }

    @Test
    fun decode_rejectsTooManyWeighingsForOneVehicle() {
        val weighings = List(MAX_LOAD_CHECK_WEIGHINGS_PER_VEHICLE + 1) { index ->
            BackupLoadCheckWeighing(weighing("00000000-0000-4000-8000-%012d".format(index)), profileUuid)
        }

        assertEquals(BackupReadResult.Failure(BackupError.INVALID_DATA, vehicleNumber = 1), failure(encodeBackup(backup(weighings))))
    }

    @Test
    fun decode_rejectsTheSameWeighingUuidInTwoVehicles() {
        val entry = BackupLoadCheckWeighing(weighing(), profileUuid)

        val result = failure(encodeBackup(backup(listOf(entry), secondVehicleWeighings = listOf(entry))))

        assertEquals(BackupReadResult.Failure(BackupError.INVALID_DATA, vehicleNumber = 2, loadCheckWeighingNumber = 1), result)
    }
}

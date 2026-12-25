package app.restvolt.camperlog.ui.tools

import android.database.SQLException
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.restvolt.camperlog.domain.ChecklistRepository
import app.restvolt.camperlog.domain.LoadCheckWeighing
import app.restvolt.camperlog.domain.LoadCheckWeighingInput
import app.restvolt.camperlog.domain.LoadForecast
import app.restvolt.camperlog.domain.LoadItem
import app.restvolt.camperlog.domain.LoadPlan
import app.restvolt.camperlog.domain.LoadPlanRepository
import app.restvolt.camperlog.domain.LoadProfile
import app.restvolt.camperlog.domain.LoadTankKind
import app.restvolt.camperlog.domain.LoadTankSettings
import app.restvolt.camperlog.domain.LoadTemplate
import app.restvolt.camperlog.domain.TourRepository
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleRepository
import app.restvolt.camperlog.domain.applyTo
import app.restvolt.camperlog.domain.activeItemsOf
import app.restvolt.camperlog.domain.findOpenChecklist
import app.restvolt.camperlog.domain.forecastLoad
import app.restvolt.camperlog.domain.profileChecklist
import app.restvolt.camperlog.domain.tankSettingsOrDefault
import app.restvolt.camperlog.domain.toItem
import app.restvolt.camperlog.domain.toNewWeighing
import app.restvolt.camperlog.domain.validate
import app.restvolt.camperlog.ui.checklists.checklistScopeOf
import app.restvolt.camperlog.ui.checklists.observeInScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Zustand des Beladungsplaners: Fahrzeug, sein vollständiger Plan, das gewählte Profil und dessen
 * Hochrechnung. [vehicle] ist `null`, solange das Fahrzeug (noch) nicht geladen ist.
 */
data class LoadPlannerUiState(
    val vehicle: Vehicle? = null,
    val plan: LoadPlan = LoadPlan(vehicleId = 0),
    val selectedProfileId: Long = 0,
    val forecast: LoadForecast? = null,
)

/** Rückmeldungen, die der Beladungsplaner als Snackbar anzeigt. */
sealed interface LoadPlannerMessage {
    data class ItemDeleted(val item: LoadItem) : LoadPlannerMessage

    data class TemplatesAdded(val count: Int) : LoadPlannerMessage

    data object TemplatesAddFailed : LoadPlannerMessage

    data object ChecklistStartFailed : LoadPlannerMessage

    data class CheckWeighingDeleted(val weighing: LoadCheckWeighing) : LoadPlannerMessage

    data object CheckWeighingSaveFailed : LoadPlannerMessage

    data object CheckWeighingDeleteFailed : LoadPlannerMessage
}

/** Die aus einem Profil gestartete oder wieder geöffnete Checkliste mit ihrem Fahrzeug und, falls vorhanden, ihrer Tour. */
data class StartedProfileChecklist(val checklistId: Long, val vehicleId: Long, val tourId: Long?)

/**
 * Hält den Beladungsplan des betrachteten Fahrzeugs aktuell. Ohne [requestedVehicleId] gilt das
 * aktuell gewählte Fahrzeug; mit einer id genau dieses Fahrzeug, unabhängig vom Fahrzeugwechsler.
 */
class LoadPlannerViewModel(
    private val vehicles: VehicleRepository,
    private val loadPlans: LoadPlanRepository,
    private val checklists: ChecklistRepository,
    private val tours: TourRepository,
    private val requestedVehicleId: Long?,
) : ViewModel() {

    private val selectedProfileByVehicle = MutableStateFlow<Map<Long, Long>>(emptyMap())

    private val vehicleFlow: Flow<Vehicle?> =
        requestedVehicleId?.let { vehicles.observeVehicle(it) } ?: vehicles.observeCurrentVehicle()

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<LoadPlannerUiState> = vehicleFlow.flatMapLatest { vehicle ->
        if (vehicle == null) {
            flowOf(LoadPlannerUiState())
        } else {
            combine(loadPlans.observePlan(vehicle.id), selectedProfileByVehicle) { plan, selectedMap ->
                val selectedProfileId = selectedMap[vehicle.id]?.takeIf { id -> plan.profiles.any { it.id == id } }
                    ?: plan.profiles.firstOrNull()?.id
                    ?: 0
                val forecast = if (selectedProfileId != 0L) forecastLoad(vehicle, plan, selectedProfileId) else null
                LoadPlannerUiState(vehicle, plan, selectedProfileId, forecast)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadPlannerUiState())

    private val _message = MutableStateFlow<LoadPlannerMessage?>(null)

    /** Einmalige Rückmeldung für die Snackbar; nach der Anzeige [onMessageShown] aufrufen. */
    val message: StateFlow<LoadPlannerMessage?> = _message.asStateFlow()

    private val _startedChecklist = MutableStateFlow<StartedProfileChecklist?>(null)

    /** Die gerade aus einem Profil geöffnete Checkliste, bis [onChecklistStartHandled] aufgerufen wird; löst das Öffnen aus. */
    val startedChecklist: StateFlow<StartedProfileChecklist?> = _startedChecklist.asStateFlow()

    /** Legt beim ersten Öffnen ein Profil mit [defaultName] an, falls das Fahrzeug [vehicleId] noch keines hat. */
    fun ensureProfile(vehicleId: Long, defaultName: String) {
        viewModelScope.launch { loadPlans.ensureProfile(vehicleId, defaultName) }
    }

    /** Wählt das Profil [profileId] des Fahrzeugs [vehicleId] für die Anzeige aus. */
    fun selectProfile(vehicleId: Long, profileId: Long) {
        selectedProfileByVehicle.value = selectedProfileByVehicle.value + (vehicleId to profileId)
    }

    /** Legt ein neues Profil [name] für [vehicleId] an und wählt es aus. */
    fun addProfile(vehicleId: Long, name: String) {
        viewModelScope.launch {
            val id = loadPlans.saveProfile(LoadProfile(vehicleId = vehicleId, name = name))
            selectProfile(vehicleId, id)
        }
    }

    /** Benennt [profile] in [newName] um. */
    fun renameProfile(profile: LoadProfile, newName: String) {
        viewModelScope.launch { loadPlans.saveProfile(profile.copy(name = newName)) }
    }

    /** Dupliziert [profile] unter [newName] und wählt die Kopie aus. */
    fun duplicateProfile(profile: LoadProfile, newName: String) {
        viewModelScope.launch {
            val id = loadPlans.duplicateProfile(profile.id, newName)
            selectProfile(profile.vehicleId, id)
        }
    }

    /**
     * Löscht [profile], sofern es nicht das letzte Profil des Fahrzeugs ist; wählt danach ein
     * verbleibendes Profil aus.
     */
    fun deleteProfile(profile: LoadProfile) {
        val remaining = uiState.value.plan.profiles.filterNot { it.id == profile.id }
        if (remaining.isEmpty()) return
        viewModelScope.launch {
            loadPlans.deleteProfile(profile.id)
            selectProfile(profile.vehicleId, remaining.first().id)
        }
    }

    /**
     * Startet die aktiven Gegenstände von [profile] als Checkliste mit dem Profilnamen als Titel, in der
     * laufenden Tour des Fahrzeugs, sonst ohne Tour. Eine begonnene, noch nicht erledigte Checkliste mit
     * diesem Titel in diesem Umfang wird stattdessen wieder geöffnet. Ohne aktive Gegenstände geschieht
     * nichts; ein Speicherfehler wird als [LoadPlannerMessage.ChecklistStartFailed] gemeldet.
     *
     * @param profile das Profil, das als Checkliste gestartet wird
     * @param formatCounted Text eines Gegenstands mit einer Stückzahl größer als 1, aus Stückzahl und Name
     */
    fun startChecklist(profile: LoadProfile, formatCounted: (quantity: Int, name: String) -> String) {
        val plan = uiState.value.plan
        if (plan.activeItemsOf(profile.id).isEmpty()) return
        viewModelScope.launch {
            try {
                val scope = tours.observeTours().first().checklistScopeOf(profile.vehicleId)
                val checklistId = checklists.observeInScope(scope).first().findOpenChecklist(profile.name)?.id
                    ?: checklists.save(profileChecklist(plan, profile.id, scope.vehicleId, scope.tourId, profile.name, formatCounted))
                _startedChecklist.value = StartedProfileChecklist(checklistId, scope.vehicleId, scope.tourId)
            } catch (_: SQLException) {
                _message.value = LoadPlannerMessage.ChecklistStartFailed
            }
        }
    }

    /** [startedChecklist] wurde übernommen und soll nicht erneut ausgelöst werden. */
    fun onChecklistStartHandled() {
        _startedChecklist.value = null
    }

    /** Setzt, ob [item] im Profil [profileId] aktiv ist. */
    fun setItemActive(profileId: Long, item: LoadItem, active: Boolean) {
        viewModelScope.launch { loadPlans.setItemActive(profileId, item.id, active) }
    }

    /** Setzt den Füllstand der Tankart [kind] im Profil [profileId] in dl. */
    fun setTankLevel(profileId: Long, kind: LoadTankKind, levelDl: Int) {
        viewModelScope.launch { loadPlans.setTankLevel(profileId, kind, levelDl) }
    }

    /** Legt die Einstellungen [settings] eines Tanks an oder ersetzt sie. */
    fun saveTankSettings(settings: LoadTankSettings) {
        viewModelScope.launch { loadPlans.saveTankSettings(settings) }
    }

    /**
     * Setzt die Position des Gegenstands [itemId] auf [positionCm]; übernimmt dabei seinen aktuellen
     * Stand statt einer womöglich veralteten Kopie aus der Oberfläche.
     */
    fun setItemPosition(itemId: Long, positionCm: Int) {
        val item = uiState.value.plan.items.firstOrNull { it.id == itemId } ?: return
        viewModelScope.launch { loadPlans.saveItem(item.copy(positionCm = positionCm)) }
    }

    /** Setzt die Position des Tanks [kind] auf [positionCm], ausgehend von seinen aktuellen Einstellungen. */
    fun setTankPosition(kind: LoadTankKind, positionCm: Int) {
        val state = uiState.value
        val vehicle = state.vehicle ?: return
        val settings = state.plan.tankSettingsOrDefault(vehicle, kind)
        viewModelScope.launch { loadPlans.saveTankSettings(settings.copy(positionCm = positionCm)) }
    }

    /**
     * Legt [item] an oder aktualisiert ihn. Ein neu angelegter, bei der Wiegung nicht vorhandener
     * Gegenstand wird dabei im Profil [currentProfileId] aktiviert, damit er sofort sichtbar wird.
     */
    fun saveItem(item: LoadItem, currentProfileId: Long) {
        viewModelScope.launch {
            val isNew = item.id == 0L
            val id = loadPlans.saveItem(item)
            if (isNew && !item.inWeighing && currentProfileId != 0L) {
                loadPlans.setItemActive(currentProfileId, id, true)
            }
        }
    }

    /**
     * Legt aus den Vorlagen [entries] in einer Transaktion neue Gegenstände für [vehicleId] an. Die bei
     * der Wiegung nicht vorhandenen werden im Profil [currentProfileId] aktiviert. Meldet das Ergebnis
     * über [LoadPlannerMessage.TemplatesAdded] bzw. [LoadPlannerMessage.TemplatesAddFailed].
     *
     * @param vehicleId das Fahrzeug, zu dem die Gegenstände gehören
     * @param entries die gewählten Vorlagen
     * @param names der angezeigte Name je Vorlagenschlüssel; muss zu jeder Vorlage in [entries] einen Eintrag haben
     * @param currentProfileId das aktuell gewählte Profil, oder 0 ohne Profil
     */
    fun addTemplates(vehicleId: Long, entries: List<LoadTemplate>, names: Map<String, String>, currentProfileId: Long) {
        if (entries.isEmpty()) return
        val items = entries.map { it.toItem(vehicleId, names.getValue(it.key)) }
        viewModelScope.launch {
            _message.value = try {
                loadPlans.addItems(items, currentProfileId)
                LoadPlannerMessage.TemplatesAdded(items.size)
            } catch (_: SQLException) {
                LoadPlannerMessage.TemplatesAddFailed
            }
        }
    }

    /** Löscht [item] und bietet über [LoadPlannerMessage.ItemDeleted] das Rückgängigmachen an. */
    fun deleteItem(item: LoadItem) {
        viewModelScope.launch {
            try {
                loadPlans.deleteItem(item.id)
                _message.value = LoadPlannerMessage.ItemDeleted(item)
            } catch (_: SQLException) {
                // Ein Löschfehler bleibt ohne Rückmeldung sichtbar: der Gegenstand steht weiter in der Liste.
            }
        }
    }

    /** Stellt einen über [deleteItem] entfernten Gegenstand unverändert wieder her. */
    fun restoreItem(item: LoadItem) {
        viewModelScope.launch { loadPlans.restoreItem(item) }
    }

    /**
     * Speichert eine Kontrollwiegung. Ohne [original] wird sie gegen das gewählte Profil erfasst und hält
     * dessen aktuelle Prognose fest; mit [original] ändern sich nur Datum, gewogene Werte und Notiz. Die
     * Grundwiegung des Fahrzeugs bleibt in jedem Fall unberührt. Ungültige Eingaben werden ignoriert;
     * ein Speicherfehler wird als [LoadPlannerMessage.CheckWeighingSaveFailed] gemeldet.
     *
     * @param input die im Formular erfassten Werte
     * @param original die bearbeitete Kontrollwiegung oder `null` für eine neue
     */
    fun saveCheckWeighing(input: LoadCheckWeighingInput, original: LoadCheckWeighing?) {
        if (input.validate().isNotEmpty()) return
        val state = uiState.value
        val weighing = if (original != null) {
            input.applyTo(original)
        } else {
            val vehicle = state.vehicle ?: return
            val profile = state.plan.profiles.firstOrNull { it.id == state.selectedProfileId } ?: return
            input.toNewWeighing(vehicle.id, profile, state.forecast)
        }
        viewModelScope.launch {
            try {
                loadPlans.saveCheckWeighing(weighing)
            } catch (_: SQLException) {
                _message.value = LoadPlannerMessage.CheckWeighingSaveFailed
            }
        }
    }

    /** Löscht [weighing] und bietet über [LoadPlannerMessage.CheckWeighingDeleted] das Rückgängigmachen an. */
    fun deleteCheckWeighing(weighing: LoadCheckWeighing) {
        viewModelScope.launch {
            _message.value = try {
                loadPlans.deleteCheckWeighing(weighing.id)
                LoadPlannerMessage.CheckWeighingDeleted(weighing)
            } catch (_: SQLException) {
                LoadPlannerMessage.CheckWeighingDeleteFailed
            }
        }
    }

    /** Stellt eine über [deleteCheckWeighing] entfernte Kontrollwiegung unverändert wieder her. */
    fun restoreCheckWeighing(weighing: LoadCheckWeighing) {
        viewModelScope.launch {
            try {
                loadPlans.restoreCheckWeighing(weighing)
            } catch (_: SQLException) {
                _message.value = LoadPlannerMessage.CheckWeighingSaveFailed
            }
        }
    }

    /** Verwirft [shown], sofern inzwischen keine neuere Meldung vorliegt. */
    fun onMessageShown(shown: LoadPlannerMessage) {
        _message.compareAndSet(shown, null)
    }
}

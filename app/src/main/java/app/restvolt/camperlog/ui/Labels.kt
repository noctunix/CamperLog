package app.restvolt.camperlog.ui

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import app.restvolt.camperlog.R
import app.restvolt.camperlog.domain.CompassDirection
import app.restvolt.camperlog.domain.CostCategory
import app.restvolt.camperlog.domain.DiaryEntryError
import app.restvolt.camperlog.domain.DiaryEntryField
import app.restvolt.camperlog.domain.DocumentKind
import app.restvolt.camperlog.domain.BoardType
import app.restvolt.camperlog.domain.ElectricityBilling
import app.restvolt.camperlog.domain.EnergyType
import app.restvolt.camperlog.domain.LoadCategory
import app.restvolt.camperlog.domain.LoadTankKind
import app.restvolt.camperlog.domain.LodgingAmenity
import app.restvolt.camperlog.domain.LogRecency
import app.restvolt.camperlog.domain.LogType
import app.restvolt.camperlog.domain.LteQuality
import app.restvolt.camperlog.domain.MAX_BATTERY_AH
import app.restvolt.camperlog.domain.MAX_LOAD_INDEX
import app.restvolt.camperlog.domain.MAX_DIMENSION_CM
import app.restvolt.camperlog.domain.MAX_DISPLACEMENT_CC
import app.restvolt.camperlog.domain.MAX_ODOMETER_KM
import app.restvolt.camperlog.domain.MAX_POWER_KW
import app.restvolt.camperlog.domain.MAX_SOLAR_WP
import app.restvolt.camperlog.domain.MAX_TANK_L
import app.restvolt.camperlog.domain.MAX_TIRE_PRESSURE_BAR
import app.restvolt.camperlog.domain.MAX_WEIGHT_KG
import app.restvolt.camperlog.domain.MIN_LOAD_INDEX
import androidx.annotation.DrawableRes
import app.restvolt.camperlog.domain.PitchSlope
import app.restvolt.camperlog.domain.PlaceCategoryKind
import app.restvolt.camperlog.domain.Reminder
import app.restvolt.camperlog.domain.ReminderKind
import app.restvolt.camperlog.domain.RepairError
import app.restvolt.camperlog.domain.RepairField
import app.restvolt.camperlog.domain.SiteKind
import app.restvolt.camperlog.domain.StationError
import app.restvolt.camperlog.domain.StationField
import app.restvolt.camperlog.domain.StationService
import app.restvolt.camperlog.domain.StationType
import app.restvolt.camperlog.domain.TollKind
import app.restvolt.camperlog.domain.TourError
import app.restvolt.camperlog.domain.TourField
import app.restvolt.camperlog.domain.TourType
import app.restvolt.camperlog.domain.TransmissionType
import app.restvolt.camperlog.domain.Vehicle
import app.restvolt.camperlog.domain.VehicleError
import app.restvolt.camperlog.domain.VehicleField
import app.restvolt.camperlog.domain.WeatherCondition
import app.restvolt.camperlog.domain.formatDate
import app.restvolt.camperlog.domain.logRecency
import java.time.LocalDate
import java.util.Locale

/** Aktuelle Sprache der App für Datums- und Zahlenformate; ein Sprachwechsel löst Neukomposition aus. */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = app.restvolt.camperlog.domain.supportedLocale(LocalConfiguration.current.locales[0])

/** Anzeigetext der Tourart. */
@get:StringRes
val TourType.labelRes: Int
    get() = when (this) {
        TourType.DAY_TRIP -> R.string.tour_type_day_trip
        TourType.WEEKEND -> R.string.tour_type_weekend
        TourType.VACATION -> R.string.tour_type_vacation
    }

/** Anzeigetext der Netzqualität. */
@get:StringRes
val LteQuality.labelRes: Int
    get() = when (this) {
        LteQuality.GOOD -> R.string.lte_good
        LteQuality.OK -> R.string.lte_ok
        LteQuality.BAD -> R.string.lte_bad
    }

/** Smiley-Symbol der Netzqualität, amtliche Material-Symbols-Pfaddaten auf das 24-Einheiten-Raster skaliert. */
@get:DrawableRes
val LteQuality.iconRes: Int
    get() = when (this) {
        LteQuality.GOOD -> R.drawable.ic_sentiment_satisfied
        LteQuality.OK -> R.drawable.ic_sentiment_neutral
        LteQuality.BAD -> R.drawable.ic_sentiment_dissatisfied
    }

/** Anzeigetext der Platzneigung. */
@get:StringRes
val PitchSlope.labelRes: Int
    get() = when (this) {
        PitchSlope.LEVEL -> R.string.pitch_level
        PitchSlope.SLOPED -> R.string.pitch_sloped
    }

/** Ja/Nein als Anzeigetext. */
@StringRes
fun yesNoRes(value: Boolean): Int = if (value) R.string.yes else R.string.no

/** Bezeichnung des Formularfelds, z. B. für die Fehlerzusammenfassung. */
@get:StringRes
val TourField.labelRes: Int
    get() = when (this) {
        TourField.START_DATE -> R.string.field_start_date
        TourField.END_DATE -> R.string.field_end_date
        TourField.DESTINATION -> R.string.field_destination
        TourField.TRAVEL_DAYS -> R.string.field_travel_days
        TourField.OVERNIGHT_STAYS -> R.string.field_overnight_stays
        TourField.DISTANCE_KM -> R.string.field_distance
        TourField.COST -> R.string.field_cost
        TourField.MAP_LINK -> R.string.field_map_link
    }

/** Fehlermeldung zu [this] am Feld [field]; Pflichtfeld-Fehler nennen das Feld. */
@StringRes
fun TourError.messageRes(field: TourField): Int = when (this) {
    TourError.REQUIRED -> when (field) {
        TourField.START_DATE -> R.string.error_start_date_required
        TourField.END_DATE -> R.string.error_end_date_required
        else -> R.string.error_destination_required
    }
    TourError.END_BEFORE_START -> R.string.error_end_before_start
    TourError.NEGATIVE_NUMBER -> R.string.error_negative_number
    TourError.INVALID_NUMBER -> R.string.error_invalid_number
    TourError.INVALID_AMOUNT -> R.string.error_invalid_amount
    TourError.AMOUNT_TOO_LARGE -> R.string.error_amount_too_large
    TourError.MORE_NIGHTS_THAN_DAYS -> R.string.error_more_nights_than_days
    TourError.NOT_A_WEB_LINK -> R.string.error_not_a_web_link
}

/** Anzeigename der Bordbuch-Art. */
@get:StringRes
val LogType.labelRes: Int
    get() = when (this) {
        LogType.CASSETTE_EMPTIED -> R.string.log_type_cassette_emptied
        LogType.GREY_WATER_EMPTIED -> R.string.log_type_grey_water_emptied
        LogType.DIESEL_HEATER_RUN -> R.string.log_type_diesel_heater_run
        LogType.GAS_HEATER_RUN -> R.string.log_type_gas_heater_run
        LogType.GAS_BOTTLE_SWAPPED -> R.string.log_type_gas_bottle_swapped
        LogType.FUELED -> R.string.log_type_fueled
        LogType.GAS_BOTTLE_SWITCHED -> R.string.log_type_gas_bottle_switched
        LogType.GAS_BOTTLE_REFILLED -> R.string.log_type_gas_bottle_refilled
    }

/** Symbol der Bordbuch-Art. */
@get:DrawableRes
val LogType.iconRes: Int
    get() = when (this) {
        LogType.CASSETTE_EMPTIED -> R.drawable.ic_toilet
        LogType.GREY_WATER_EMPTIED -> R.drawable.ic_water_drop
        LogType.DIESEL_HEATER_RUN -> R.drawable.ic_local_fire
        LogType.GAS_HEATER_RUN -> R.drawable.ic_gas_flame
        LogType.GAS_BOTTLE_SWAPPED -> R.drawable.ic_gas_bottle
        LogType.FUELED -> R.drawable.ic_local_gas_station
        LogType.GAS_BOTTLE_SWITCHED, LogType.GAS_BOTTLE_REFILLED -> R.drawable.ic_gas_bottle
    }

/** Anzeigetext der zeitlichen Einordnung, z. B. „Heute" oder „vor 3 Tagen". */
@Composable
fun LogRecency.text(): String = when (this) {
    LogRecency.Today -> stringResource(R.string.logbook_today)
    LogRecency.Yesterday -> stringResource(R.string.logbook_yesterday)
    is LogRecency.DaysAgo -> pluralStringResource(R.plurals.logbook_days_ago, days, days)
}

/** Datum eines Bordbuch-Eintrags als „Heute", sonst relativ mit Datum („Gestern · <Datum>", „vor x Tagen · <Datum>"). */
@Composable
fun logDateText(date: LocalDate, today: LocalDate, locale: Locale): String {
    val recency = logRecency(date, today)
    val recencyText = recency.text()
    return if (recency == LogRecency.Today) recencyText else "$recencyText · ${formatDate(date, locale)}"
}

/** Anzeigename eines Fahrzeugs; ein leerer Name wird als „Mein Wohnmobil" angezeigt. */
@Composable
fun vehicleDisplayName(vehicle: Vehicle?): String =
    vehicle?.name?.takeIf(String::isNotBlank) ?: stringResource(R.string.vehicle_default_name)

/** Anzeigename für Auswahllisten; verkaufte Fahrzeuge erhalten einen Zusatz. */
@Composable
fun vehicleMenuLabel(vehicle: Vehicle): String {
    val name = vehicleDisplayName(vehicle)
    return if (vehicle.isSold) stringResource(R.string.vehicle_sold_label, name) else name
}

/** Bezeichnung eines Formularfelds des Fahrzeugformulars, z. B. für die Fehlerzusammenfassung. */
@get:StringRes
val VehicleField.labelRes: Int
    get() = when (this) {
        VehicleField.NAME -> R.string.field_name
        VehicleField.FIRST_REGISTRATION -> R.string.field_first_registration
        VehicleField.PURCHASE_PRICE -> R.string.field_purchase_price
        VehicleField.PURCHASE_ODOMETER_KM -> R.string.field_purchase_odometer
        VehicleField.SALE_DATE -> R.string.field_sale_date
        VehicleField.SALE_PRICE -> R.string.field_sale_price
        VehicleField.INSURANCE_PREMIUM_PER_YEAR -> R.string.field_insurance_premium
        VehicleField.VEHICLE_TAX_PER_YEAR -> R.string.field_vehicle_tax
        VehicleField.LENGTH -> R.string.field_length
        VehicleField.WIDTH -> R.string.field_width
        VehicleField.HEIGHT -> R.string.field_height
        VehicleField.WHEELBASE -> R.string.field_wheelbase
        VehicleField.FRONT_OVERHANG -> R.string.field_front_overhang
        VehicleField.GROSS_WEIGHT_KG -> R.string.field_gross_weight
        VehicleField.MEASURED_EMPTY_WEIGHT_KG -> R.string.field_measured_empty_weight
        VehicleField.ALLOWED_FRONT_AXLE_KG -> R.string.field_allowed_front_axle
        VehicleField.ALLOWED_REAR_AXLE_KG -> R.string.field_allowed_rear_axle
        VehicleField.MEASURED_FRONT_AXLE_KG -> R.string.field_measured_front_axle
        VehicleField.MEASURED_REAR_AXLE_KG -> R.string.field_measured_rear_axle
        VehicleField.WEIGHING_DATE -> R.string.field_weighing_date
        VehicleField.BREAKDOWN_PHONE -> R.string.field_breakdown_phone
        VehicleField.TRAVEL_PROTECTION_PHONE -> R.string.field_travel_protection_phone
        VehicleField.INSURER_CLAIMS_PHONE -> R.string.field_insurer_claims_phone
        VehicleField.POWER_KW -> R.string.field_power
        VehicleField.TIRE_PRESSURE_FRONT -> R.string.field_tire_pressure_front
        VehicleField.TIRE_PRESSURE_REAR -> R.string.field_tire_pressure_rear
        VehicleField.FUEL_TANK -> R.string.field_fuel_tank
        VehicleField.AD_BLUE_TANK -> R.string.field_ad_blue_tank
        VehicleField.FRESH_WATER_TANK -> R.string.field_fresh_water_tank
        VehicleField.GREY_WATER_TANK -> R.string.field_grey_water_tank
        VehicleField.BOILER -> R.string.field_boiler
        VehicleField.CASSETTE -> R.string.field_cassette
        VehicleField.BATTERY_CAPACITY_AH -> R.string.field_battery_capacity
        VehicleField.SOLAR_POWER_WP -> R.string.field_solar_power
        VehicleField.LAST_OIL_CHANGE_DATE -> R.string.field_last_oil_change
        VehicleField.LAST_OIL_CHANGE_ODOMETER_KM -> R.string.field_last_oil_change_odometer
        VehicleField.SALE_ODOMETER_KM -> R.string.field_sale_odometer
        VehicleField.DISPLACEMENT_CC -> R.string.field_displacement
        VehicleField.LOAD_INDEX -> R.string.field_load_index
    }

/** Anzeigetext der Schaltungsart. */
@get:StringRes
val TransmissionType.labelRes: Int
    get() = when (this) {
        TransmissionType.MANUAL -> R.string.transmission_manual
        TransmissionType.AUTOMATIC -> R.string.transmission_automatic
        TransmissionType.DSG -> R.string.transmission_dsg
        TransmissionType.CVT -> R.string.transmission_cvt
        TransmissionType.OTHER -> R.string.transmission_other
    }

/** Anzeigetext einer Energieart, für die Mehrfachauswahl am Fahrzeug. */
@get:StringRes
val EnergyType.labelRes: Int
    get() = when (this) {
        EnergyType.PETROL -> R.string.energy_type_petrol
        EnergyType.DIESEL -> R.string.energy_type_diesel
        EnergyType.ADBLUE -> R.string.energy_type_adblue
        EnergyType.GAS -> R.string.energy_type_gas
        EnergyType.ELECTRICITY -> R.string.energy_type_electricity
    }

/** Höchstwert und Einheit eines Feldes mit Obergrenze, für die Fehlermeldung zu [VehicleError.TOO_LARGE]. */
private fun vehicleFieldBound(field: VehicleField): Pair<Double, String> = when (field) {
    VehicleField.LENGTH, VehicleField.WIDTH, VehicleField.HEIGHT -> MAX_DIMENSION_CM.toDouble() to "cm"
    VehicleField.GROSS_WEIGHT_KG, VehicleField.MEASURED_EMPTY_WEIGHT_KG,
    VehicleField.ALLOWED_FRONT_AXLE_KG, VehicleField.ALLOWED_REAR_AXLE_KG,
    VehicleField.MEASURED_FRONT_AXLE_KG, VehicleField.MEASURED_REAR_AXLE_KG,
    -> MAX_WEIGHT_KG.toDouble() to "kg"
    VehicleField.POWER_KW -> MAX_POWER_KW.toDouble() to "kW"
    VehicleField.DISPLACEMENT_CC -> MAX_DISPLACEMENT_CC.toDouble() to "cm³"
    VehicleField.TIRE_PRESSURE_FRONT, VehicleField.TIRE_PRESSURE_REAR -> MAX_TIRE_PRESSURE_BAR to "bar"
    VehicleField.FUEL_TANK, VehicleField.AD_BLUE_TANK, VehicleField.FRESH_WATER_TANK,
    VehicleField.GREY_WATER_TANK, VehicleField.BOILER, VehicleField.CASSETTE,
    -> MAX_TANK_L to "l"
    VehicleField.BATTERY_CAPACITY_AH -> MAX_BATTERY_AH.toDouble() to "Ah"
    VehicleField.SOLAR_POWER_WP -> MAX_SOLAR_WP.toDouble() to "Wp"
    VehicleField.PURCHASE_ODOMETER_KM, VehicleField.LAST_OIL_CHANGE_ODOMETER_KM, VehicleField.SALE_ODOMETER_KM -> MAX_ODOMETER_KM.toDouble() to "km"
    else -> 0.0 to ""
}

/**
 * Fehlertext zu [this] am Feld [field] des Fahrzeugformulars. Gilt nicht für Beträge: Deren
 * Fehlertext braucht die Währung der jeweiligen Zeile und wird dort gesondert gebildet.
 */
@Composable
fun VehicleError.messageRes(field: VehicleField): String {
    val locale = currentLocale()
    return when (this) {
        VehicleError.REQUIRED -> stringResource(R.string.error_vehicle_name_required)
        VehicleError.DATE_IN_FUTURE -> when (field) {
            VehicleField.LAST_OIL_CHANGE_DATE -> stringResource(R.string.error_last_oil_change_future)
            else -> stringResource(R.string.error_first_registration_future)
        }
        VehicleError.SALE_BEFORE_PURCHASE -> stringResource(R.string.error_sale_before_purchase)
        VehicleError.NEGATIVE_NUMBER -> stringResource(R.string.error_negative_number)
        VehicleError.INVALID_NUMBER -> stringResource(R.string.error_invalid_number)
        VehicleError.INVALID_AMOUNT -> stringResource(R.string.error_invalid_amount)
        VehicleError.AMOUNT_TOO_LARGE -> stringResource(R.string.error_amount_too_large, "")
        VehicleError.INVALID_PHONE -> stringResource(R.string.error_invalid_phone)
        VehicleError.INVALID_LOAD_INDEX -> stringResource(R.string.error_invalid_load_index, MIN_LOAD_INDEX, MAX_LOAD_INDEX)
        VehicleError.NOT_POSITIVE -> stringResource(R.string.error_must_be_positive, vehicleFieldBound(field).second)
        VehicleError.TOO_LARGE -> {
            val (max, unit) = vehicleFieldBound(field)
            val number = if (max == max.toLong().toDouble()) {
                java.text.NumberFormat.getIntegerInstance(locale).format(max.toLong())
            } else {
                java.text.NumberFormat.getNumberInstance(locale).format(max)
            }
            stringResource(R.string.error_value_too_large, "$number $unit")
        }
    }
}

/** Bezeichnung eines Formularfelds des Reparaturformulars, z. B. für die Fehlerzusammenfassung. */
@get:StringRes
val RepairField.labelRes: Int
    get() = when (this) {
        RepairField.DATE -> R.string.field_date
        RepairField.DESCRIPTION -> R.string.field_description
        RepairField.ODOMETER_KM -> R.string.field_odometer_km
        RepairField.COST -> R.string.field_cost
        RepairField.PAYMENT_METHOD -> R.string.field_payment_method
    }

/**
 * Fehlertext zu [this] am Feld [field] des Reparaturformulars. Gilt nicht für Beträge: Deren
 * Fehlertext braucht die Währung der Kostenzeile und wird dort gesondert gebildet.
 */
@Composable
fun RepairError.messageRes(field: RepairField): String = when (this) {
    RepairError.REQUIRED -> when (field) {
        RepairField.DATE -> stringResource(R.string.error_date_required)
        else -> stringResource(R.string.error_description_required)
    }
    RepairError.NEGATIVE_NUMBER -> stringResource(R.string.error_negative_number)
    RepairError.INVALID_NUMBER -> stringResource(R.string.error_invalid_number)
    RepairError.INVALID_AMOUNT -> stringResource(R.string.error_invalid_amount)
    RepairError.AMOUNT_TOO_LARGE -> stringResource(R.string.error_amount_too_large, "")
    RepairError.TOO_LARGE -> {
        val max = java.text.NumberFormat.getIntegerInstance(currentLocale()).format(MAX_ODOMETER_KM)
        stringResource(R.string.error_value_too_large, "$max km")
    }
    RepairError.TOO_LONG -> stringResource(R.string.error_text_too_long)
}

/** Bezeichnung eines Formularfelds des Tagebuchformulars, z. B. für die Fehlerzusammenfassung. */
@get:StringRes
val DiaryEntryField.labelRes: Int
    get() = when (this) {
        DiaryEntryField.DATE -> R.string.field_date
        DiaryEntryField.TEXT -> R.string.diary_field_text
        DiaryEntryField.ODOMETER_KM -> R.string.field_odometer_km
    }

/** Fehlertext zu [this] am Feld [field] des Tagebuchformulars. */
@Composable
fun DiaryEntryError.messageRes(field: DiaryEntryField): String = when (this) {
    DiaryEntryError.REQUIRED -> when (field) {
        DiaryEntryField.DATE -> stringResource(R.string.error_date_required)
        else -> stringResource(R.string.diary_error_text_required)
    }
    DiaryEntryError.DUPLICATE_DATE -> stringResource(R.string.diary_error_duplicate_date)
    DiaryEntryError.NEGATIVE_NUMBER -> stringResource(R.string.error_negative_number)
    DiaryEntryError.INVALID_NUMBER -> stringResource(R.string.error_invalid_number)
    DiaryEntryError.TOO_LARGE -> {
        val max = java.text.NumberFormat.getIntegerInstance(currentLocale()).format(MAX_ODOMETER_KM)
        stringResource(R.string.error_value_too_large, "$max km")
    }
}

/** Anzeigename der Erinnerungsart. */
@get:StringRes
val ReminderKind.labelRes: Int
    get() = when (this) {
        ReminderKind.INSPECTION -> R.string.reminder_kind_inspection
        ReminderKind.GAS_CHECK -> R.string.reminder_kind_gas_check
        ReminderKind.LEAK_TEST -> R.string.reminder_kind_leak_test
        ReminderKind.OIL_CHANGE -> R.string.reminder_kind_oil_change
        ReminderKind.DOCUMENT_EXPIRY -> R.string.reminder_kind_document_expiry
    }

/** Anzeigename der Fahrzeugdokumentart. */
@get:StringRes
val DocumentKind.labelRes: Int
    get() = when (this) {
        DocumentKind.REGISTRATION -> R.string.document_kind_registration
        DocumentKind.INSURANCE -> R.string.document_kind_insurance
        DocumentKind.WARRANTY -> R.string.document_kind_warranty
        DocumentKind.INSPECTION_REPORT -> R.string.document_kind_inspection_report
        DocumentKind.MANUAL -> R.string.document_kind_manual
        DocumentKind.OTHER -> R.string.document_kind_other
    }

/** Symbol der Fahrzeugdokumentart. */
@get:DrawableRes
val DocumentKind.iconRes: Int
    get() = when (this) {
        DocumentKind.REGISTRATION -> R.drawable.ic_directions_car
        DocumentKind.INSURANCE -> R.drawable.ic_description
        DocumentKind.WARRANTY -> R.drawable.ic_description
        DocumentKind.INSPECTION_REPORT -> R.drawable.ic_check
        DocumentKind.MANUAL -> R.drawable.ic_book
        DocumentKind.OTHER -> R.drawable.ic_description
    }

/** Anzeigetext einer Erinnerung, z. B. „HU (TÜV) fällig in 12 Tagen (1. Nov. 2026)". Bei [Reminder.label] (Dokumenttitel) steht er statt der Erinnerungsart. */
@Composable
fun Reminder.text(today: LocalDate, locale: Locale): String {
    val kindLabel = label ?: stringResource(kind.labelRes)
    val date = formatDate(dueDate, locale)
    return if (overdue) {
        stringResource(R.string.reminder_overdue, kindLabel, date)
    } else {
        val days = java.time.temporal.ChronoUnit.DAYS.between(today, dueDate).toInt()
        pluralStringResource(R.plurals.reminder_due_soon, days, kindLabel, days, date)
    }
}

/** Anzeigename der Stationsart; auch Fallback-Überschrift, wenn [app.restvolt.camperlog.domain.Station.name] leer ist. */
@get:StringRes
val StationType.labelRes: Int
    get() = when (this) {
        StationType.OVERNIGHT -> R.string.station_type_overnight
        StationType.SUPPLY -> R.string.station_type_supply
        StationType.FUEL -> R.string.station_type_fuel
        StationType.TOLL -> R.string.station_type_toll
        StationType.SIGHT -> R.string.station_type_sight
        StationType.FOOD -> R.string.station_type_food
        StationType.FERRY -> R.string.station_type_ferry
        StationType.OTHER -> R.string.station_type_other
    }

/** Symbol der Stationsart, amtliche Material-Symbols-Pfaddaten auf das 24-Einheiten-Raster skaliert. */
@get:DrawableRes
val StationType.iconRes: Int
    get() = when (this) {
        StationType.OVERNIGHT -> R.drawable.ic_bed
        StationType.SUPPLY -> R.drawable.ic_rv_hookup
        StationType.FUEL -> R.drawable.ic_local_gas_station
        StationType.TOLL -> R.drawable.ic_toll
        StationType.SIGHT -> R.drawable.ic_photo_camera
        StationType.FOOD -> R.drawable.ic_restaurant
        StationType.FERRY -> R.drawable.ic_directions_boat
        StationType.OTHER -> R.drawable.ic_place
    }

/** Anzeigetext der Stromabrechnung. */
@get:StringRes
val ElectricityBilling.labelRes: Int
    get() = when (this) {
        ElectricityBilling.NONE -> R.string.electricity_billing_none
        ElectricityBilling.INCLUDED -> R.string.electricity_billing_included
        ElectricityBilling.FLAT_PER_NIGHT -> R.string.electricity_billing_flat_per_night
        ElectricityBilling.FLAT_PER_STAY -> R.string.electricity_billing_flat_per_stay
        ElectricityBilling.METERED -> R.string.electricity_billing_metered
        ElectricityBilling.BASE_PLUS_METERED -> R.string.electricity_billing_base_plus_metered
        ElectricityBilling.COIN -> R.string.electricity_billing_coin
    }

/** Anzeigetext der Maut-Art. */
@get:StringRes
val TollKind.labelRes: Int
    get() = when (this) {
        TollKind.MOTORWAY -> R.string.toll_kind_motorway
        TollKind.TUNNEL -> R.string.toll_kind_tunnel
        TollKind.BRIDGE -> R.string.toll_kind_bridge
        TollKind.VIGNETTE -> R.string.toll_kind_vignette
        TollKind.OTHER -> R.string.toll_kind_other
    }

/** Anzeigetext der vor Ort genutzten Versorgung. */
@get:StringRes
val StationService.labelRes: Int
    get() = when (this) {
        StationService.FRESH_WATER -> R.string.station_service_fresh_water
        StationService.GREY_WATER -> R.string.station_service_grey_water
        StationService.CASSETTE -> R.string.station_service_cassette
        StationService.GAS -> R.string.station_service_gas
        StationService.DIESEL -> R.string.station_service_diesel
        StationService.PETROL -> R.string.station_service_petrol
        StationService.ADBLUE -> R.string.station_service_adblue
        StationService.LPG -> R.string.station_service_lpg
        StationService.ELECTRICITY -> R.string.station_service_electricity
    }

/** Anzeigetext der Platzart einer Übernachtungsstation. */
@get:StringRes
val SiteKind.labelRes: Int
    get() = when (this) {
        SiteKind.CAMPSITE -> R.string.site_kind_campsite
        SiteKind.MOTORHOME_AREA -> R.string.site_kind_motorhome_area
        SiteKind.WILD -> R.string.site_kind_wild
        SiteKind.HOTEL -> R.string.site_kind_hotel
        SiteKind.VACATION_RENTAL -> R.string.site_kind_vacation_rental
        SiteKind.HOSTEL -> R.string.site_kind_hostel
    }

/** Anzeigetext der Verpflegungsstufe einer Hotel-/Ferienwohnungs-/Hostel-Übernachtung. */
@get:StringRes
val BoardType.labelRes: Int
    get() = when (this) {
        BoardType.NONE -> R.string.board_type_none
        BoardType.BREAKFAST -> R.string.board_type_breakfast
        BoardType.HALF_BOARD -> R.string.board_type_half_board
        BoardType.FULL_BOARD -> R.string.board_type_full_board
    }

/** Anzeigetext eines Ausstattungsmerkmals einer Hotel-/Ferienwohnungs-/Hostel-Übernachtung. */
@get:StringRes
val LodgingAmenity.labelRes: Int
    get() = when (this) {
        LodgingAmenity.POOL -> R.string.lodging_amenity_pool
        LodgingAmenity.SAUNA -> R.string.lodging_amenity_sauna
        LodgingAmenity.FITNESS_ROOM -> R.string.lodging_amenity_fitness_room
        LodgingAmenity.WELLNESS -> R.string.lodging_amenity_wellness
        LodgingAmenity.PRIVATE_BATHROOM -> R.string.lodging_amenity_private_bathroom
        LodgingAmenity.AIR_CONDITIONING -> R.string.lodging_amenity_air_conditioning
        LodgingAmenity.FRIDGE -> R.string.lodging_amenity_fridge
        LodgingAmenity.MINIBAR -> R.string.lodging_amenity_minibar
        LodgingAmenity.BALCONY -> R.string.lodging_amenity_balcony
        LodgingAmenity.SAFE -> R.string.lodging_amenity_safe
        LodgingAmenity.PARKING -> R.string.lodging_amenity_parking
        LodgingAmenity.EV_CHARGING -> R.string.lodging_amenity_ev_charging
        LodgingAmenity.BIKE_RENTAL -> R.string.lodging_amenity_bike_rental
        LodgingAmenity.RECEPTION_24_7 -> R.string.lodging_amenity_reception_24_7
        LodgingAmenity.RESTAURANT -> R.string.lodging_amenity_restaurant
        LodgingAmenity.LAUNDRY_SERVICE -> R.string.lodging_amenity_laundry_service
        LodgingAmenity.ELEVATOR -> R.string.lodging_amenity_elevator
        LodgingAmenity.PETS_ALLOWED -> R.string.lodging_amenity_pets_allowed
        LodgingAmenity.NON_SMOKING -> R.string.lodging_amenity_non_smoking
        LodgingAmenity.SKI_ROOM -> R.string.lodging_amenity_ski_room
    }

/** Anzeigetext einer bekannten OSM-Kategorie der Ortssuche. */
@get:StringRes
val PlaceCategoryKind.labelRes: Int
    get() = when (this) {
        PlaceCategoryKind.CAMP_SITE -> R.string.place_category_camp_site
        PlaceCategoryKind.CARAVAN_SITE -> R.string.place_category_caravan_site
        PlaceCategoryKind.HOTEL -> R.string.place_category_hotel
        PlaceCategoryKind.GUEST_HOUSE -> R.string.place_category_guest_house
        PlaceCategoryKind.MOTEL -> R.string.place_category_motel
        PlaceCategoryKind.HOSTEL -> R.string.place_category_hostel
        PlaceCategoryKind.ALPINE_HUT -> R.string.place_category_alpine_hut
        PlaceCategoryKind.VIEWPOINT -> R.string.place_category_viewpoint
        PlaceCategoryKind.PICNIC_SITE -> R.string.place_category_picnic_site
        PlaceCategoryKind.FUEL -> R.string.place_category_fuel
        PlaceCategoryKind.RESTAURANT -> R.string.place_category_restaurant
        PlaceCategoryKind.CAFE -> R.string.place_category_cafe
        PlaceCategoryKind.FAST_FOOD -> R.string.place_category_fast_food
        PlaceCategoryKind.PARKING -> R.string.place_category_parking
        PlaceCategoryKind.TOILETS -> R.string.place_category_toilets
        PlaceCategoryKind.DRINKING_WATER -> R.string.place_category_drinking_water
        PlaceCategoryKind.BANK -> R.string.place_category_bank
        PlaceCategoryKind.PHARMACY -> R.string.place_category_pharmacy
        PlaceCategoryKind.HOSPITAL -> R.string.place_category_hospital
        PlaceCategoryKind.FIRE_STATION -> R.string.place_category_fire_station
        PlaceCategoryKind.POLICE -> R.string.place_category_police
        PlaceCategoryKind.SUPERMARKET -> R.string.place_category_supermarket
        PlaceCategoryKind.BAKERY -> R.string.place_category_bakery
        PlaceCategoryKind.CONVENIENCE -> R.string.place_category_convenience
        PlaceCategoryKind.PEAK -> R.string.place_category_peak
        PlaceCategoryKind.BEACH -> R.string.place_category_beach
        PlaceCategoryKind.CASTLE -> R.string.place_category_castle
        PlaceCategoryKind.MONUMENT -> R.string.place_category_monument
        PlaceCategoryKind.RUINS -> R.string.place_category_ruins
        PlaceCategoryKind.CITY -> R.string.place_category_city
        PlaceCategoryKind.TOWN -> R.string.place_category_town
        PlaceCategoryKind.VILLAGE -> R.string.place_category_village
        PlaceCategoryKind.HAMLET -> R.string.place_category_hamlet
        PlaceCategoryKind.SUBURB -> R.string.place_category_suburb
    }

/** Bezeichnung des Formularfelds, z. B. für die Fehlerzusammenfassung. */
@get:StringRes
val StationField.labelRes: Int
    get() = when (this) {
        StationField.DATE -> R.string.field_date
        StationField.COORDINATES -> R.string.field_coordinates
        StationField.NIGHTS -> R.string.field_nights
        StationField.NAME -> R.string.field_name
        StationField.PLACE -> R.string.field_place
        StationField.NOTES -> R.string.field_notes
        StationField.MAP_LINK -> R.string.field_coordinates
        StationField.SERVICES -> R.string.station_section_used_here
        StationField.ELECTRICITY -> R.string.field_electricity
        StationField.WIFI_COST -> R.string.field_wifi_cost
        StationField.FUEL_LITERS -> R.string.field_fuel_liters
        StationField.TOLL_COUNTRY -> R.string.field_toll_country
        StationField.TOLL_VALID_UNTIL -> R.string.field_toll_valid_until
        StationField.PAYMENT_METHOD -> R.string.field_payment_method
        StationField.FERRY_BOOKING_REFERENCE -> R.string.field_ferry_booking_reference
        StationField.COST -> R.string.field_cost
        StationField.ODOMETER_KM -> R.string.field_odometer_km
        StationField.MANUAL_TEMPERATURE -> R.string.field_manual_temperature
        StationField.LINK -> R.string.field_link
    }

/** Fehlermeldung zu [this] am Feld [field]; der Betrag von [StationError.AMOUNT_TOO_LARGE] braucht die Währung der Kostenzeile, siehe [StationCostFields]. */
@StringRes
fun StationError.messageRes(field: StationField): Int = when (this) {
    StationError.REQUIRED -> R.string.error_date_required
    StationError.INVALID_NUMBER -> R.string.error_invalid_number
    StationError.NEGATIVE_NUMBER -> R.string.error_negative_number
    StationError.TOO_SMALL -> R.string.error_nights_too_small
    StationError.COORDINATES_INCOMPLETE -> R.string.error_coordinates_incomplete
    StationError.COORDINATES_OUT_OF_RANGE -> R.string.error_coordinates_out_of_range
    StationError.TOO_LONG -> R.string.error_text_too_long
    StationError.NOT_A_WEB_LINK -> R.string.error_not_a_web_link
    StationError.FUTURE_DATE -> R.string.error_station_service_future_date
    StationError.INVALID_COUNTRY -> R.string.error_invalid_country
    StationError.END_BEFORE_START -> R.string.error_end_before_start
    StationError.AMOUNT_TOO_LARGE -> R.string.error_amount_too_large
}

/** Anzeigename der Kostenkategorie einer Station. */
@get:StringRes
val CostCategory.labelRes: Int
    get() = when (this) {
        CostCategory.PITCH -> R.string.cost_category_pitch
        CostCategory.ELECTRICITY -> R.string.cost_category_electricity
        CostCategory.WIFI -> R.string.cost_category_wifi
        CostCategory.SUPPLY -> R.string.cost_category_supply
        CostCategory.FUEL -> R.string.cost_category_fuel
        CostCategory.TOLL -> R.string.cost_category_toll
        CostCategory.FERRY -> R.string.cost_category_ferry
        CostCategory.FOOD -> R.string.cost_category_food
        CostCategory.OTHER -> R.string.cost_category_other
    }

/** Symbol der Kostenkategorie, amtliche Material-Symbols-Pfaddaten auf das 24-Einheiten-Raster skaliert. */
@get:DrawableRes
val CostCategory.iconRes: Int
    get() = when (this) {
        CostCategory.PITCH -> R.drawable.ic_bed
        CostCategory.ELECTRICITY -> R.drawable.ic_bolt
        CostCategory.WIFI -> R.drawable.ic_wifi
        CostCategory.SUPPLY -> R.drawable.ic_rv_hookup
        CostCategory.FUEL -> R.drawable.ic_local_gas_station
        CostCategory.TOLL -> R.drawable.ic_toll
        CostCategory.FERRY -> R.drawable.ic_directions_boat
        CostCategory.FOOD -> R.drawable.ic_restaurant
        CostCategory.OTHER -> R.drawable.ic_place
    }

/** Text der "Station gespeichert"-Snackbar: Grundtext, ergänzt um die ins Bordbuch eingetragenen Dienste. */
fun stationSavedText(resources: android.content.res.Resources, loggedServices: Set<StationService>): String {
    if (loggedServices.isEmpty()) return resources.getString(R.string.station_saved)
    val names = loggedServices.sortedBy { it.ordinal }.joinToString(", ") { resources.getString(it.labelRes) }
    return resources.getString(R.string.station_saved_with_log, names)
}

/** Anzeigetext der Wetterlage. */
@get:StringRes
val WeatherCondition.labelRes: Int
    get() = when (this) {
        WeatherCondition.CLEAR -> R.string.weather_condition_clear
        WeatherCondition.PARTLY_CLOUDY -> R.string.weather_condition_partly_cloudy
        WeatherCondition.OVERCAST -> R.string.weather_condition_overcast
        WeatherCondition.FOG -> R.string.weather_condition_fog
        WeatherCondition.RAIN -> R.string.weather_condition_rain
        WeatherCondition.FREEZING_RAIN -> R.string.weather_condition_freezing_rain
        WeatherCondition.SNOW -> R.string.weather_condition_snow
        WeatherCondition.THUNDERSTORM -> R.string.weather_condition_thunderstorm
    }

/** Symbol der Wetterlage, amtliche Material-Symbols-Pfaddaten auf das 24-Einheiten-Raster skaliert. */
@get:DrawableRes
val WeatherCondition.iconRes: Int
    get() = when (this) {
        WeatherCondition.CLEAR -> R.drawable.ic_clear_day
        WeatherCondition.PARTLY_CLOUDY -> R.drawable.ic_partly_cloudy_day
        WeatherCondition.OVERCAST -> R.drawable.ic_cloudy
        WeatherCondition.FOG -> R.drawable.ic_foggy
        WeatherCondition.RAIN -> R.drawable.ic_rainy
        WeatherCondition.FREEZING_RAIN -> R.drawable.ic_weather_mix
        WeatherCondition.SNOW -> R.drawable.ic_weather_snowy
        WeatherCondition.THUNDERSTORM -> R.drawable.ic_thunderstorm
    }

/** Anzeigetext der Windrichtung. */
@get:StringRes
val CompassDirection.labelRes: Int
    get() = when (this) {
        CompassDirection.N -> R.string.wind_direction_n
        CompassDirection.NE -> R.string.wind_direction_ne
        CompassDirection.E -> R.string.wind_direction_e
        CompassDirection.SE -> R.string.wind_direction_se
        CompassDirection.S -> R.string.wind_direction_s
        CompassDirection.SW -> R.string.wind_direction_sw
        CompassDirection.W -> R.string.wind_direction_w
        CompassDirection.NW -> R.string.wind_direction_nw
    }

/**
 * Sprechform von Koordinaten für TalkBack, z. B. „68,0912 Grad Nord, 13,1023 Grad Ost, Genauigkeit
 * 8 Meter"; [accuracyM] wird nur bei einer GPS-Herkunft mitgesprochen.
 */
@Composable
fun coordinatesContentDescription(latitude: Double, longitude: Double, accuracyM: Int?, locale: Locale): String {
    val latValue = app.restvolt.camperlog.domain.formatDegrees(kotlin.math.abs(latitude), locale)
    val lonValue = app.restvolt.camperlog.domain.formatDegrees(kotlin.math.abs(longitude), locale)
    val latDirection = stringResource(if (latitude < 0) R.string.direction_south else R.string.direction_north)
    val lonDirection = stringResource(if (longitude < 0) R.string.direction_west else R.string.direction_east)
    val base = stringResource(R.string.station_coordinates_description, latValue, latDirection, lonValue, lonDirection)
    return if (accuracyM != null) {
        "$base, ${pluralStringResource(R.plurals.station_coordinates_accuracy, accuracyM, accuracyM)}"
    } else {
        base
    }
}

/** Anzeigetext einer Beladungskategorie. */
@get:StringRes
val LoadCategory.labelRes: Int
    get() = when (this) {
        LoadCategory.FIXTURE -> R.string.load_category_fixture
        LoadCategory.EQUIPMENT -> R.string.load_category_equipment
        LoadCategory.SUPPLIES -> R.string.load_category_supplies
        LoadCategory.PERSON -> R.string.load_category_person
        LoadCategory.OTHER -> R.string.load_category_other
    }

/** Anzeigetext einer Tankart im Beladungsplaner. */
@get:StringRes
val LoadTankKind.labelRes: Int
    get() = when (this) {
        LoadTankKind.FUEL -> R.string.field_fuel_tank
        LoadTankKind.ADBLUE -> R.string.field_ad_blue_tank
        LoadTankKind.FRESH_WATER -> R.string.field_fresh_water_tank
        LoadTankKind.BOILER -> R.string.field_boiler
        LoadTankKind.GREY_WATER -> R.string.field_grey_water_tank
        LoadTankKind.CASSETTE -> R.string.field_cassette
    }

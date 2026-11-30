package com.theodoipin.app.data.local.db

import androidx.room.TypeConverter
import com.theodoipin.app.domain.model.AlertType
import com.theodoipin.app.domain.model.ChargeSource
import com.theodoipin.app.domain.model.GapReason

class PinDbConverters {

    @TypeConverter
    fun fromChargeSource(value: ChargeSource): String = value.name

    @TypeConverter
    fun toChargeSource(value: String): ChargeSource {
        return ChargeSource.entries.firstOrNull { it.name == value } ?: ChargeSource.UNKNOWN
    }

    @TypeConverter
    fun fromGapReason(value: GapReason): String = value.name

    @TypeConverter
    fun toGapReason(value: String): GapReason {
        return GapReason.entries.firstOrNull { it.name == value } ?: GapReason.KILLED_OR_STOPPED
    }

    @TypeConverter
    fun fromAlertType(value: AlertType): String = value.name

    @TypeConverter
    fun toAlertType(value: String): AlertType {
        return AlertType.entries.firstOrNull { it.name == value } ?: AlertType.LOW_BATTERY
    }
}

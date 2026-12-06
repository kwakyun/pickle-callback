package com.picklecallback.data.local.db.mapper

import com.picklecallback.data.local.db.entity.ActiveScheduleEntity
import com.picklecallback.data.local.db.entity.CallbackLogEntity
import com.picklecallback.data.local.db.entity.ExcludedNumberEntity
import com.picklecallback.model.ActiveSchedule
import com.picklecallback.model.CallbackLog
import com.picklecallback.model.CallbackStatus
import com.picklecallback.model.ExcludedNumber

fun CallbackLogEntity.toDomain(): CallbackLog =
    CallbackLog(
        id = id,
        callLogId = callLogId,
        maskedNumber = maskedNumber,
        occurredAt = occurredAt,
        status = CallbackStatus.entries.firstOrNull { it.name == status } ?: CallbackStatus.FAILED,
        reason = reason,
        createdAt = createdAt,
    )

fun CallbackLog.toEntity(): CallbackLogEntity =
    CallbackLogEntity(
        id = id,
        callLogId = callLogId,
        maskedNumber = maskedNumber,
        occurredAt = occurredAt,
        status = status.name,
        reason = reason,
        createdAt = createdAt,
    )

fun ActiveScheduleEntity.toDomain(): ActiveSchedule =
    ActiveSchedule(
        id = id,
        label = label,
        daysOfWeekMask = daysOfWeekMask,
        startMinute = startMinute,
        endMinute = endMinute,
        enabled = enabled,
    )

fun ActiveSchedule.toEntity(): ActiveScheduleEntity =
    ActiveScheduleEntity(
        id = id,
        label = label,
        daysOfWeekMask = daysOfWeekMask,
        startMinute = startMinute,
        endMinute = endMinute,
        enabled = enabled,
    )

fun ExcludedNumberEntity.toDomain(): ExcludedNumber =
    ExcludedNumber(
        id = id,
        normalizedNumber = normalizedNumber,
        memo = memo,
        createdAt = createdAt,
    )

fun ExcludedNumber.toEntity(): ExcludedNumberEntity =
    ExcludedNumberEntity(
        id = id,
        normalizedNumber = normalizedNumber,
        memo = memo,
        createdAt = createdAt,
    )

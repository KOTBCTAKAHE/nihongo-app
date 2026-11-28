package com.nihongo.app.util

import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Источник времени (подменяется в тестах). */
interface TimeProvider {
    fun now(): Long
    fun today(): LocalDate
    fun zone(): ZoneId
    fun startOfToday(): Long = today().atStartOfDay(zone()).toInstant().toEpochMilli()
}

@Singleton
class SystemTimeProvider @Inject constructor() : TimeProvider {
    override fun now(): Long = System.currentTimeMillis()
    override fun zone(): ZoneId = ZoneId.systemDefault()
    override fun today(): LocalDate = LocalDate.now(zone())
}

package com.cocplus.model

data class TimerRecord(
    val id: String,
    val name: String,
    val category: TimerCategory,
    val rawText: String,
    val durationSeconds: Long,
    val endAtMillis: Long,
    val source: TimerSource,
    val status: RecordStatus = RecordStatus.ACTIVE,
    val reminderEnabled: Boolean = true,
    val leadTimesMinutes: List<Int> = listOf(0),
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis(),
) {
    val remainingSeconds: Long
        get() = ((endAtMillis - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
}

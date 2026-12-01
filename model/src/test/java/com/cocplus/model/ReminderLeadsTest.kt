package com.cocplus.model

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderLeadsTest {

    @Test
    fun leadOptionsAreSharedContract() {
        assertEquals(listOf(0, 5, 15), ReminderLeads.minutes)
        assertEquals(ReminderLeads.minutes.size, ReminderLeads.minutes.distinct().size)
    }
}

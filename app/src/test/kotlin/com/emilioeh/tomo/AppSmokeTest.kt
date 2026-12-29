package com.emilioeh.tomo

import kotlin.test.Test
import kotlin.test.assertEquals

class AppSmokeTest {
    @Test
    fun packageNameMatchesApplicationId() {
        assertEquals("com.emilioeh.tomo", MainActivity::class.java.`package`?.name)
    }
}

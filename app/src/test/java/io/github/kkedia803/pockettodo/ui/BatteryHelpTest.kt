package io.github.kkedia803.pockettodo.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryHelpTest {
    @Test fun knownMakersGetTheirOwnPage() {
        assertEquals("https://dontkillmyapp.com/oneplus", batteryHelpUrl("OnePlus"))
        assertEquals("https://dontkillmyapp.com/samsung", batteryHelpUrl("samsung"))
        assertEquals("https://dontkillmyapp.com/xiaomi", batteryHelpUrl("Xiaomi"))
    }

    @Test fun unknownMakersGetTheFrontPage() {
        assertEquals("https://dontkillmyapp.com/", batteryHelpUrl("Fairphone"))
        assertEquals("https://dontkillmyapp.com/", batteryHelpUrl(""))
    }
}

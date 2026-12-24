package io.github.toyota32k.secureCamera

import io.github.toyota32k.secureCamera.settings.SlotIndex
import io.github.toyota32k.secureCamera.settings.SlotInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotInfoTest {
    private fun nameOf(index: SlotIndex, name: String?) = SlotInfo(index, name, inUse = true, sync = true, secure = true).safeSlotName

    @Test
    fun safeSlotName() {
        assertEquals("Family", nameOf(SlotIndex.DEFAULT, "Family"))
        assertEquals("Default", nameOf(SlotIndex.DEFAULT, ""))
        assertEquals("Default", nameOf(SlotIndex.DEFAULT, null))
        assertEquals("Slot-2", nameOf(SlotIndex.SLOT2, " "))
    }
}

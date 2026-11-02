package io.github.expressivevulcan.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRoleTest {

    @Test
    fun pupilLoginIsNotAParent() {
        assertEquals(false, isParent("Uczen"))
        assertEquals(false, isParent("uczen"))
    }

    @Test
    fun guardianLoginIsAParent() {
        assertEquals(true, isParent("Opiekun"))
        assertEquals(true, isParent("opiekun"))
        assertEquals(true, isParent(" Opiekun "))
        assertEquals(false, isParent(" Uczen\t"))
    }

    @Test
    fun unknownRoleStaysUnknown() {
        assertNull(isParent(null))
    }
}

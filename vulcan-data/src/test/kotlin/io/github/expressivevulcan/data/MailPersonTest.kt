package io.github.expressivevulcan.data

import io.github.expressivevulcan.hebe.MailAddress
import org.junit.Assert.assertEquals
import org.junit.Test

class MailPersonTest {

    private fun person(name: String) = MailAddress("key", name).person()

    @Test
    fun `drops the code, role and school from a teacher`() {
        assertEquals(MailPerson("Anna Kowalska", MailRole.Staff, code = "AK"), person("KOWALSKA ANNA [AK] - P - (ZSŁ)"))
        assertEquals(MailPerson("Łucja Żak-Nowak", MailRole.Staff, code = "Ż7"), person("ŻAK-NOWAK  ŁUCJA [Ż7] - P - (ZSŁ)"))
    }

    @Test
    fun `reads pupils and parents`() {
        assertEquals(MailPerson("Jan Nowak", MailRole.Pupil), person("Nowak Jan - U - (ZSŁ)"))
        assertEquals(MailPerson("Ewa Nowak", MailRole.Parent, "Jan Nowak"), person("Nowak Ewa - R - Nowak Jan - (ZSŁ)"))
    }

    @Test
    fun `leaves alone what is not in the register's shape`() {
        assertEquals(MailPerson("Anna Kowalska", null), person("Anna Kowalska"))
        assertEquals("Sekretariat", person("Sekretariat (ZSŁ)").name)
        assertEquals("van der Berg Anna", person("van der Berg Anna [VB] - P - (ZSŁ)").name)
        assertEquals("[AK]", person("[AK]").name)
    }
}

package cl.duoc.sabaterreno.domain

import cl.duoc.sabaterreno.domain.validation.AgendaValidator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgendaValidatorTest {

    @Test
    fun `un titulo muy corto se rechaza`() {
        assertEquals("Escribe al menos 3 letras.", AgendaValidator.errorTitulo("  ab "))
        assertEquals("Escribe al menos 3 letras.", AgendaValidator.errorTitulo(""))
    }

    @Test
    fun `un titulo razonable pasa`() {
        assertNull(AgendaValidator.errorTitulo("Limpieza LPR"))
    }

    @Test
    fun `sin parking elegido se avisa`() {
        assertEquals("Elige el estacionamiento.", AgendaValidator.errorParking(null))
        assertEquals("Elige el estacionamiento.", AgendaValidator.errorParking(" "))
        assertNull(AgendaValidator.errorParking("plaza-italia"))
    }
}

package cl.duoc.sabaterreno.data.local

import cl.duoc.sabaterreno.domain.model.CatalogoFallas
import cl.duoc.sabaterreno.domain.model.TipoEquipo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Catálogos y guías de contingencia.
 *
 * Es contenido, no algoritmo, pero su integridad importa: una guía sin pasos o
 * sin criterio de escalamiento deja al operador de turno sin saber qué hacer,
 * y un tipo de equipo sin fallas asociadas hace imposible reportar.
 */
class CatalogosTest {

    @Test
    fun `cada equipo de la dotacion tiene identificador unico`() {
        val ids = Catalogo.equipos.map { it.id }

        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun `la dotacion cubre los cuatro tipos de equipo del negocio`() {
        val tipos = Catalogo.equipos.map { it.tipo }.distinct()

        assertEquals(TipoEquipo.entries.size, tipos.size)
    }

    @Test
    fun `se encuentra un equipo por su identificador`() {
        assertNotNull(Catalogo.equipo("lpr"))
        assertEquals(TipoEquipo.LPR, Catalogo.equipo("lpr")?.tipo)
    }

    @Test
    fun `un identificador que no existe no devuelve un equipo cualquiera`() {
        assertNull(Catalogo.equipo("no-existe"))
        assertNull(Catalogo.equipo(""))
    }

    @Test
    fun `cada item de la pauta tiene etiqueta y titulo`() {
        assertTrue(Catalogo.itemsPauta.isNotEmpty())
        Catalogo.itemsPauta.forEach { item ->
            assertTrue(item.id.isNotBlank())
            assertTrue(item.etiqueta.isNotBlank())
            assertTrue(item.titulo.isNotBlank())
        }
    }

    @Test
    fun `los items de la pauta no se repiten`() {
        val ids = Catalogo.itemsPauta.map { it.id }

        assertEquals(ids.size, ids.distinct().size)
    }

    /* --------------------------- Catálogo de fallas ----------------------- */

    @Test
    fun `cada tipo de equipo ofrece fallas para reportar`() {
        TipoEquipo.entries.forEach { tipo ->
            assertTrue(
                "El tipo $tipo no tiene fallas en el catálogo",
                CatalogoFallas.para(tipo).isNotEmpty()
            )
        }
    }

    @Test
    fun `cada tipo de equipo incluye la opcion de otra falla`() {
        // Sin una salida abierta, una falla no prevista no se puede reportar.
        TipoEquipo.entries.forEach { tipo ->
            assertTrue(CatalogoFallas.para(tipo).any { it.contains("Otra falla") })
        }
    }

    @Test
    fun `las fallas de un cajero hablan de dinero y boletas`() {
        val fallas = CatalogoFallas.para(TipoEquipo.CAJERO)

        assertTrue(fallas.any { it.contains("billetes", ignoreCase = true) })
    }

    /* ------------------------ Guías de contingencia ----------------------- */

    @Test
    fun `hay guias de contingencia cargadas`() {
        assertTrue(Guias.todas.isNotEmpty())
    }

    @Test
    fun `cada guia tiene titulo, pasos y criterio de escalamiento`() {
        Guias.todas.forEach { guia ->
            assertTrue(guia.titulo.isNotBlank())
            assertTrue("La guía «${guia.titulo}» no tiene pasos", guia.pasos.isNotEmpty())
            assertTrue(
                "La guía «${guia.titulo}» no dice cuándo escalar",
                guia.escalamiento.isNotBlank()
            )
        }
    }

    @Test
    fun `ningun paso de una guia queda en blanco`() {
        Guias.todas.forEach { guia ->
            guia.pasos.forEach { paso -> assertTrue(paso.isNotBlank()) }
        }
    }

    @Test
    fun `los titulos de las guias no se repiten`() {
        val titulos = Guias.todas.map { it.titulo }

        assertEquals(titulos.size, titulos.distinct().size)
    }
}

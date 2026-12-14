package com.catapult.cucharon.extraer

import com.catapult.cucharon.importar.BuscadorWeb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategorizadorTest {

    @Test
    fun porTitulo() {
        assertEquals("Postres", Categorizador.adivinar("Tarta de queso sin horno", emptyList()))
        assertEquals("Pasta y arroz", Categorizador.adivinar("Espaguetis a la carbonara", emptyList()))
        assertEquals("Carnes", Categorizador.adivinar("Pollo al ajillo", emptyList()))
        assertEquals("Huevos", Categorizador.adivinar("Tortilla de patatas jugosa", emptyList()))
        assertEquals("Pescados y marisco", Categorizador.adivinar("Salmón al horno con limón", emptyList()))
        assertEquals("Masas y panes", Categorizador.adivinar("Pan casero en 5 minutos", emptyList()))
    }

    @Test
    fun porIngredientes() {
        assertEquals("Postres", Categorizador.adivinar("Lo más rico del mundo", listOf("200 g de azúcar", "100 g de chocolate", "3 huevos")))
        assertEquals("Pescados y marisco", Categorizador.adivinar("Cena rápida", listOf("2 lomos de merluza", "Ajo", "Perejil")))
        assertNull(Categorizador.adivinar("Mi receta", listOf("Sal")))
    }

    @Test
    fun mismoPlato() {
        assertTrue(BuscadorWeb.mismoPlato("Tortilla de patatas jugosa", "Tortilla de patatas con cebolla"))
        assertFalse(BuscadorWeb.mismoPlato("Tortilla de patatas", "Bizcocho de yogur"))
    }
}

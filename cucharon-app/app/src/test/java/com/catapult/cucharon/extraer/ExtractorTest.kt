package com.catapult.cucharon.extraer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExtractorTest {

    @Test
    fun descripcionConApartados() {
        val texto = """
            Bizcocho de yogur esponjoso 🍰 #receta #bizcocho
            
            🛒 INGREDIENTES:
            🥚 3 huevos
            - 1 yogur natural
            • 200 g de harina
            1 sobre de levadura
            Aceite de oliva al gusto
            
            👩‍🍳 PREPARACIÓN:
            1. Precalienta el horno a 180 grados.
            2. Bate los huevos con el azúcar hasta que blanqueen.
            3️⃣ Añade el yogur, el aceite y la harina tamizada con la levadura.
            
            Sígueme en Instagram @cocinillas
        """.trimIndent()
        val e = Extractor.deTextoEscrito(texto)
        assertEquals(listOf("3 huevos", "1 yogur natural", "200 g de harina", "1 sobre de levadura", "Aceite de oliva al gusto"), e.ingredientes)
        assertEquals(3, e.pasos.size)
        assertTrue(e.pasos[0].startsWith("Precalienta"))
        assertTrue(e.pasos[2].startsWith("Añade"))
        assertTrue(e.completa)
    }

    @Test
    fun ingredientesEnUnaLinea() {
        val e = Extractor.deTextoEscrito("Ingredientes: 2 huevos, 100 ml de leche, sal\nPreparación: Bate todo y cuaja la tortilla en la sartén.")
        assertEquals(listOf("2 huevos", "100 ml de leche", "Sal"), e.ingredientes)
        assertEquals(1, e.pasos.size)
    }

    @Test
    fun sinApartados() {
        val texto = """
            La mejor tortilla de patatas
            4 patatas medianas
            6 huevos
            1 cebolla
            Pela y corta las patatas en láminas finas.
            Fríe las patatas con la cebolla a fuego lento.
            #tortilla #receta
        """.trimIndent()
        val e = Extractor.deTextoEscrito(texto)
        assertEquals(3, e.ingredientes.size)
        assertEquals(2, e.pasos.size)
    }

    @Test
    fun respuestaDeClaude() {
        val texto = """
            **TÍTULO:** Lentejas de la abuela
            RACIONES: 4 personas
            TIEMPO: 45 min
            INGREDIENTES:
            - 300 g de lentejas pardinas, lavadas
            - 1 chorizo
            PASOS:
            1. Pon las lentejas en la olla con agua fría.
            2. Añade el chorizo y cuece 40 minutos.
            NOTAS:
            Mejor de un día para otro.
        """.trimIndent()
        val e = Extractor.deTextoEscrito(texto)
        assertEquals("Lentejas de la abuela", e.titulo)
        assertEquals("4 personas", e.raciones)
        assertEquals("45 min", e.tiempo)
        assertEquals(listOf("300 g de lentejas pardinas, lavadas", "1 chorizo"), e.ingredientes)
        assertEquals(2, e.pasos.size)
        assertEquals("Mejor de un día para otro", e.notas)
    }

    @Test
    fun habla() {
        val segmentos = listOf(
            "hola chicos hoy vamos a hacer unas galletas",
            "necesitamos doscientos cincuenta gramos de harina dos huevos y cien gramos de azúcar",
            "primero batimos los huevos con el azúcar hasta que esté espumoso",
            "luego añadimos la harina poco a poco y una pizca de sal",
            "y después horneamos quince minutos a ciento ochenta grados",
        )
        val e = Extractor.deHabla(segmentos)
        assertTrue(e.ingredientes.toString(), "250 g de harina" in e.ingredientes)
        assertTrue(e.ingredientes.toString(), "2 huevos" in e.ingredientes)
        assertTrue(e.ingredientes.toString(), "100 g de azucar" in e.ingredientes || "100 g de azúcar" in e.ingredientes)
        assertTrue(e.ingredientes.toString(), e.ingredientes.any { it.startsWith("1 pizca de sal") })
        assertTrue(e.pasos.toString(), e.pasos.size >= 3)
    }

    @Test
    fun numerosEscritos() {
        fun n(s: String) = Texto.leerCantidad(Texto.palabras(s), 0)?.valor
        assertEquals(250.0, n("doscientos cincuenta"))
        assertEquals(35.0, n("treinta y cinco"))
        assertEquals(1500.0, n("mil quinientos"))
        assertEquals(0.5, n("medio"))
    }

    @Test
    fun tituloDeTikTok() {
        assertEquals("Pasta cremosa en 10 minutos", Extractor.limpiarTitulo("Pasta cremosa en 10 minutos 🍝 #pasta #recetasfaciles #fyp"))
    }
}

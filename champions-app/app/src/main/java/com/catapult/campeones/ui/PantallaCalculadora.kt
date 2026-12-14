package com.catapult.campeones.ui

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CatchingPokemon
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.catapult.campeones.datos.Calculadora
import com.catapult.campeones.datos.Campo
import com.catapult.campeones.datos.Champions
import com.catapult.campeones.datos.Clima
import com.catapult.campeones.datos.Datos
import com.catapult.campeones.datos.Equipos
import com.catapult.campeones.datos.Estado
import com.catapult.campeones.datos.Favoritos
import com.catapult.campeones.datos.Lado
import com.catapult.campeones.datos.Luchador
import com.catapult.campeones.datos.Miembro
import com.catapult.campeones.datos.Resultado
import com.catapult.campeones.datos.Seis
import com.catapult.campeones.datos.Stat
import com.catapult.campeones.datos.Terreno
import org.json.JSONObject

/** Un lado de la calculadora: el Pokémon con su set y cómo está en el combate. */
class LadoCalc {
    var miembro by mutableStateOf<Miembro?>(null)
    var mega by mutableStateOf(true)
    var subidas by mutableStateOf(Seis.CERO)
    var estado by mutableStateOf(Estado.SANO)
    var ps by mutableStateOf(100)
    var lado by mutableStateOf(Lado())

    fun copiarDe(o: LadoCalc) {
        miembro = o.miembro; mega = o.mega; subidas = o.subidas; estado = o.estado; ps = o.ps; lado = o.lado
    }
}

/** Todo lo de la calculadora. Los dos Pokémon se guardan para que sigan ahí al volver a abrir la app. */
class EstadoCalc {
    val lados = listOf(LadoCalc(), LadoCalc())
    var campo by mutableStateOf(Campo())

    fun intercambiar() {
        val tmp = LadoCalc().also { it.copiarDe(lados[0]) }
        lados[0].copiarDe(lados[1])
        lados[1].copiarDe(tmp)
    }

    fun guardar(ctx: Context) {
        val o = JSONObject()
        lados.forEachIndexed { i, l -> l.miembro?.let { o.put("m$i", Equipos.miembroAJson(it)) } }
        ctx.getSharedPreferences("calculadora", Context.MODE_PRIVATE).edit().putString("lados", o.toString()).apply()
    }

    fun cargar(ctx: Context, d: Datos) {
        val texto = ctx.getSharedPreferences("calculadora", Context.MODE_PRIVATE).getString("lados", null)
        if (texto != null) runCatching {
            val o = JSONObject(texto)
            lados.forEachIndexed { i, l -> o.optJSONObject("m$i")?.let { l.miembro = Equipos.miembroDe(it) } }
        }
        // La primera vez: dos Pokémon con su set más usado, para que se vea cómo funciona.
        lados.forEachIndexed { i, l ->
            if (l.miembro == null || d.pokemonDe(l.miembro!!) == null) {
                val p = d.pokemon.filter { d.sets[it.id].orEmpty().isNotEmpty() }.getOrNull(i) ?: d.pokemon.getOrNull(i) ?: return@forEachIndexed
                l.miembro = d.sets[p.id]?.firstOrNull()?.let { miembroDeSet(p, it, d) }
                    ?: Miembro(p.id, p.nombre, habilidad = p.habilidades.firstOrNull()?.nombre)
            }
        }
    }
}

/** El Pokémon de un lado tal y como entra en la fórmula (megaevolucionado si lleva su megapiedra). */
fun luchador(l: LadoCalc, d: Datos): Luchador? {
    val m = l.miembro ?: return null
    val p = d.pokemonDe(m) ?: return null
    val mega = if (l.mega) d.megaPara(p, m.objeto) else null
    return Luchador(
        nombre = mega?.nombre ?: p.nombre,
        tipos = mega?.tipos ?: p.tipos,
        stats = Champions.calcular(mega?.stats ?: p.stats, m.puntos, m.naturaleza),
        habilidad = mega?.habilidades?.firstOrNull()?.nombre ?: m.habilidad,
        objeto = m.objeto,
        subidas = l.subidas,
        estado = l.estado,
        psPorcentaje = l.ps,
        megaPiedra = d.objeto(m.objeto)?.megaPiedra == true,
        peso = mega?.peso ?: p.peso,
    )
}

private val nombresLado = listOf("Pokémon 1", "Pokémon 2")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaCalculadora(est: EstadoCalc, nav: Navegador, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    LaunchedEffect(Unit) { if (est.lados.any { it.miembro == null }) est.cargar(ctx, d) }
    LaunchedEffect(est.lados[0].miembro, est.lados[1].miembro) { est.guardar(ctx) }
    val l1 = luchador(est.lados[0], d)
    val l2 = luchador(est.lados[1], d)

    Pantalla(
        Parte.CALCULADORA.titulo, modifier, icono = Parte.CALCULADORA.icono,
        subtitulo = "Daño a nivel ${Champions.NIVEL}, con la fórmula de los juegos",
    ) { relleno ->
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = relleno.calculateTopPadding(), bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    TarjetaLado(0, est.lados[0], l1) { nav.abrir(Ruta.CalcLado(0)) }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        FilledTonalButton(onClick = { est.intercambiar() }, contentPadding = PaddingValues(horizontal = 14.dp)) {
                            Icon(Icons.Rounded.SwapVert, null, Modifier.size(18.dp)); Text("  Intercambiar")
                        }
                    }
                    TarjetaLado(1, est.lados[1], l2) { nav.abrir(Ruta.CalcLado(1)) }
                }
            }
            item {
                Desplegable("Campo", Icons.Rounded.Public, abierto = abiertoCampo.value, alCambiar = { abiertoCampo.value = it }) {
                    val c = est.campo
                    Text("Formato", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Pildora("Dobles", c.dobles) { est.campo = c.copy(dobles = true) }
                        Pildora("Individual", !c.dobles) { est.campo = c.copy(dobles = false) }
                    }
                    Text("Clima", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Clima.entries.forEach { k -> Pildora(k.nombre, c.clima == k) { est.campo = c.copy(clima = k) } }
                    }
                    Text("Campo", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(vertical = 4.dp)) {
                        Terreno.entries.forEach { k -> Pildora(k.nombre, c.terreno == k) { est.campo = c.copy(terreno = k) } }
                    }
                    TextoSecundario("Pantallas, Mano Amiga, críticos, cambios de stats, estado y PS: en cada Pokémon.")
                }
            }
            if (l1 != null && l2 != null) {
                item { BloqueResultados(nombresLado[0], est.lados[0], l1, est.lados[1], l2, est.campo, d) }
                item { BloqueResultados(nombresLado[1], est.lados[1], l2, est.lados[0], l1, est.campo, d) }
            }
            item {
                TextoSecundario(
                    "Calcula con la fórmula de la 9.ª generación (la de Showdown). Tiene en cuenta objetos, habilidades, " +
                        "clima, campos, pantallas, cambios de stats, el contacto y el peso. En los movimientos de varios golpes " +
                        "sale el daño de un solo golpe.",
                )
            }
        }
    }
}

/** Para que el desplegable del campo recuerde si estaba abierto al volver a la pestaña. */
private val abiertoCampo = mutableStateOf(true)

@Composable
private fun TarjetaLado(i: Int, l: LadoCalc, x: Luchador?, alPulsar: () -> Unit) {
    val d = LocalDatos.current
    val m = l.miembro
    val p = m?.let { d.pokemonDe(it) }
    Tarjeta(Modifier.fillMaxWidth(), alPulsar = alPulsar, relleno = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val sprite = (if (p != null && m != null && l.mega) d.megaPara(p, m.objeto)?.sprite else null) ?: p?.sprite
            Sprite(sprite, tam = 56.dp)
            Column(Modifier.weight(1f).padding(start = 10.dp)) {
                Text(nombresLado[i], fontSize = 11.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Text(x?.nombre ?: "Elegir Pokémon", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                if (x != null && m != null) {
                    FilaTipos(x.tipos, pequeno = true)
                    TextoSecundario(
                        listOfNotNull(m.objeto?.let { d.nombreObjeto(it) }, x.habilidad?.let { d.nombreHabilidad(it) }, d.nombreNaturaleza(m.naturaleza))
                            .joinToString(" · "),
                        maxLineas = 1,
                    )
                    val extras = buildList {
                        if (l.ps < 100) add("PS ${l.ps} %")
                        if (l.estado != Estado.SANO) add(l.estado.nombre)
                        Stat.entries.drop(1).forEach { s -> l.subidas[s].takeIf { it != 0 }?.let { add("${s.corto} ${if (it > 0) "+" else ""}$it") } }
                        if (l.lado.reflejo) add("Reflejo")
                        if (l.lado.pantallaLuz) add("Pantalla Luz")
                        if (l.lado.veloAurora) add("Velo Aurora")
                        if (l.lado.manoAmiga) add("Mano Amiga")
                        if (l.lado.amigaGuardia) add("Compiescolta")
                        if (l.lado.critico) add("Crítico")
                    }
                    if (extras.isNotEmpty()) Text(extras.joinToString(" · "), fontSize = 12.sp, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                if (x != null) {
                    Text("${x.psActual}/${x.psMax}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    TextoSecundario("PS")
                }
            }
        }
    }
}

@Composable
private fun BloqueResultados(
    nombre: String, la: LadoCalc, a: Luchador, ld: LadoCalc, def: Luchador, campo: Campo, d: Datos,
) {
    val movs = la.miembro?.movimientos.orEmpty()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Seccion("${a.nombre} → ${def.nombre}")
        if (movs.isEmpty()) TextoSecundario("$nombre no tiene movimientos: tócalo para elegirlos.")
        movs.forEach { mv ->
            val x = d.movimientos[mv] ?: return@forEach
            val r = Calculadora.calcular(a, def, mv, x, campo, la.lado, ld.lado)
            FilaResultado(mv, x.categoria, r)
        }
    }
}

@Composable
private fun FilaResultado(mv: String, categoria: String, r: Resultado?) {
    val d = LocalDatos.current
    var abierto by remember { mutableStateOf(false) }
    Tarjeta(Modifier.fillMaxWidth(), alPulsar = if (r != null) ({ abierto = !abierto }) else null, relleno = PaddingValues(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.nombreMovimiento(mv), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            val tipo = r?.tipo ?: d.movimientos[mv]?.tipo
            if (tipo != null) ChipTipo(tipo, pequeno = true)
        }
        when {
            categoria == "status" -> TextoSecundario("Movimiento de estado: no hace daño")
            r == null -> TextoSecundario("Su daño depende de algo que la app no sabe (lo que recibió antes, la amistad…)")
            else -> {
                val pMin = r.porcentaje(r.minimo)
                val pMax = r.porcentaje(r.maximo)
                Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
                    Text("%.1f – %.1f %%".format(pMin, pMax).replace('.', ','), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text("   ${r.minimo}–${r.maximo} PS", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                BarraDano(pMin, pMax, r.psActual * 100.0 / r.psMax)
                val efic = when {
                    r.eficacia == 0.0 -> null
                    r.eficacia >= 4 -> "Muy eficaz ×4"
                    r.eficacia >= 2 -> "Eficaz ×2"
                    r.eficacia <= 0.25 -> "Poco eficaz ×¼"
                    r.eficacia < 1 -> "Poco eficaz ×½"
                    else -> null
                }
                Text(
                    listOfNotNull(Calculadora.textoKo(r), efic).joinToString(" · "),
                    fontSize = 13.sp, color = if (r.ko[0] > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                )
                if (r.notas.isNotEmpty()) TextoSecundario(r.notas.joinToString(" · "))
                if (abierto) TextoSecundario("Tiradas: " + r.tiradas.joinToString(", "), Modifier.padding(top = 4.dp))
            }
        }
    }
}

/** Barra con los PS que le quedan al defensor: lo que se lleva seguro (oscuro) y lo que puede llevarse (claro). */
@Composable
private fun BarraDano(pMin: Double, pMax: Double, psActual: Double) {
    val total = psActual.coerceIn(1.0, 100.0)
    val fMin = (pMin / total).coerceIn(0.0, 1.0).toFloat()
    val fMax = (pMax / total).coerceIn(0.0, 1.0).toFloat()
    Box(
        Modifier.padding(vertical = 6.dp).fillMaxWidth().height(8.dp).clip(RoundedCornerShape(50))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (fMax > 0f) Box(Modifier.fillMaxWidth(fMax).fillMaxHeight().background(MaterialTheme.colorScheme.error.copy(alpha = .35f)))
        if (fMin > 0f) Box(Modifier.fillMaxWidth(fMin).fillMaxHeight().background(MaterialTheme.colorScheme.error))
    }
}

private enum class DialogoLado { POKEMON, DESDE }

/** Editar uno de los dos Pokémon: su set (con el mismo editor que los equipos) y cómo está en el combate. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantallaCalcLado(est: EstadoCalc, i: Int, nav: Navegador) {
    val ctx = LocalContext.current
    val d = LocalDatos.current
    val l = est.lados[i]
    val m = l.miembro
    var dialogo by remember { mutableStateOf<DialogoLado?>(if (m == null) DialogoLado.POKEMON else null) }
    val equipos by Equipos.de(ctx).lista.collectAsState()
    val sets by Favoritos.de(ctx).sets.collectAsState()

    Pantalla(nombresLado[i], nav = nav, grande = false, subtitulo = m?.let { luchador(l, d)?.nombre }) { relleno ->
        val cabecera: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = { dialogo = DialogoLado.POKEMON }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(Icons.Rounded.CatchingPokemon, null, Modifier.size(18.dp)); Text("  Cambiar Pokémon")
                    }
                    FilledTonalButton(onClick = { dialogo = DialogoLado.DESDE }, contentPadding = PaddingValues(horizontal = 12.dp)) {
                        Icon(Icons.Rounded.Groups, null, Modifier.size(18.dp)); Text("  De un equipo")
                    }
                }
                val p = m?.let { d.pokemonDe(it) }
                if (m != null && p != null && d.megaPara(p, m.objeto) != null) {
                    Fila("Megaevolucionado") { Switch(l.mega, { l.mega = it }) }
                }
                Seccion("En el combate")
                Text("Estado", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Estado.entries.forEach { e -> Pildora(e.nombre, l.estado == e) { l.estado = e } }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("PS ${l.ps} %", Modifier.width(80.dp), fontWeight = FontWeight.SemiBold)
                    Slider(l.ps.toFloat(), { l.ps = Math.round(it).coerceIn(1, 100) }, valueRange = 1f..100f, modifier = Modifier.weight(1f))
                }
                Text("Cambios de estadísticas", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Stat.entries.drop(1).forEach { s ->
                    val v = l.subidas[s]
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(s.largo, Modifier.weight(1f))
                        IconButton(onClick = { l.subidas = l.subidas.con(s, (v - 1).coerceAtLeast(-6)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.Remove, "Bajar") }
                        Text(
                            if (v > 0) "+$v" else "$v", Modifier.width(32.dp), fontWeight = FontWeight.Bold,
                            color = when {
                                v > 0 -> MaterialTheme.colorScheme.primary
                                v < 0 -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurface
                            },
                        )
                        IconButton(onClick = { l.subidas = l.subidas.con(s, (v + 1).coerceAtMost(6)) }, Modifier.size(36.dp)) { Icon(Icons.Rounded.Add, "Subir") }
                    }
                }
                Text("Su lado del campo", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                val ld = l.lado
                Fila("Reflejo (le protege)") { Switch(ld.reflejo, { l.lado = ld.copy(reflejo = it) }) }
                Fila("Pantalla Luz (le protege)") { Switch(ld.pantallaLuz, { l.lado = ld.copy(pantallaLuz = it) }) }
                Fila("Velo Aurora (le protege)") { Switch(ld.veloAurora, { l.lado = ld.copy(veloAurora = it) }) }
                Fila("Compiescolta del aliado (le protege)") { Switch(ld.amigaGuardia, { l.lado = ld.copy(amigaGuardia = it) }) }
                Fila("Mano Amiga (al atacar)") { Switch(ld.manoAmiga, { l.lado = ld.copy(manoAmiga = it) }) }
                Fila("Golpe crítico (al atacar)") { Switch(ld.critico, { l.lado = ld.copy(critico = it) }) }
            }
        }
        if (m != null && d.pokemonDe(m) != null) {
            EditorMiembro(m, relleno, cabeceraExtra = cabecera) { l.miembro = it }
        } else {
            Column(Modifier.fillMaxSize().padding(top = relleno.calculateTopPadding()).padding(16.dp)) { cabecera() }
        }
    }

    when (dialogo) {
        DialogoLado.POKEMON -> DialogoLista(
            "Elegir Pokémon", d.pokemon.sortedBy { it.dex }, { it.nombre + " " + it.tipos.joinToString(" ") { t -> nombreTipo(t) } },
            { dialogo = null },
            { p ->
                // Con su set más usado, si lo hay; si no, conservando naturaleza y puntos.
                l.miembro = d.sets[p.id]?.firstOrNull()?.let { miembroDeSet(p, it, d) }
                    ?: Miembro(p.id, p.nombre, habilidad = p.habilidades.firstOrNull()?.nombre, naturaleza = m?.naturaleza ?: "Hardy", puntos = m?.puntos ?: Seis.CERO)
                l.mega = true
                dialogo = null
            },
        ) { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Sprite(p.sprite, tam = 40.dp)
                Text(p.nombre, Modifier.weight(1f).padding(start = 8.dp), fontWeight = FontWeight.SemiBold)
                FilaTipos(p.tipos, pequeno = true)
            }
        }
        DialogoLado.DESDE -> {
            // Los Pokémon de los equipos y los sets guardados en Favoritos.
            val opciones: List<Pair<String, Miembro>> =
                equipos.flatMap { e -> e.llenos.map { "${e.nombre}: ${d.pokemonDe(it)?.nombre ?: it.nombre}" to it } } +
                    sets.map { "★ ${it.nombre} (${d.pokemonDe(it.miembro)?.nombre ?: it.miembro.nombre})" to it.miembro }
            DialogoLista(
                "Cargar de un equipo o favorito", opciones.filter { d.pokemonDe(it.second) != null }, { it.first }, { dialogo = null },
                { l.miembro = it.second; l.mega = true; dialogo = null },
            ) { (texto, mm) ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Sprite(d.pokemonDe(mm)?.sprite, tam = 40.dp)
                    Column(Modifier.padding(start = 8.dp)) {
                        Text(texto, fontWeight = FontWeight.SemiBold)
                        TextoSecundario(mm.movimientos.joinToString(" / ") { d.nombreMovimiento(it) }, maxLineas = 1)
                    }
                }
            }
        }
        null -> {}
    }
}

@Composable
private fun Fila(texto: String, control: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(texto, Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        control()
    }
}

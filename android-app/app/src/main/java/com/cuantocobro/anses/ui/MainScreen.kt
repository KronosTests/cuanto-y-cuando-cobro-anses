package com.cuantocobro.anses.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.cuantocobro.anses.domain.CobroCalculator
import com.cuantocobro.anses.domain.EstadoCobroWidget
import com.cuantocobro.anses.model.AnsesData
import com.cuantocobro.anses.model.TipoPrestacion
import com.cuantocobro.anses.model.UserConfig

@Composable
fun MainScreen(
    config: UserConfig,
    datos: AnsesData,
    snackbarHostState: SnackbarHostState,
    onConfigChange: (UserConfig) -> Unit,
    onToggleRecordatorio: (Boolean) -> Unit,
    onGuardarYActualizarWidget: () -> Unit,
    onAgregarWidget: () -> Unit
) {
    val mesesDisponibles = remember(datos) { datos.meses.keys.sortedDescending() }
    val previewConfig = remember(config) { config.copy(estaConfigurado = true) }
    val estadoPreview = remember(previewConfig, datos) { CobroCalculator.seleccionarCobroActual(previewConfig, datos) }

    var mostrarOtrosDescuentos by remember { mutableStateOf(config.otrosDescuentosFijos > 0.0) }
    var mostrarDialogoFuentes by remember { mutableStateOf(false) }

    var haberTexto by remember(config.haberBaseManual) { mutableStateOf(config.haberBaseManual?.takeIf { it > 0.0 }?.toLong()?.toString() ?: "") }
    var otrosTexto by remember(config.otrosDescuentosFijos) { mutableStateOf(config.otrosDescuentosFijos.takeIf { it > 0.0 }?.toLong()?.toString() ?: "") }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Cuándo y Cuánto Cobro",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold
            )

            TarjetaVistaPrevia(estado = estadoPreview, config = previewConfig)

            SeccionDni(
                digitoSeleccionado = config.ultimoDigitoDni,
                onSeleccionar = { onConfigChange(config.copy(ultimoDigitoDni = it)) }
            )

            SeccionPrestacion(
                tipoSeleccionado = config.tipoPrestacion,
                haberTexto = haberTexto,
                mesSeleccionado = config.mesBaseManual ?: mesesDisponibles.firstOrNull().orEmpty(),
                mesesDisponibles = mesesDisponibles,
                onSeleccionarTipo = { nuevoTipo ->
                    val mesDefault = config.mesBaseManual ?: mesesDisponibles.firstOrNull()
                    onConfigChange(config.copy(tipoPrestacion = nuevoTipo, mesBaseManual = mesDefault))
                },
                onHaberChange = { texto ->
                    val limpio = texto.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.')
                    haberTexto = limpio
                    val valor = limpio.toDoubleOrNull()
                    val mesDefault = config.mesBaseManual ?: mesesDisponibles.firstOrNull()
                    onConfigChange(config.copy(haberBaseManual = valor, mesBaseManual = mesDefault))
                },
                onMesChange = { onConfigChange(config.copy(mesBaseManual = it)) }
            )

            SeccionDescuentosYRecordatorio(
                descontarPami = config.descontarPami,
                notificarDiaAntes = config.notificarDiaAntes,
                mostrarOtros = mostrarOtrosDescuentos,
                otrosTexto = otrosTexto,
                onPamiChange = { onConfigChange(config.copy(descontarPami = it)) },
                onToggleOtros = { mostrarOtrosDescuentos = !mostrarOtrosDescuentos },
                onOtrosChange = { texto ->
                    val limpio = texto.filter { it.isDigit() || it == '.' || it == ',' }.replace(',', '.')
                    otrosTexto = limpio
                    onConfigChange(config.copy(otrosDescuentosFijos = limpio.toDoubleOrNull() ?: 0.0))
                },
                onRecordatorioChange = onToggleRecordatorio
            )

            Button(
                onClick = onGuardarYActualizarWidget,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = "Guardar y actualizar widget", fontSize = 17.sp, fontWeight = FontWeight.Bold)
            }

            OutlinedButton(
                onClick = onAgregarWidget,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(14.dp)
            ) {
                Text(text = "Agregar widget a la pantalla de inicio", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            }

            PieFuentesDatos(
                datos = datos,
                estado = estadoPreview,
                onAbrirDialogo = { mostrarDialogoFuentes = true }
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (mostrarDialogoFuentes)
        DialogoFuentes(datos = datos, estado = estadoPreview, onDismiss = { mostrarDialogoFuentes = false })
}

@Composable
private fun TarjetaVistaPrevia(estado: EstadoCobroWidget, config: UserConfig) {
    val calculo = estado.calculo ?: return
    val fechaTexto = estado.fechaCobro?.let { "Cobrás el ${CobroCalculator.formatearFechaCortaArgentina(it)}" } ?: "Fecha pendiente"
    val diasTexto = estado.diasRestantes?.let { CobroCalculator.etiquetaDiasRestantes(it) } ?: ""

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f)),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(text = fechaTexto, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (diasTexto.isNotEmpty()) {
                    Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = diasTexto,
                            color = MaterialTheme.colorScheme.onPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (estado.proximoMesPendiente) {
                Text(
                    text = "Próximo mes pendiente de publicación",
                    color = MaterialTheme.colorScheme.error,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = CobroCalculator.formatearPesosSinCentavos(calculo.totalEstimado),
                fontSize = 36.sp,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.primary
            )

            HorizontalDivider()

            FilaDesglose("Haber mensual", CobroCalculator.formatearPesosSinCentavos(calculo.haberBruto))
            if (calculo.bono > 0.0)
                FilaDesglose("Bono extraordinario", "+ ${CobroCalculator.formatearPesosSinCentavos(calculo.bono)}")
            if (calculo.aguinaldo > 0.0)
                FilaDesglose("Medio aguinaldo (SAC)", "+ ${CobroCalculator.formatearPesosSinCentavos(calculo.aguinaldo)}")
            if (config.descontarPami && calculo.descuentoPami > 0.0)
                FilaDesglose("Descuento PAMI estimado", "- ${CobroCalculator.formatearPesosSinCentavos(calculo.descuentoPami)}")
            if (calculo.otrosDescuentos > 0.0)
                FilaDesglose("Otros descuentos fijos", "- ${CobroCalculator.formatearPesosSinCentavos(calculo.otrosDescuentos)}")

            HorizontalDivider()

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(text = "Total estimado en mano", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                Text(text = CobroCalculator.formatearPesosSinCentavos(calculo.totalEstimado), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }

            val estadoDatos = if (calculo.mesData.estado == "confirmado") "Confirmado ANSES" else "Estimado por IPC"
            Text(text = "$estadoDatos · Mes ${calculo.mesClave}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun FilaDesglose(etiqueta: String, valor: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(text = etiqueta, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(text = valor, fontSize = 14.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun SeccionDni(digitoSeleccionado: Int, onSeleccionar: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Paso 1 — Último número de DNI", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        for (fila in listOf(0..4, 5..9)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (digito in fila) {
                    val seleccionado = digito == digitoSeleccionado
                    Button(
                        onClick = { onSeleccionar(digito) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 52.dp),
                        contentPadding = PaddingValues(0.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                            contentColor = if (seleccionado) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    ) {
                        Text(text = digito.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccionPrestacion(
    tipoSeleccionado: TipoPrestacion,
    haberTexto: String,
    mesSeleccionado: String,
    mesesDisponibles: List<String>,
    onSeleccionarTipo: (TipoPrestacion) -> Unit,
    onHaberChange: (String) -> Unit,
    onMesChange: (String) -> Unit
) {
    var menuMesAbierto by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(text = "Paso 2 — Qué cobrás", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        for (tipo in TipoPrestacion.entries) {
            val seleccionado = tipo == tipoSeleccionado
            Button(
                onClick = { onSeleccionarTipo(tipo) },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (seleccionado) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                    contentColor = if (seleccionado) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            ) {
                Text(text = tipo.titulo, fontSize = 16.sp, fontWeight = if (seleccionado) FontWeight.Bold else FontWeight.Medium)
            }
        }

        if (tipoSeleccionado == TipoPrestacion.MAYOR_MINIMA) {
            Spacer(modifier = Modifier.height(4.dp))
            OutlinedTextField(
                value = haberTexto,
                onValueChange = onHaberChange,
                label = { Text("Último haber bruto sin bono ($)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (mesesDisponibles.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(text = "Mes de ese haber:", fontSize = 15.sp)
                    Column {
                        OutlinedButton(onClick = { menuMesAbierto = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                            Text(text = mesSeleccionado, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        }
                        DropdownMenu(expanded = menuMesAbierto, onDismissRequest = { menuMesAbierto = false }) {
                            for (mes in mesesDisponibles) {
                                DropdownMenuItem(
                                    text = { Text(mes) },
                                    onClick = {
                                        onMesChange(mes)
                                        menuMesAbierto = false
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SeccionDescuentosYRecordatorio(
    descontarPami: Boolean,
    notificarDiaAntes: Boolean,
    mostrarOtros: Boolean,
    otrosTexto: String,
    onPamiChange: (Boolean) -> Unit,
    onToggleOtros: () -> Unit,
    onOtrosChange: (String) -> Unit,
    onRecordatorioChange: (Boolean) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(text = "Paso 3 — Descuentos y recordatorio", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(text = "Restar descuento de PAMI estimado", fontSize = 16.sp, fontWeight = FontWeight.Medium)
                Text(text = "3% hasta la mínima y 6% sobre el excedente", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Switch(checked = descontarPami, onCheckedChange = onPamiChange)
        }

        Text(
            text = if (mostrarOtros) "Ocultar otros descuentos fijos (mutual, crédito)" else "+ Otros descuentos fijos (mutual, crédito)",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onToggleOtros)
                .padding(vertical = 8.dp)
        )

        if (mostrarOtros) {
            OutlinedTextField(
                value = otrosTexto,
                onValueChange = onOtrosChange,
                label = { Text("Otros descuentos fijos en pesos ($)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 56.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Avisarme 1 día antes del cobro", fontSize = 16.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
            Switch(checked = notificarDiaAntes, onCheckedChange = onRecordatorioChange)
        }
    }
}

@Composable
private fun PieFuentesDatos(datos: AnsesData, estado: EstadoCobroWidget, onAbrirDialogo: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "Aplicación independiente. No está afiliada, asociada ni avalada por ANSES ni por ningún organismo estatal.",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            estado.calculo?.let {
                Text(
                    text = "Norma: ${it.mesData.norma} · Actualizado: ${datos.ultimaActualizacion}",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onAbrirDialogo, contentPadding = PaddingValues(0.dp)) {
                Text(text = "De dónde salen los datos", textDecoration = TextDecoration.Underline, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun DialogoFuentes(datos: AnsesData, estado: EstadoCobroWidget, onDismiss: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("De dónde salen los datos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Aplicación independiente. No está afiliada, asociada ni avalada por ANSES ni por ningún organismo estatal.",
                    fontSize = 14.sp
                )
                estado.calculo?.let {
                    Text(text = "Norma vigente: ${it.mesData.norma}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                }
                Text(text = "Última actualización del JSON: ${datos.ultimaActualizacion}", fontSize = 13.sp)
                Text(
                    text = "Abrir Calendario Oficial de ANSES",
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { uriHandler.openUri(datos.fuentesOficiales.calendarioAnses) }
                )
                Text(
                    text = "Abrir Boletín Oficial",
                    color = MaterialTheme.colorScheme.primary,
                    textDecoration = TextDecoration.Underline,
                    modifier = Modifier.clickable { uriHandler.openUri(datos.fuentesOficiales.boletinOficial) }
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar")
            }
        }
    )
}

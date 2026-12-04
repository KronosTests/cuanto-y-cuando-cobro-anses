package com.cuantocobro.anses.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.Button
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.cuantocobro.anses.MainActivity
import com.cuantocobro.anses.data.AnsesRepository
import com.cuantocobro.anses.data.UserConfigStore
import com.cuantocobro.anses.domain.CobroCalculator
import com.cuantocobro.anses.domain.EstadoCobroWidget
import com.cuantocobro.anses.model.UserConfig

class CobroGlanceWidget : GlanceAppWidget() {
    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val config = UserConfigStore(context).leerActual()
        val datos = AnsesRepository(context).cargarDatosOfflineFirst()
        val estado = CobroCalculator.seleccionarCobroActual(config, datos)

        provideContent {
            GlanceTheme {
                WidgetContenido(config = config, estado = estado)
            }
        }
    }
}

@Composable
private fun WidgetContenido(config: UserConfig, estado: EstadoCobroWidget) {
    val abrirApp = actionStartActivity<MainActivity>()
    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(GlanceTheme.colors.surface)
            .padding(14.dp)
            .clickable(abrirApp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!estado.estaConfigurado || estado.calculo == null) {
            Text(
                text = "Configurá tu cobro",
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(modifier = GlanceModifier.height(6.dp))
            Text(
                text = "Tocá acá para abrir la app y elegir el último número de tu DNI.",
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 14.sp)
            )
            Spacer(modifier = GlanceModifier.height(10.dp))
            Button(text = "Abrir app", onClick = abrirApp)
            return@Column
        }

        val calculo = estado.calculo
        val fechaTexto = estado.fechaCobro?.let { "Cobrás el ${CobroCalculator.formatearFechaCortaArgentina(it)}" } ?: "Fecha pendiente"
        val etiquetaDias = estado.diasRestantes?.let { CobroCalculator.etiquetaDiasRestantes(it) } ?: ""

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = fechaTexto,
                style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = 15.sp, fontWeight = FontWeight.Bold),
                modifier = GlanceModifier.defaultWeight()
            )
            if (etiquetaDias.isNotEmpty()) {
                Text(
                    text = etiquetaDias,
                    style = TextStyle(color = GlanceTheme.colors.onPrimaryContainer, fontSize = 13.sp, fontWeight = FontWeight.Bold),
                    modifier = GlanceModifier
                        .background(GlanceTheme.colors.primaryContainer)
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
        }

        if (estado.proximoMesPendiente) {
            Spacer(modifier = GlanceModifier.height(2.dp))
            Text(
                text = "Próximo mes pendiente de publicación",
                style = TextStyle(color = GlanceTheme.colors.error, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            )
        }

        Spacer(modifier = GlanceModifier.height(6.dp))

        Text(
            text = CobroCalculator.formatearPesosSinCentavos(calculo.totalEstimado),
            style = TextStyle(color = GlanceTheme.colors.primary, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        )

        Spacer(modifier = GlanceModifier.height(2.dp))

        Text(
            text = construirLineaDetalle(config.descontarPami, calculo.bono > 0.0, calculo.aguinaldo > 0.0),
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 12.sp)
        )

        Spacer(modifier = GlanceModifier.height(8.dp))

        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val estadoTexto = if (calculo.mesData.estado == "confirmado") "Confirmado ANSES" else "Estimado por IPC"
            Text(
                text = estadoTexto,
                style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp),
                modifier = GlanceModifier.defaultWeight()
            )
            Spacer(modifier = GlanceModifier.width(6.dp))
            Button(text = "Actualizar", onClick = actionRunCallback<SyncActionCallback>())
        }
    }
}

private fun construirLineaDetalle(conPami: Boolean, conBono: Boolean, conAguinaldo: Boolean): String {
    val base = if (conPami) "Neto est. (con PAMI)" else "Bruto est. · Sin PAMI"
    val extras = mutableListOf<String>()
    if (conBono)
        extras.add("bono")
    if (conAguinaldo)
        extras.add("aguinaldo")
    if (extras.isEmpty())
        return base
    return "$base · Incluye ${extras.joinToString(" y ")}"
}

class SyncActionCallback : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        AnsesRepository(context).sincronizarDesdeRemoto()
        CobroGlanceWidget().updateAll(context)
    }
}

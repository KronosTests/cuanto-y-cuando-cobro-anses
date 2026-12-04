package com.cuantocobro.anses

import android.Manifest
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.glance.appwidget.updateAll
import com.cuantocobro.anses.data.AnsesRepository
import com.cuantocobro.anses.data.UserConfigStore
import com.cuantocobro.anses.model.UserConfig
import com.cuantocobro.anses.ui.MainScreen
import com.cuantocobro.anses.widget.CobroGlanceWidget
import com.cuantocobro.anses.widget.CobroGlanceWidgetReceiver
import com.cuantocobro.anses.work.SyncWorker
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private lateinit var configStore: UserConfigStore
    private lateinit var repository: AnsesRepository
    private var pendingEnableReminder: (() -> Unit)? = null

    private val permisoNotificacionesLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { concedido ->
        if (concedido)
            pendingEnableReminder?.invoke()
        pendingEnableReminder = null
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configStore = UserConfigStore(applicationContext)
        repository = AnsesRepository(applicationContext)
        SyncWorker.programarPeriodico(applicationContext)

        setContent {
            MaterialTheme {
                val configGuardada by configStore.configFlow.collectAsState(initial = UserConfig())
                var configEdicion by remember { mutableStateOf(configGuardada) }
                var inicializado by remember { mutableStateOf(false) }
                var datos by remember { mutableStateOf(repository.cargarDatosOfflineFirst()) }
                var mostrarInstruccionesWidget by remember { mutableStateOf(false) }
                val snackbarHostState = remember { SnackbarHostState() }
                val scope = rememberCoroutineScope()

                LaunchedEffect(configGuardada) {
                    if (!inicializado || configGuardada.estaConfigurado) {
                        configEdicion = configGuardada
                        inicializado = true
                    }
                }

                LaunchedEffect(Unit) {
                    val actualizado = repository.sincronizarDesdeRemoto()
                    if (actualizado) {
                        datos = repository.cargarDatosOfflineFirst()
                        CobroGlanceWidget().updateAll(applicationContext)
                    }
                }

                MainScreen(
                    config = configEdicion,
                    datos = datos,
                    snackbarHostState = snackbarHostState,
                    onConfigChange = { configEdicion = it },
                    onToggleRecordatorio = { activar ->
                        if (!activar) {
                            configEdicion = configEdicion.copy(notificarDiaAntes = false)
                            return@MainScreen
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            val estadoPermiso = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                            if (estadoPermiso != PackageManager.PERMISSION_GRANTED) {
                                pendingEnableReminder = { configEdicion = configEdicion.copy(notificarDiaAntes = true) }
                                permisoNotificacionesLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                return@MainScreen
                            }
                        }
                        configEdicion = configEdicion.copy(notificarDiaAntes = true)
                    },
                    onGuardarYActualizarWidget = {
                        scope.launch {
                            val nuevaConfig = configEdicion.copy(estaConfigurado = true)
                            configStore.guardar(nuevaConfig)
                            configEdicion = nuevaConfig
                            CobroGlanceWidget().updateAll(applicationContext)
                            snackbarHostState.showSnackbar("Configuración guardada y widget actualizado")
                        }
                    },
                    onAgregarWidget = {
                        val solicitado = solicitarPinWidget()
                        if (!solicitado)
                            mostrarInstruccionesWidget = true
                    }
                )

                if (mostrarInstruccionesWidget) {
                    AlertDialog(
                        onDismissRequest = { mostrarInstruccionesWidget = false },
                        title = { Text("Cómo agregar el widget") },
                        text = {
                            Text("Mantené presionado un espacio libre en tu pantalla de inicio, tocá 'Widgets' y elegí 'Cuándo y Cuánto Cobro (ANSES)'.")
                        },
                        confirmButton = {
                            TextButton(onClick = { mostrarInstruccionesWidget = false }) {
                                Text("Entendido")
                            }
                        }
                    )
                }
            }
        }
    }

    private fun solicitarPinWidget(): Boolean {
        val manager = AppWidgetManager.getInstance(this)
        if (!manager.isRequestPinAppWidgetSupported)
            return false
        val provider = ComponentName(this, CobroGlanceWidgetReceiver::class.java)
        return manager.requestPinAppWidget(provider, null, null)
    }
}

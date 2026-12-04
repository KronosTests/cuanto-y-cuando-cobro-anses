package com.cuantocobro.anses.work

import android.content.Context
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.cuantocobro.anses.data.AnsesRepository
import com.cuantocobro.anses.data.UserConfigStore
import com.cuantocobro.anses.domain.CobroCalculator
import com.cuantocobro.anses.widget.CobroGlanceWidget
import java.util.concurrent.TimeUnit

class SyncWorker(appContext: Context, params: WorkerParameters) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val repository = AnsesRepository(applicationContext)
        repository.sincronizarDesdeRemoto()

        val config = UserConfigStore(applicationContext).leerActual()
        val datos = repository.cargarDatosOfflineFirst()
        val estado = CobroCalculator.seleccionarCobroActual(config, datos)

        if (config.notificarDiaAntes && estado.diasRestantes == 1L && estado.fechaCobro != null && estado.calculo != null) {
            val fechaTexto = CobroCalculator.formatearFechaCortaArgentina(estado.fechaCobro)
            val montoTexto = CobroCalculator.formatearPesosSinCentavos(estado.calculo.totalEstimado)
            NotificationHelper.mostrarRecordatorioManana(applicationContext, fechaTexto, montoTexto)
        }

        CobroGlanceWidget().updateAll(applicationContext)
        return Result.success()
    }

    companion object {
        private const val WORK_NAME = "sync_datos_anses_12h"

        fun programarPeriodico(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<SyncWorker>(12, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

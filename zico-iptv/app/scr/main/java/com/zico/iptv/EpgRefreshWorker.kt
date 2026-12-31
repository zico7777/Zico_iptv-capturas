package com.zico.iptv

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Actualiza la guía en segundo plano cuando Android/Fire OS permite ejecutar trabajo de red. */
class EpgRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val providerId = inputData.getString(KEY_PROVIDER_ID) ?: return Result.failure()
        val provider = ProviderRepository(applicationContext).all().firstOrNull { it.id == providerId } ?: return Result.success()
        val url = epgUrl(provider) ?: return Result.success()
        return try {
            withContext(Dispatchers.IO) {
                val programs = EpgClient().load(url)
                EpgCache(applicationContext).write(url, programs)
            }
            Result.success()
        } catch (_: Exception) {
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val KEY_PROVIDER_ID = "provider_id"

        fun schedule(context: Context, provider: Provider) {
            if (epgUrl(provider) == null) return
            val request = PeriodicWorkRequestBuilder<EpgRefreshWorker>(12, TimeUnit.HOURS)
                .setInputData(androidx.work.workDataOf(KEY_PROVIDER_ID to provider.id))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "zico_epg_${provider.id}", ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context, providerId: String) {
            WorkManager.getInstance(context).cancelUniqueWork("zico_epg_$providerId")
        }

        fun epgUrl(provider: Provider): String? = provider.epgUrl?.takeIf { it.isNotBlank() }
            ?: if (provider.type == ProviderType.XTREAM) {
                "${provider.serverUrl.trimEnd('/')}/xmltv.php?username=${URLEncoder.encode(provider.username.orEmpty(), "UTF-8")}&password=${URLEncoder.encode(provider.password.orEmpty(), "UTF-8")}"
            } else null
    }
}

package io.github.leand12.grocy.client.sync

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import io.github.leand12.grocy.client.data.Account
import io.github.leand12.grocy.client.data.AccountState
import io.github.leand12.grocy.client.data.NetworkFailure
import io.github.leand12.grocy.client.data.Sync
import io.github.leand12.grocy.client.data.SyncScheduler
import kotlinx.coroutines.CancellationException
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/** Pede ao WorkManager uma sincronização quando houver rede, mesmo com a app fechada. Só fica uma em espera. */
class WorkManagerScheduler(private val context: Context) : SyncScheduler {
    override fun whenOnline() {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("sync", ExistingWorkPolicy.KEEP, request)
    }
}

/** Envia a outbox e faz um pull. Sem rede outra vez, o WorkManager volta a tentar mais tarde. */
class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params), KoinComponent {
    private val account: Account by inject()
    private val sync: Sync by inject()

    override suspend fun doWork(): Result {
        account.ensureRestored()
        if (account.current.value !is AccountState.SignedIn) return Result.success()
        return try {
            sync.sync()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: NetworkFailure) {
            Result.retry()
        } catch (_: Exception) {
            // Token recusado ou erro do servidor: a app trata disso quando abrir.
            Result.success()
        }
    }
}

package top.mukee.app

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.*
import kotlinx.serialization.json.*
import org.unifiedpush.android.connector.UnifiedPush
import org.unifiedpush.android.connector.PushService
import org.unifiedpush.android.connector.FailedReason
import org.unifiedpush.android.connector.data.PushEndpoint
import org.unifiedpush.android.connector.data.PushMessage
import top.mukee.app.generated.ApiContract

class MukeApplication : Application() {
    val api by lazy { Api(SessionVault(this)) }
    override fun onCreate() {
        super.onCreate()
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("changes", "内容与任务消息", NotificationManager.IMPORTANCE_DEFAULT)
        )
    }
}

object PushConnection {
    fun preferences(context: Context) = context.getSharedPreferences("push", Context.MODE_PRIVATE)
    fun status(context: Context, message: String) { preferences(context).edit().putString("status", message).apply() }
    fun enqueue(context: Context, instance: String, remove: Boolean = false) {
        val work = OneTimeWorkRequestBuilder<PushRegistrationWorker>()
            .setInputData(workDataOf("instance" to instance, "remove" to remove))
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork("push-registration-$instance", ExistingWorkPolicy.REPLACE, work)
    }
    fun clear(context: Context, instance: String) {
        preferences(context).edit().clear().apply()
        WorkManager.getInstance(context).cancelUniqueWork("push-registration-$instance")
        UnifiedPush.unregister(context, instance)
        context.getSystemService(NotificationManager::class.java).cancelAll()
    }
}

class MukePushService : PushService() {
    private val api get() = (application as MukeApplication).api
    override fun onNewEndpoint(endpoint: PushEndpoint, instance: String) {
        if (api.tokens?.device_id != instance) return
        val keys = endpoint.pubKeySet ?: run { PushConnection.status(this, "推送服务未提供加密密钥"); return }
        PushConnection.preferences(this).edit().putString("endpoint", endpoint.url)
            .putString("key", keys.pubKey).putString("auth", keys.auth).putString("instance", instance).apply()
        PushConnection.status(this, "正在向服务器注册推送")
        PushConnection.enqueue(this, instance)
    }
    override fun onMessage(message: PushMessage, instance: String) {
        if (!message.decrypted || api.tokens?.device_id != instance) return
        val data = runCatching { wireJson.parseToJsonElement(message.content.decodeToString()).jsonObject }.getOrNull() ?: return
        if (data["device_id"].text() != instance) return
        val test = data["type"].text() == "test"
        if (!test && data["type"].text() != "change") return
        val preferences = PushConnection.preferences(this)
        val cursor = data["cursor"].text().toLongOrNull() ?: 0L
        if (!test && cursor <= preferences.getLong("notified", 0)) return
        PushConnection.status(this, if(test) "测试消息已收到" else "后台消息已收到")
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val intent = Intent(this, MainActivity::class.java).putExtra("inbox", true)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(this, 1, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(this, "changes")
            .setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle(if(test) "木刻推送连接成功" else "木刻有新消息")
            .setContentText(if(test) "后台加密推送已送达" else "内容或任务状态有更新，点击查看")
            .setContentIntent(pending).setAutoCancel(true).build()
        getSystemService(NotificationManager::class.java).notify(1, notification)
        if (!test) preferences.edit().putLong("notified", cursor).apply()
    }
    override fun onRegistrationFailed(reason: FailedReason, instance: String) {
        if(api.tokens?.device_id == instance) PushConnection.status(this, "注册失败：$reason")
    }
    override fun onUnregistered(instance: String) {
        if(api.tokens?.device_id != instance) return
        PushConnection.status(this, "推送服务已断开，请重新启用")
        PushConnection.enqueue(this, instance, true)
    }
    override fun onTempUnavailable(instance: String) {
        if(api.tokens?.device_id == instance) PushConnection.status(this, "推送服务暂时不可用，等待恢复")
    }
}

class PushRegistrationWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val api = (applicationContext as MukeApplication).api
        val instance = inputData.getString("instance") ?: return Result.failure()
        if(api.tokens?.device_id != instance) return Result.success()
        val preferences = PushConnection.preferences(applicationContext)
        return try {
            if(inputData.getBoolean("remove", false)) {
                api.call(ApiContract.removePush, mapOf("deviceId" to instance))
            } else {
                if(preferences.getString("instance", "") != instance) return Result.success()
                api.call(ApiContract.savePush, mapOf("deviceId" to instance), payload(
                    "endpoint" to JsonPrimitive(preferences.getString("endpoint", "")),
                    "p256dh" to JsonPrimitive(preferences.getString("key", "")),
                    "auth" to JsonPrimitive(preferences.getString("auth", ""))
                ))
                PushConnection.status(applicationContext, "已连接后台推送")
            }
            Result.success()
        } catch(error: Exception) {
            if(error is kotlinx.coroutines.CancellationException) throw error
            PushConnection.status(applicationContext, "推送注册失败：${error.message}")
            if(error is ApiException && error.status in 400..499 && error.status != 429) Result.failure() else Result.retry()
        }
    }
}

package top.mukee.app

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.*
import okhttp3.*
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import top.mukee.app.generated.*
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

val wireJson = Json { ignoreUnknownKeys = true }
fun JsonElement?.text(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
fun JsonObject.rows(key: String): List<JsonObject> = (this[key] as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
fun payload(vararg values: Pair<String, JsonElement>) = JsonObject(mapOf(*values))

class SessionVault(context: Context) {
    private val preferences = context.getSharedPreferences("session", Context.MODE_PRIVATE)
    private val key: SecretKey by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey("muke-session", null) as? SecretKey) ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder("muke-session", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT).setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
        }.generateKey()
    }
    var server: String
        get() = preferences.getString("server", "").orEmpty()
        private set(value) { preferences.edit().putString("server", value).apply() }
    fun load(): Tokens? {
        val stored = preferences.getString("tokens", null) ?: return null
        return try {
            val bytes = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes.copyOfRange(0, 12))) }
            wireJson.decodeFromString<Tokens>(cipher.doFinal(bytes.copyOfRange(12, bytes.size)).decodeToString())
        } catch (_: Exception) { clear(); null }
    }
    fun save(base: String, tokens: Tokens) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
        val bytes = cipher.iv + cipher.doFinal(wireJson.encodeToString(tokens).encodeToByteArray())
        preferences.edit().putString("server", base).putString("tokens", Base64.encodeToString(bytes, Base64.NO_WRAP)).apply()
    }
    fun clear() { preferences.edit().remove("tokens").apply() }
}

class ApiException(val status: Int, message: String) : Exception(message)
class Api(private val vault: SessionVault) {
    private val http = OkHttpClient.Builder().retryOnConnectionFailure(false).build()
    private val refreshLock = Mutex()
    @Volatile private var sessionEpoch = 0L
    @Volatile var tokens: Tokens? = vault.load()
        private set
    var base: String = vault.server
        private set
    val authenticated get() = tokens != null

    suspend fun login(server: String, username: String, password: String) {
        val url = server.trim().trimEnd('/').toHttpUrl()
        require(url.username.isEmpty() && url.password.isEmpty() && url.query == null && url.fragment == null) { "服务器地址不能包含用户名、密码或查询参数" }
        require(url.isHttps || BuildConfig.DEBUG) { "请使用 HTTPS 服务器地址" }
        val previous = base
        base = url.toString().trimEnd('/')
        try {
            val body = wireJson.encodeToJsonElement(Login(username, password, android.os.Build.MODEL)).jsonObject
            val result = execute(ApiContract.login, emptyMap(), body, null)
            tokens = wireJson.decodeFromJsonElement<Tokens>(result)
            vault.save(base, tokens!!)
        } catch (error: Exception) { base = previous; throw error }
    }
    fun clearSession() { sessionEpoch++; tokens=null; vault.clear() }
    suspend fun logout() {
        tokens?.let { call(ApiContract.revokeDevice, mapOf("deviceId" to it.device_id)) }
        clearSession()
    }
    suspend fun call(op: Operation, params: Map<String, String> = emptyMap(), body: JsonObject = JsonObject(emptyMap()), files: List<Pair<String, ByteArray>> = emptyList()): JsonObject {
        return authorized { token -> execute(op, params, body, token, files) }
    }
    suspend fun download(op: Operation): ByteArray = authorized { token -> request(op, emptyMap(), JsonObject(emptyMap()), token) }
    private suspend fun <T> authorized(block: suspend (String?) -> T): T {
        val epoch = sessionEpoch
        val token = tokens?.access_token
        try { return block(token) }
        catch (error: ApiException) {
            if (error.status != 401 || tokens == null) throw error
            refreshLock.withLock {
                if(sessionEpoch != epoch || tokens == null) throw error
                if (tokens?.access_token == token) {
                    try {
                        val next = execute(ApiContract.refresh, emptyMap(), payload("refresh_token" to JsonPrimitive(tokens!!.refresh_token)), null)
                        if(sessionEpoch != epoch) throw error
                        tokens = wireJson.decodeFromJsonElement<Tokens>(next)
                        vault.save(base, tokens!!)
                    } catch (refreshError: ApiException) {
                        if (refreshError.status == 401 && sessionEpoch == epoch) clearSession()
                        throw refreshError
                    }
                }
            }
            return block(tokens?.access_token)
        }
    }
    private suspend fun execute(op: Operation, params: Map<String, String>, body: JsonObject, token: String?, files: List<Pair<String, ByteArray>> = emptyList()): JsonObject {
        val bytes=request(op,params,body,token,files)
        return runCatching { wireJson.parseToJsonElement(bytes.decodeToString()).jsonObject }.getOrElse { throw ApiException(502,"服务器返回了无效数据，请确认后端已更新且服务地址正确") }
    }
    private suspend fun request(op: Operation, params: Map<String,String>, body: JsonObject, token: String?, files: List<Pair<String,ByteArray>> = emptyList()): ByteArray = withContext(Dispatchers.IO) {
        var path = op.path
        val remaining = params.toMutableMap()
        params.forEach { (key, value) ->
            if (path.contains("{$key}")) { path = path.replace("{$key}", android.net.Uri.encode(value)); remaining.remove(key) }
        }
        val url = (base + path).toHttpUrl().newBuilder().apply { remaining.forEach { (key, value) -> addQueryParameter(key, value) } }.build()
        val requestBody = if (files.isNotEmpty()) MultipartBody.Builder().setType(MultipartBody.FORM).apply {
            body.forEach { (key, value) -> addFormDataPart(key, if (value is JsonPrimitive) value.content else value.toString()) }
            files.forEach { file -> addFormDataPart(op.uploadField, file.first, file.second.toRequestBody("application/octet-stream".toMediaType())) }
        }.build() else body.toString().toRequestBody("application/json".toMediaType())
        val request = Request.Builder().url(url).method(op.method, if (op.method == "GET") null else requestBody).apply {
            if (token != null) header("Authorization", "Bearer $token")
        }.build()
        http.newCall(request).execute().use { response ->
            val bytes = response.body.bytes()
            val raw = if(response.isSuccessful)"" else bytes.decodeToString()
            val result = runCatching { wireJson.parseToJsonElement(raw).jsonObject }.getOrNull()
            if (!response.isSuccessful) throw ApiException(response.code, (result?.get("error") as? JsonObject)?.get("message").text().ifEmpty { "请求失败（${response.code}）" })
            bytes
        }
    }
    fun mediaUrl(url: String): String = if (url.startsWith('/')) base + url else url
}

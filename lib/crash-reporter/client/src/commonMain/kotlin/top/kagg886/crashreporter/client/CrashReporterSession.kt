package top.kagg886.crashreporter.client

import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.AES
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.client.plugins.onUpload
import io.ktor.client.request.forms.InputProvider
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.post
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import io.ktor.serialization.kotlinx.json.json
import kotlin.io.encoding.Base64
import kotlin.random.Random
import kotlin.uuid.Uuid
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.io.buffered
import kotlinx.io.okio.asKotlinxIoRawSource
import okio.FileSystem
import okio.Path
import okio.SYSTEM
import top.kagg886.crashreporter.client.CrashReporterActionProgress as Progress
import top.kagg886.crashreporter.client.internal.BaseResponse
import top.kagg886.crashreporter.client.internal.EncryptedPayload
import top.kagg886.crashreporter.client.internal.FeedbackRequest
import top.kagg886.crashreporter.client.internal.ReportTokenGenerateRequest
import top.kagg886.crashreporter.client.util.aes
import top.kagg886.util.Platform
import top.kagg886.util.absolutePath
import top.kagg886.util.cachePath
import top.kagg886.util.current
import top.kagg886.util.delete
import top.kagg886.util.exists
import top.kagg886.util.http.HttpClient as PlatformHttpClient
import top.kagg886.util.mkdirs
import top.kagg886.util.zip

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 15:49
 * ================================================
 */
class CrashReporterSession private constructor(
    private val deviceId: String,
    private val client: HttpClient,
    private val config: CrashReporterConfig,
) : AutoCloseable {

    // 同一设备存在未完成的请求时，服务端会复用原 Token 和密钥。
    private val mutex = Mutex()

    suspend fun upload(folder: Path): CrashReporterTask<Uuid> = CrashReporterTask.start { update ->
        mutex.withLock {
            update(Progress.Compressing)
            withReportArchive(folder) { archive ->
                update(Progress.Encrypting)
                val key = aes()
                val file = encrypt(archive, key)
                update(Progress.RequestingToken)
                val token = requestToken(key)
                update(Progress.Uploading(0, null))
                report(token, file, update)
            }
        }
    }

    suspend fun feedback(content: String, folder: Path?): CrashReporterTask<String> = CrashReporterTask.start { update ->
        if (content.isBlank()) throw CrashReportException("反馈内容不能为空")

        val body = if (folder != null) {
            val task = upload(folder)
            task.collect { progress ->
                if (progress !is Progress.Completed && progress !is Progress.Failed) update(progress)
            }
            val reportId = task.await()
            "$content\n\n---\n\n> 日志 UUID：${reportId.toHexString()}"
        } else {
            content
        }

        mutex.withLock {
            update(Progress.RequestingToken)
            val token = requestToken(aes())
            update(Progress.Submitting)
            submitFeedback(token, body)
        }
    }

    override fun close() = client.close()

    @OptIn(DelicateCryptographyApi::class)
    private suspend fun handshake() {
        val payload = Random.nextBytes(128)
        val encrypted = config.key.encryptor().encrypt(payload)
        val response = client.post("/test") {
            contentType(ContentType.Application.Json)
            setBody(EncryptedPayload("payload", Base64.encode(encrypted)))
        }

        if (response.unwrap() != Base64.encode(payload)) {
            throw CrashReportException("服务端握手校验失败")
        }
    }

    @OptIn(DelicateCryptographyApi::class)
    private suspend fun requestToken(key: AES.CBC.Key): String {
        val rawKey = key.encodeToByteArray(AES.Key.Format.RAW)
        val cipher = config.key.encryptor().encrypt(rawKey)
        val response = client.put("/report") {
            contentType(ContentType.Application.Json)
            setBody(ReportTokenGenerateRequest(Base64.encode(cipher), deviceId))
        }

        return response.unwrap() ?: throw CrashReportException("服务端未返回 Token")
    }

    private suspend fun <T> withReportArchive(folder: Path, upload: suspend (Path) -> T): T =
        withContext(Dispatchers.IO) {
            if (!cachePath.exists()) cachePath.mkdirs()
            val archive = cachePath.resolve("${Uuid.random().toHexString()}.zip")
            try {
                folder.absolutePath().zip(archive)
                upload(archive)
            } finally {
                archive.delete()
            }
        }

    private fun encrypt(path: Path, key: AES.CBC.Key): InputProvider {
        val size = FileSystem.SYSTEM.metadata(path).size ?: throw CrashReportException("无法获取报告大小")
        // AES-CBC 密文包含一个 IV，PKCS#7 即使对齐也会填充一个完整块。
        val blockSize = 16L
        val encryptedSize = blockSize + (size / blockSize + 1) * blockSize

        return InputProvider(encryptedSize) {
            val cipher = key.cipher(padding = true)
            val source = FileSystem.SYSTEM.source(path).asKotlinxIoRawSource()
            cipher.encryptingSource(source).buffered()
        }
    }

    private suspend fun report(token: String, file: InputProvider, update: (Progress) -> Unit): Uuid {
        val reportId = Uuid.random()
        val headers = Headers.build {
            append(HttpHeaders.ContentDisposition, "filename=\"${reportId.toHexString()}.bin\"")
            append(HttpHeaders.ContentType, ContentType.Application.OctetStream.toString())
        }
        val form = formData {
            append("token", token)
            append("file", file, headers)
        }

        val result = client.submitFormWithBinaryData(
            url = "/report",
            formData = form
        ) {
            onUpload { sent, total ->
                update(Progress.Uploading(sent, total))
            }
        }

        result.unwrap()
        return reportId
    }

    private suspend fun submitFeedback(token: String, content: String): String {
        val request = FeedbackRequest(
            content = content,
            token = token,
            system = Platform.current.toString(),
            version = BuildConfig.APP_VERSION_NAME,
        )
        val response = client.post("/feedback") {
            contentType(ContentType.Application.Json)
            setBody(request)
        }

        return response.unwrap() ?: throw CrashReportException("服务端未返回反馈链接")
    }

    private suspend fun HttpResponse.unwrap(): String? {
        if (!status.isSuccess()) throw CrashReportException("服务端请求失败：$status")

        (val success, val message, val data) = body<BaseResponse<String>>()
        if (!success) throw CrashReportException(message ?: "服务端拒绝请求")
        return data
    }

    companion object {
        suspend fun new(deviceId: String, configUrl: String): CrashReporterSession {
            val loader = PlatformHttpClient {
                install(ContentNegotiation) {
                    json()
                    json(contentType = ContentType.Text.Plain)
                }
            }
            val config = try {
                loader.get(configUrl).body<CrashReporterConfig>()
            } finally {
                loader.close()
            }
            return new(deviceId, config)
        }

        suspend fun new(deviceId: String, config: CrashReporterConfig): CrashReporterSession {
            val client = PlatformHttpClient {
                install(ContentNegotiation) { json() }
                defaultRequest { url(config.server) }
            }
            val session = CrashReporterSession(deviceId, client, config)

            try {
                session.handshake()
                return session
            } catch (e: Throwable) {
                session.close()
                when (e) {
                    is CancellationException, is CrashReportException -> throw e
                    is Exception -> throw CrashReportException("服务端握手失败", e)
                    else -> throw e
                }
            }
        }
    }
}

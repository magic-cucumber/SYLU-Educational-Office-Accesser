package top.kagg886.eoa.pages.update.download

import top.kagg886.eoa.util.BaseViewModel
import io.ktor.client.plugins.contentnegotiation.*
import io.ktor.client.plugins.logging.*
import io.ktor.client.request.*
import io.ktor.client.statement.*
import io.ktor.http.*
import io.ktor.serialization.kotlinx.json.*
import io.ktor.utils.io.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.io.readByteArray
import okio.Path
import okio.buffer
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.eoa.util.SnackBarType
import top.kagg886.eoa.util.subIntent
import top.kagg886.util.*
import top.kagg886.util.http.HttpClient

/**
 * ================================================
 * Author:     886kagg
 * Created on: 2025/7/14 14:13
 * ================================================
 */
class DownloadModel(private val url: String) : BaseViewModel<DownloadState, DownloadSideEffect>(name = "DownloadModel", initial = DownloadState.Fetching) {
    override suspend fun Syntax<DownloadState, DownloadSideEffect>.init() {
        startDownload()
    }

    private val client = HttpClient {
        install(ContentNegotiation) {
            json()
        }

        install(Logging) {
            logger = this@DownloadModel.logger.asKtorLogger
            level = LogLevel.ALL
        }
    }

    override fun onCleared() {
        super.onCleared()
        client.close()
    }

    private suspend fun startDownload() = subIntent("update-download-apk") {
        reduce { DownloadState.Fetching }
        val path = try {
            withContext(Dispatchers.IO) {
                client.prepareGet(url).execute { response ->
                    if (!response.status.isSuccess()) {
                        error("service returned failed result: ${response.status}")
                    }
                    val length = response.contentLength()
                    val input = response.bodyAsChannel().counted()

                    val path = cachePath.resolve("latest.apk").apply {
                        if (exists()) {
                            delete()
                        }
                        createNewFile()
                    }

                    path.sink().buffer().use { out ->
                        while (!input.isClosedForRead) {
                            val packet = input.readBuffer(DEFAULT_BUFFER_SIZE.toLong())
                            out.write(packet.readByteArray())
                            length?.let {
                                reduce { DownloadState.Progressing(input.totalBytesRead / it.toFloat()) }
                            }
                        }
                        out.flush()
                    }
                    path
                }
            }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            postSideEffect(
                DownloadSideEffect.NavigateBack(
                    "暂时不能更新，请检查日志。",
                    SnackBarType.Error
                )
            )
            return@subIntent
        }

        reduce {
            DownloadState.Success(
                path = path
            )
        }
    }
}


sealed interface DownloadState {
    data object Fetching : DownloadState
    data class Progressing(val progress: Float) : DownloadState
    data class Success(val path: Path) : DownloadState
}

sealed interface DownloadSideEffect {
    data class NavigateBack(val msg: String, val type: SnackBarType = SnackBarType.Info) :
        DownloadSideEffect
}

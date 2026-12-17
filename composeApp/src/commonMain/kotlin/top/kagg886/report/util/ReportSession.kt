package top.kagg886.report.util

import okio.ByteString.Companion.toByteString
import top.kagg886.crashreporter.client.CrashReporterSession
import top.kagg886.eoa.config.BuildConfig

internal suspend fun openReportSession(avatar: ByteArray) = CrashReporterSession.new(
    deviceId = avatar.toByteString().sha256().base64(),
    configUrl = "https://${BuildConfig.MESSAGE_GITEE_HOST}/kagg886/sylu-educational-office-accesser/raw/master-4.0/runtime/crash.json",
)

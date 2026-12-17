package top.kagg886.crashreporter.client.internal

import kotlinx.serialization.Serializable

@Serializable
internal data class ReportTokenGenerateRequest(val cipher: String, val deviceId: String)

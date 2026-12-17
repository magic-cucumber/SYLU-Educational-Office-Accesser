package top.kagg886.crashreporter.client.internal

import kotlinx.serialization.Serializable

@Serializable
internal data class FeedbackRequest(
    val content: String,
    val token: String,
    val system: String,
    val version: String,
)

package top.kagg886.crashreporter.client.internal

import kotlinx.serialization.Serializable

@Serializable
internal data class EncryptedPayload(val first: String, val second: String)

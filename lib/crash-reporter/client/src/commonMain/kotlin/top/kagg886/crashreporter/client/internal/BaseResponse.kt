package top.kagg886.crashreporter.client.internal

import kotlinx.serialization.Serializable

@Serializable
internal data class BaseResponse<T>(
    val success: Boolean,
    val message: String? = null,
    val data: T? = null,
)

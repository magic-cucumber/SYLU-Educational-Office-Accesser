package top.kagg886.crashreporter.client

import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.CryptographyProviderApi
import dev.whyoleg.cryptography.DelicateCryptographyApi
import dev.whyoleg.cryptography.algorithms.RSA
import dev.whyoleg.cryptography.algorithms.SHA512
import dev.whyoleg.cryptography.providers.base.materials.JsonWebKeys
import kotlinx.serialization.Serializable
import kotlin.io.encoding.Base64

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 15:54
 * ================================================
 */
@Serializable
data class CrashReporterConfig(
    val server: String,
    val modulus: String,
    val exponent: String,
) {
    @OptIn(CryptographyProviderApi::class)
    val key: RSA.PKCS1.PublicKey by lazy {
        val jwk = JsonWebKeys.encodeRsaPublicKey(
            algorithmId = RSA.PKCS1,
            digest = null,
            n = Base64.decode(modulus),
            e = Base64.decode(exponent),
        )
        CryptographyProvider.Default.get(RSA.PKCS1)
            .publicKeyDecoder(SHA512)
            .decodeFromByteArrayBlocking(
                format = RSA.PublicKey.Format.JWK,
                bytes = jwk,
            )
    }
}

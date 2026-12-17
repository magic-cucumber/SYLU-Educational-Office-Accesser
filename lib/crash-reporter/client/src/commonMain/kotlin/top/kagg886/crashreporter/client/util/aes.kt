package top.kagg886.crashreporter.client.util

import dev.whyoleg.cryptography.BinarySize.Companion.bits
import dev.whyoleg.cryptography.CryptographyProvider
import dev.whyoleg.cryptography.algorithms.AES

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 16:21
 * ================================================
 */

suspend fun aes() = CryptographyProvider.Default.get(AES.CBC).keyGenerator(256.bits).generateKey()

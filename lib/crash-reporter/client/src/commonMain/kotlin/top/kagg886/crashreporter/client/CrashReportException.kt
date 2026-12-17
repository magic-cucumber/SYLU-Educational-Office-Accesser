package top.kagg886.crashreporter.client

import okio.IOException

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 15:53
 * ================================================
 */

class CrashReportException(message: String?, cause: Throwable? = null) : IOException(message, cause)

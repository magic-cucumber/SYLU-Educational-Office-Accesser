package top.kagg886.crashreporter.client

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 16:12
 * ================================================
 */
sealed interface CrashReporterActionProgress {
    data object Pending : CrashReporterActionProgress
    data object Compressing : CrashReporterActionProgress
    data object Encrypting : CrashReporterActionProgress
    data object RequestingToken : CrashReporterActionProgress
    data object Submitting : CrashReporterActionProgress
    data class Uploading(val sent: Long, val total: Long?) : CrashReporterActionProgress
    data object Completed : CrashReporterActionProgress
    data class Failed(val exception: CrashReportException) : CrashReporterActionProgress
}

package top.kagg886.crashreporter.client

import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.transformWhile
import top.kagg886.crashreporter.client.CrashReporterActionProgress as Progress

@OptIn(InternalForInheritanceCoroutinesApi::class)
class CrashReporterTask<T> private constructor(result: Deferred<T>, progress: Flow<Progress>) : Deferred<T> by result, Flow<Progress> by progress {
    internal companion object {
        suspend fun <T> start(operation: suspend ((Progress) -> Unit) -> T): CrashReporterTask<T> {
            val context = currentCoroutineContext()
            val state = MutableStateFlow<Progress?>(Progress.Pending)
            val supervisor = SupervisorJob(context[Job])
            val result = CoroutineScope(context + supervisor).async {
                try {
                    operation { state.value = it }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CrashReportException) {
                    throw e
                } catch (e: Exception) {
                    throw CrashReportException(e.message, e)
                }
            }
            supervisor.complete()
            result.invokeOnCompletion { cause ->
                state.value = when (cause) {
                    null -> Progress.Completed
                    is CrashReportException -> Progress.Failed(cause)
                    else -> null
                }
            }
            return CrashReporterTask(result, state.transformWhile { progress ->
                if (progress == null) {
                    result.await()
                    return@transformWhile false
                }
                emit(progress)
                progress !is Progress.Completed && progress !is Progress.Failed
            })
        }
    }
}

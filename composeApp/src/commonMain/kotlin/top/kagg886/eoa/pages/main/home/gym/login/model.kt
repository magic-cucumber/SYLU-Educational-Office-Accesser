package top.kagg886.eoa.pages.main.home.gym.login

import kotlinx.coroutines.CompletableDeferred
import okio.ByteString.Companion.encodeUtf8
import org.orbitmvi.orbit.syntax.Syntax
import top.kagg886.backend.config.AppGymMMKV
import top.kagg886.eoa.util.BaseViewModel
import top.kagg886.eoa.util.intent
import top.kagg886.sensitive.CrashReporterPrivacyTransformer

class GymLoginModel(
    private val result: CompletableDeferred<String?>,
) : BaseViewModel<GymLoginState, GymLoginSideEffect>(
    name = "GymLoginModel",
    initial = GymLoginState()
) {

    override suspend fun Syntax<GymLoginState, GymLoginSideEffect>.init() {
        reduce {
            state.copy(password = AppGymMMKV.password)
        }
    }

    fun confirm(password: String) = intent("gym-login-confirm") {
        if (password.isBlank() || state.submitting) return@intent
        if (password.isNotEmpty()) {
            CrashReporterPrivacyTransformer.addSensitiveWords(password, "account:gym:login-dialog")
            CrashReporterPrivacyTransformer.addSensitiveWords(
                password.encodeUtf8().md5().hex(),
                "account:gym:login-dialog"
            )
        }
        result.complete(password)
        reduce { state.copy(submitting = true) }
        postSideEffect(GymLoginSideEffect.Dismiss)
    }

    fun cancel() = intent("gym-login-cancel") {
        if (state.submitting) return@intent
        result.complete(null)
        reduce { state.copy(submitting = true) }
        postSideEffect(GymLoginSideEffect.Dismiss)
    }

    override fun onCleared() {
        result.complete(null)
        super.onCleared()
    }
}

data class GymLoginState(val password: String = "", val submitting: Boolean = false) {
    override fun toString() =
        "GymLoginState(hasPassword=${password.isNotBlank()}, submitting=$submitting)"
}

sealed interface GymLoginSideEffect {
    data object Dismiss : GymLoginSideEffect
}

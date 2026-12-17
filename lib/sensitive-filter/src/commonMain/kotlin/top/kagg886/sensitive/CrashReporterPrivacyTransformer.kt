package top.kagg886.sensitive

import kotlinx.atomicfu.atomic
import kotlinx.atomicfu.update
import top.kagg886.sensitive.internal.AhoCorasick
import kotlin.getValue

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/17 16:51
 * ================================================
 */
object CrashReporterPrivacyTransformer {
    fun interface SensitiveWordsChangeListener {
        fun onSensitiveWordsChanged(wordsBySource: Map<String, Set<String>>)
    }

    private class State(val wordsBySource: Map<String, Set<String>>) {
        val matcher by lazy {
            AhoCorasick(wordsBySource.values.flatten().toSet())
        }
    }

    private val state = atomic(State(emptyMap()))
    private val listeners = atomic(emptySet<SensitiveWordsChangeListener>())

    /** 从持久化快照恢复全部来源，不触发变更监听。 */
    fun init(wordsBySource: Map<String, Set<String>>) {
        val snapshot = wordsBySource.mapValues { it.value.toSet() }
        state.value = State(snapshot)
    }

    fun addSensitiveWordsChangeListener(listener: SensitiveWordsChangeListener): SensitiveWordsChangeListener {
        listeners.update { it + listener }
        return listener
    }

    fun removeSensitiveWordsChangeListener(listener: SensitiveWordsChangeListener) {
        listeners.update { it - listener }
    }

    fun isSensitiveWord(prev: String): Boolean = prev in state.value.matcher.words

    fun addSensitiveWords(prev: String, source: String): Boolean {
        if (prev.isEmpty() || source.isEmpty()) return false
        return updateWords(source) { it + prev }
    }

    fun removeSensitiveWords(prev: String, source: String): Boolean {
        if (prev.isEmpty() || source.isEmpty()) return false
        return updateWords(source) { it - prev }
    }

    fun clear() {
        val before = state.getAndSet(State(emptyMap()))
        if (before.wordsBySource.isEmpty()) return
        listeners.value.forEach { it.onSensitiveWordsChanged(emptyMap()) }
    }

    fun clearFromSourceStartsWith(prefix: String): Boolean {
        if (prefix.isEmpty()) return false
        while (true) {
            val before = state.value
            val groups = before.wordsBySource
            val updated = groups.filterKeys { !it.startsWith(prefix) }
            if (updated.size == groups.size) return false
            if (state.compareAndSet(before, State(updated))) {
                listeners.value.forEach { listener ->
                    listener.onSensitiveWordsChanged(updated.mapValues { it.value.toSet() })
                }
                return true
            }
        }
    }

    private inline fun updateWords(source: String, transform: (Set<String>) -> Set<String>): Boolean {
        while (true) {
            val before = state.value
            val groups = before.wordsBySource
            val current = groups[source].orEmpty()
            val words = transform(current)
            if (words == current) return false
            val updated = if (words.isEmpty()) groups - source else groups + (source to words)
            if (state.compareAndSet(before, State(updated))) {
                listeners.value.forEach { listener ->
                    listener.onSensitiveWordsChanged(updated.mapValues { it.value.toSet() })
                }
                return true
            }
        }
    }

    fun transfer(prev: String): String = state.value.matcher.mask(prev)
}

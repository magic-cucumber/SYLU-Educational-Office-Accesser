package top.kagg886.crashreporter.client

import top.kagg886.sensitive.CrashReporterPrivacyTransformer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CrashReporterPrivacyTransformerTest {
    private val transformer = CrashReporterPrivacyTransformer

    @Test
    fun clearsAllSourcesAndNotifiesOnlyOnce() = with(transformer) {
        init(mapOf("first" to setOf("abc"), "second" to setOf("xyz")))
        val changes = mutableListOf<Map<String, Set<String>>>()
        val listener = addSensitiveWordsChangeListener { changes.add(it) }
        try {
            clear()
            clear()
            assertFalse(isSensitiveWord("abc"))
            assertEquals("abc xyz", transfer("abc xyz"))
            assertEquals(emptyMap(), changes.single())
        } finally {
            removeSensitiveWordsChangeListener(listener)
            clear()
        }
    }

    @Test
    fun restoresSnapshotWithoutNotifyingListeners() = with(transformer) {
        val changes = mutableListOf<Map<String, Set<String>>>()
        val listener = CrashReporterPrivacyTransformer.SensitiveWordsChangeListener { changes.add(it) }
        try {
            addSensitiveWords("old", "first")
            addSensitiveWordsChangeListener(listener)
            val words = mutableSetOf("key", "")
            val snapshot = mutableMapOf("first" to words, "empty" to emptySet(), "" to setOf("saved"))
            val expected = snapshot.toMap() + ("first" to words.toSet())
            init(snapshot)
            words.clear()
            snapshot.clear()
            assertFalse(addSensitiveWords("new", ""))
            assertFalse(removeSensitiveWords("", "first"))
            assertFalse(removeSensitiveWords("saved", ""))
            assertTrue(changes.isEmpty())
            assertEquals("old ***", transfer("old key"))
            addSensitiveWords("new", "second")
            assertEquals(expected + ("second" to setOf("new")), changes.single())
        } finally {
            removeSensitiveWordsChangeListener(listener)
            init(emptyMap())
        }
    }

    @Test
    fun notifiesOnlyOnChangesWhileRegistered() = with(transformer) {
        val changes = mutableListOf<Map<String, Set<String>>>()
        val listener = CrashReporterPrivacyTransformer.SensitiveWordsChangeListener { changes.add(it) }
        try {
            addSensitiveWordsChangeListener(listener)
            addSensitiveWordsChangeListener(listener)
            assertFalse(addSensitiveWords("", "first"))
            assertTrue(addSensitiveWords("key", "first"))
            assertFalse(addSensitiveWords("key", "first"))
            assertFalse(removeSensitiveWords("key", "second"))
            assertTrue(addSensitiveWords("key", "second"))
            assertTrue(removeSensitiveWords("key", "first"))
            assertTrue(isSensitiveWord("key"))
            assertEquals("***", transfer("key"))
            assertTrue(removeSensitiveWords("key", "second"))
            assertEquals("key", transfer("key"))
            removeSensitiveWordsChangeListener(listener)
            addSensitiveWords("key", "first")
            assertEquals(
                listOf(
                    mapOf("first" to setOf("key")),
                    mapOf("first" to setOf("key"), "second" to setOf("key")),
                    mapOf("second" to setOf("key")),
                    emptyMap(),
                ),
                changes,
            )
        } finally {
            removeSensitiveWordsChangeListener(listener)
            removeSensitiveWords("key", "first")
            removeSensitiveWords("key", "second")
        }
    }

    @Test
    fun combinesAllWordsAcrossSources() = with(transformer) {
        try {
            addSensitiveWords("old", "first")
            addSensitiveWords("new", "second")
            addSensitiveWords("key", "second")
            assertEquals("*** *** ***", transfer("old new key"))
            removeSensitiveWords("new", "second")
            assertEquals("*** new ***", transfer("old new key"))
        } finally {
            removeSensitiveWords("old", "first")
            removeSensitiveWords("new", "second")
            removeSensitiveWords("key", "second")
        }
    }

    @Test
    fun managesExactWords() = with(transformer) {
        try {
            assertFalse(addSensitiveWords("", "test"))
            assertTrue(addSensitiveWords("a.b", "test"))
            assertFalse(addSensitiveWords("a.b", "test"))
            assertTrue(isSensitiveWord("a.b"))
            assertFalse(isSensitiveWord("a.b!"))
            assertEquals("*** axb A.B ***", transfer("a.b axb A.B a.b"))
            assertTrue(removeSensitiveWords("a.b", "test"))
            assertFalse(removeSensitiveWords("a.b", "test"))
            assertEquals("a.b", transfer("a.b"))
        } finally {
            removeSensitiveWords("a.b", "test")
        }
    }

    @Test
    fun masksSuffixEvenWhenLongerWordIsIncomplete() = with(transformer) {
        try {
            addSensitiveWords("abcd", "test")
            addSensitiveWords("bc", "test")
            assertEquals("a**! ****", transfer("abc! abcd"))
            removeSensitiveWords("bc", "test")
            assertEquals("abc! ****", transfer("abc! abcd"))
        } finally {
            removeSensitiveWords("abcd", "test")
            removeSensitiveWords("bc", "test")
        }
    }

    @Test
    fun masksOverlappingMatches() = with(transformer) {
        try {
            addSensitiveWords("aba", "test")
            addSensitiveWords("ba中", "test")
            assertEquals("[******]", transfer("[ababa中]"))
        } finally {
            removeSensitiveWords("aba", "test")
            removeSensitiveWords("ba中", "test")
        }
    }
}

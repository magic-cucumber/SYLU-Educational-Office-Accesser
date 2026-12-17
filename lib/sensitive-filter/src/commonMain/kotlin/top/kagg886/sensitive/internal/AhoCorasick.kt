package top.kagg886.sensitive.internal

import kotlin.collections.iterator
import kotlin.text.iterator

/** 构建时写入节点，发布后只读。 */
internal class AhoCorasick(val words: Set<String>) {
    private class Node {
        val children = mutableMapOf<Char, Node>()
        lateinit var failure: Node
        var matchLength = 0
    }

    private val root = Node()

    init {
        for (word in words) {
            var node = root
            for (char in word) {
                node = node.children.getOrPut(char) { Node() }
            }
            node.matchLength = word.length
        }
        buildFailureLinks()
    }

    private fun buildFailureLinks() {
        val queue = ArrayDeque<Node>()
        for (child in root.children.values) {
            child.failure = root
            queue.addLast(child)
        }

        // 按层构建，保证较短的后缀已经处理完毕。
        while (queue.isNotEmpty()) {
            val parent = queue.removeFirst()
            for ((char, child) in parent.children) {
                child.failure = advance(parent.failure, char)
                // 同一位置结束的短词会被最长词完全覆盖。
                child.matchLength = maxOf(child.matchLength, child.failure.matchLength)
                queue.addLast(child)
            }
        }
    }

    // 当前路径无法继续时，沿失败指针尝试更短的后缀，原文无需回退。
    private fun advance(start: Node, char: Char): Node {
        var node = start
        while (true) {
            node.children[char]?.let { return it }
            if (node === root) return root
            node = node.failure
        }
    }

    fun mask(text: String): String {
        if (words.isEmpty()) return text
        var node = root
        var masked: CharArray? = null
        for (index in text.indices) {
            node = advance(node, text[index])
            if (node.matchLength == 0) continue

            // 始终读取原文，只修改副本，保留重叠匹配。
            if (masked == null) masked = text.toCharArray()
            val end = index + 1
            masked.fill('*', end - node.matchLength, end)
        }
        return masked?.concatToString() ?: text
    }
}

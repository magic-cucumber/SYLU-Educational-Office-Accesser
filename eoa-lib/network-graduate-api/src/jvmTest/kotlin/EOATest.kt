package top.kagg886.eoa.test

import kotlinx.coroutines.runBlocking
import top.kagg886.sylu_eoa.api.graduate.EOAGraduateClient
import top.kagg886.sylu_eoa.api.v2.Storage
import javax.swing.ImageIcon
import javax.swing.JOptionPane
import javax.swing.SwingUtilities
import kotlin.properties.Delegates
import kotlin.test.Test

class EOARelatedTest {
    companion object {
        internal var client by Delegates.notNull<EOAGraduateClient>()
            private set

        suspend fun beforeAll() = run {
            this@Companion.client = EOAGraduateClient()
            client.init(
                object : Storage {
                    private var string: String? = null
                    override fun get(): String? = string

                    override fun set(value: String) {
                        string = value
                    }
                }
            )
            client.captchaHandler = { image ->
                var code: String? = null
                SwingUtilities.invokeAndWait {
                    code = JOptionPane.showInputDialog(
                        null,
                        arrayOf(ImageIcon(image), "请输入验证码"),
                        "登录验证码",
                        JOptionPane.PLAIN_MESSAGE
                    )
                }
                code?.trim() ?: error("已取消验证码输入")
            }
            client.login()
        }
    }

    @Test
    fun testEOAAllUnRelatedItem() = runBlocking {
        beforeAll()
        val calendar = client.getAllAvailableTerms()
        println(calendar)
    }
}

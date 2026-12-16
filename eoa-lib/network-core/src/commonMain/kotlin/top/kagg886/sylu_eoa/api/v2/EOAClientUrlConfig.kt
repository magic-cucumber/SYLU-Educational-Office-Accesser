package top.kagg886.sylu_eoa.api.v2

/**
 * ================================================
 * Author:     iveou
 * Created on: 2026/12/16 17:30
 * ================================================
 */

/**
 * 适用于App点击某些按钮的帮助页面
 *
 * @param forgetPasswordUrl 点击 忘记密码后 弹出的浏览器窗口
 * @param examStatusUrl 点击 考试统计 页面 教务网 超链接后 弹出的浏览器窗口
 */
data class EOAClientUrlConfig(
    val forgetPasswordUrl: String? = null,
    val examStatusUrl: String? = null,
) {

    companion object {
        val Default = EOAClientUrlConfig()
    }
}

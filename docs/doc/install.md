# 安装指南

EOA 支持 **Android 7.0+** 与 **iOS 16.2+**。Android 手机直接下载 APK 安装；iPhone 推荐通过苹果官方 **TestFlight** 安装（[跳至 iOS](#ios)）。

## Android

::: danger Android 版本红线与分包要求
自 **4.7.1** 版本起不再支持 **Android 6 及以下**系统。**Android 7.0 – 8.1 必须下载专用兼容包 `app-release-7.apk`**，混装常规包可能导致无法安装、闪退或界面底部黑边。
:::

请按手机系统版本选择对应安装包：

| Android 版本 | 对应安装包 | 下载地址 |
| :--- | :--- | :--- |
| **Android 9 及以上**（绝大多数机型） | 常规包 | [下载 `app-release.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release.apk) |
| **Android 7.0 – 8.1** | 专用兼容包 | [下载 `app-release-7.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release-7.apk) |
| **Android 6 及以下** | 不再支持 | — |

<div class="doc-steps">

1. **确认系统版本**：不清楚版本时，可展开下方说明快速查询。
2. **下载对应 APK**：按上表直接点击对应链接下载。
3. **点击完成安装**：在浏览器下载记录或手机「文件管理」中点开 `.apk`，按系统提示完成安装。

</div>

::: details 如何查看手机的 Android 版本？
1. 打开手机「设置」，下滑找到「关于手机」「关于本机」或「我的设备」。
2. 查看其中的「Android 版本」（鸿蒙系统也可在此查看兼容内核）。
3. 不同品牌菜单名略有差异，直接在设置顶部搜索框搜「Android 版本」最快。
:::

::: details 安装时提示「未备案 / 发现风险」或被「纯净模式」拦截怎么办？
由于 EOA 为开源应用、暂未上架手机厂商应用商店，华为/荣耀、小米、OPPO、vivo 等系统可能会弹出「未备案」「未知来源」或「发现风险」拦截提示。

只要安装包来自本文档链接或本项目 Gitee 发布页，放心选择 **继续安装** 或 **允许本次安装** 即可。若被华为/荣耀「纯净模式」直接拦截，可在系统设置搜索「纯净模式」，选择单次授权安装或临时关闭后再装。
:::

::: details 打开 EOA 后屏幕底部出现一大块黑边怎么办？
这通常是因为在 **Android 7.0 – 8.1** 设备上误装了常规包 `app-release.apk`。直接下载并覆盖安装兼容包 [`app-release-7.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release-7.apk) 即可解决。
:::

## iOS

安装前请确认 iPhone / iPad 系统为 **iOS 16.2 及以上**（查看路径：设置 → 通用 → 关于本机 → iOS 版本）。

::::tabs
=== 方式一：TestFlight 安装（推荐）

TestFlight 是苹果官方测试安装工具，最稳妥且支持一键更新，无需折腾电脑或证书。

<div class="doc-steps">

1. **安装 TestFlight**：用 Safari 打开 [EOA TestFlight 邀请页面](https://testflight.apple.com/join/PpvGHsA6)。若手机未装 TestFlight，先按提示或前往 App Store 免费下载，装好后返回邀请页。

   ![App Store 中的 TestFlight](./install.assets/IMG_5264.png)

2. **跳转 TestFlight**：在邀请页点击「在 TestFlight 中查看」，系统会自动拉起 TestFlight。

   ![邀请页面中的查看按钮](./install.assets/IMG_5263.png)

3. **安装 EOA**：进入「SYLU - EOA」详情页后点击 **安装**，等待完成即可回到桌面打开。

   ![TestFlight 中的 EOA 安装页面](./install.assets/IMG_5262.png)

</div>

::: warning TestFlight 名额与 90 天有效期说明
- TestFlight 公开测试链接有苹果人数上限；如遇名额已满，可稍等开发者清理不活跃名额，或切至右侧「自签安装」标签页。
- 每个测试版有效期为 **90 天**，临期时打开 TestFlight 点击「更新」即可续期，本机课表与设置不会丢失。
:::

=== 方式二：自签安装（备用方案）

TestFlight 名额已满时可用个人 Apple ID 为 `.ipa` 签名安装。免费个人证书有效期 7 天，需定期在工具内续签（配好 SideStore 后可连 Wi-Fi 自动续签）。

::: warning 下载前提：需登录 GitHub 账号
自 **4.5.4** 版本起项目不再发布稳定版 `ios.ipa`，需从 GitHub Actions 下载构建产物；GitHub 仅允许**已登录账号**下载 Artifacts，操作前请先登录 GitHub。
:::

<div class="doc-steps">

1. **选择成功构建的提交**：登录 GitHub 后打开 [EOA GitHub Actions 页面](https://github.com/magic-cucumber/SYLU-Educational-Office-Accesser/actions)，点击最新一条**左侧为绿色对勾（构建成功）**的记录。

   ![GitHub Actions 流水线列表](./install.assets/github-actions-list.png)

2. **下载并解压 `ios.ipa`**：拉至页面底部 **Artifacts** 区域，点击 `ios.ipa` 右侧下载按钮获取压缩包并**解压**出 `.ipa` 文件。

   ![在 Artifacts 中找到并下载 ios.ipa](./install.assets/github-actions-artifacts.png)

3. **使用 SideStore 安装**：打开 [LiveContainer / SideStore 安装教程](https://livecontainer.github.io/zh-CN/docs/installation/lc_sidestore#%E6%96%B9%E6%B3%95-2iloader)，按其中的「方法 2：iLoader」将解压得到的 `.ipa` 装入 iPhone 即可。

</div>
::::

## 装好之后，下一步做什么？

<DocGrid :cols="2">
  <DocCard title="走完首次欢迎向导" desc="不到 1 分钟完成主题配色、协议确认与新手引导选择。" badge="第 1 步" link="/welcome" />
  <DocCard title="登录学校教务网" desc="使用教务网学号密码登录，自动同步当前学期课表与成绩。" badge="第 2 步" link="/login" />
</DocGrid>

# 安装指南

EOA 同时支持 **Android** 和 **iOS**。Android 手机可以直接下载安装包安装；iPhone 推荐通过苹果官方的 **TestFlight** 安装，简单又省心。

::: tip 系统版本支持一览
- **Android**：需要 **Android 7.0 及以上**版本，并且要按手机的系统版本选择对应的安装包。
- **iOS**：需要 **iOS 16.2 及以上**版本，可以直接跳到 [iOS 安装步骤](#ios)。
:::

## Android

::: danger Android 版本红线与分包要求
1. 自 **4.7.1** 版本起，EOA 已不再支持 **Android 6 及以下**系统。
2. 如果我们的手机是 **Android 7.0 到 Android 8.1**，**必须**下载专用兼容包 `app-release-7.apk`，不能装常规的 `app-release.apk`，否则可能出现无法安装、闪退或界面显示异常的问题。
:::

Android 端不用借助第三方商店，按下面三步就能装好：

::::tabs
=== 1. 确认系统版本

不同系统版本对应的安装包不一样，动手下载前我们先花几秒钟确认一下手机的系统版本。

::: tip 如何查看手机的 Android 版本
一般可以在手机系统里这样找到：

1. 打开手机的 **「设置」**。
2. 往下滑找到 **「关于手机」**、**「关于本机」** 或 **「我的设备」**。
3. 查看其中的 **「Android 版本」**（如果是鸿蒙系统，也可以在这里查看对应的兼容内核或直接搜索）。

不同品牌手机的菜单名字略有差别，如果一时没找到，直接在设置顶部的搜索框里搜「Android 版本」最快。
:::

=== 2. 下载安装包

按确认好的系统版本选择对应的安装包下载：

- **Android 9 及以上**（绝大多数近几年的手机）：点击下载 [`app-release.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release.apk)
- **Android 7 到 Android 8（含 8.1）**：点击下载 [`app-release-7.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release-7.apk)

=== 3. 完成安装

下载完成后，在浏览器下载列表或手机的「文件管理」里找到刚下好的 `.apk` 文件，点一下即可启动系统安装器，按屏幕提示完成安装。

::: warning 国产手机「纯净模式」与安装风险提示
由于 EOA 是开源应用、目前未上架各大手机厂商的应用商店，华为/荣耀、小米、OPPO、vivo 等国产系统在安装时经常会弹出 **「未备案」**、**「未知来源」** 或 **「发现风险」** 等拦截提醒。

只要安装包是从本文档链接或本项目 Gitee 发布页下载的，我们就放心选择 **「继续安装」** 或 **「允许本次安装」**。如果被华为/荣耀的 **「纯净模式」** 直接拦住，可以先到系统设置里搜索「纯净模式」，选择单次授权安装或临时关闭后再装。
:::
::::

安装完成并打开 EOA 后，如果发现界面显示一切正常，就可以直接开始使用了；如果碰到了下面这种少见的画面异常，也很好处理：

::: warning 如果打开后底部出现一大块黑边
要是打开 EOA 后发现屏幕最下方有一大块黑边，通常是因为我们在 **Android 7 到 Android 8** 的手机上误装了面向 Android 9+ 的安装包。

遇到这种情况不用慌，直接下载并覆盖安装 [`app-release-7.apk`](https://gitee.com/kagg886/sylu-educational-office-accesser/releases/download/latest/app-release-7.apk) 这个特供兼容版就能解决。
:::

## iOS

安装前，我们先确认一下自己的 iPhone 或 iPad 系统版本是否达到 **iOS 16.2 及以上**。

::: tip 如何查看 iPhone 的 iOS 版本
打开手机的 **「设置」** → **「通用」** → **「关于本机」**，查看 **「iOS 版本」** 一栏即可。
:::

### 方式一：使用 TestFlight 安装（推荐）

TestFlight 是苹果官方提供的应用测试安装工具，用它装 EOA 最稳妥，后续有新版本也能一键更新，不需要折腾电脑或证书。

::::tabs
=== 1. 安装 TestFlight

先在 iPhone 上用 Safari 浏览器打开 [EOA 的 TestFlight 邀请页面](https://testflight.apple.com/join/PpvGHsA6)。如果手机里还没有装过 **TestFlight**，先点页面提示或自己去 App Store 搜索并免费下载 **TestFlight**，装好后再回到刚才的邀请页面。

![App Store 中的 TestFlight](./install.assets/IMG_5264.png)

=== 2. 跳转 TestFlight

回到邀请页面后，点击页面中的 **「在 TestFlight 中查看」**，系统会自动帮我们拉起 TestFlight 应用。

![邀请页面中的查看按钮](./install.assets/IMG_5263.png)

=== 3. 安装 EOA

跳转到 TestFlight 后，我们会看到 **SYLU - EOA** 的详情页，直接点击 **「安装」**，等进度条转完回到桌面就能打开使用了。

![TestFlight 中的 EOA 安装页面](./install.assets/IMG_5262.png)
::::

::: warning TestFlight 名额与测试版有效期说明
- 苹果对 TestFlight 公开测试链接有人数上限，如果偶尔提示名额已满，可以稍等开发者清理不活跃名额，或先使用下面的自签安装。
- TestFlight 里的每个测试版本都有 **90 天有效期**，快到期时直接打开 TestFlight 点击 **「更新」** 即可续期，我们在 EOA 里保存的课表和设置不会丢失。
:::

### 方式二：自签安装（备用方案）

如果因为 TestFlight 名额已满或其他原因暂时用不了 TestFlight，我们也可以选择 **自签安装**。

简单来说，自签安装就是用我们自己的普通 Apple ID 给 EOA 的 `.ipa` 安装包临时盖一个个人签名，再装到自己的 iPhone 上。因为个人免费证书本身有苹果规定的 7 天有效期，所以每隔几天需要在工具里点一下续签（按教程配置好 SideStore 后可以在手机上连 Wi-Fi 自动续签）。

::: warning 版本来源与 GitHub 账号说明
- 自 **4.5.4** 版本起，项目不再提供稳定版 `ios.ipa` 发布包；如需使用 `.ipa` 自签安装，需要前往 EOA 的 GitHub 仓库下载流水线（GitHub Actions）产出的构建文件。
- GitHub 仅允许**已登录的账号**下载 Actions 流水线构建产物，操作前请先准备并登录一个 **GitHub 账号**。
:::

准备好 GitHub 账号后，按下面三步即可完成下载与安装：

::::tabs
=== 1. 打开 Actions 并选择提交

登录 GitHub 账号后，前往 EOA 的 [GitHub Actions 页面](https://github.com/magic-cucumber/SYLU-Educational-Office-Accesser/actions)，在流水线列表中点击选择一个**构建成功（左侧为绿色对勾）**的最新提交记录。

![GitHub Actions 流水线列表](./install.assets/github-actions-list.png)

=== 2. 下载并解压 ios.ipa

进入该次构建页面后，将页面**往下拉**找到底部的 **Artifacts** 区域，点击 **`ios.ipa`** 右侧的下载按钮获取压缩包；下载完成后将其**解压**，取出里面的 `.ipa` 安装包文件。

![在 Artifacts 中找到并下载 ios.ipa](./install.assets/github-actions-artifacts.png)

=== 3. 使用 SideStore 安装

打开 [LiveContainer / SideStore 安装教程](https://livecontainer.github.io/zh-CN/docs/installation/lc_sidestore#%E6%96%B9%E6%B3%95-2iloader)，按照教程中的 **「方法 2：iLoader」**，把刚才解压得到的 `.ipa` 文件安装到我们的 iPhone 上即可。
::::

::: tip 装好之后，下一步做什么？
安装成功后，打开桌面上的 **EOA** 图标，先按屏幕走完简短的首次欢迎向导（详见 [欢迎指南](./welcome.md)），接着就可以对照 [登录教务网](./login.md) 完成登录、同步我们的课表和成绩啦！
:::

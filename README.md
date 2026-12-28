# Hyper Passkey

本项目是 [freefrank/hypernative](https://github.com/freefrank/hypernative) 的 fork，已独立维护，不再自动同步上游。

LSPosed / Xposed 模块，让国行 HyperOS 恢复 Android 原生行为：

- **原生文件选择器**：`ACTION_OPEN_DOCUMENT` 不再被系统改道到小米文件管理，直接使用 Android DocumentsUI。
  小米文件管理本身可以正常安装和使用。
- **第三方 passkey / 密码管理器**（可替代 [howard20181 的 HyperPasskey](https://github.com/howard20181)）：
  - 设置的“密码和账号”中列出全部提供方（Bitwarden、Firefox、Google…），可设为首选并打开其设置；
  - 阻止手机管家把默认自动填充 / passkey 提供方重置为小米密码管理；
  - 凭据选择框使用 Google Play 服务的界面；
  - 跨设备（扫码 / hybrid）passkey 使用 Google 服务，而不是小米密码管理；
  - 扫一扫不再拦截 FIDO 二维码。
- **“密码和账号”入口**：HyperOS 设置里保留了 AOSP 的“密码、通行密钥和账号”页面，但没有任何入口。
  长按 Hyper Passkey 图标可直接进入“密码和账号”；模块界面里也可以把它作为独立快捷方式添加到桌面。
  （HyperOS 桌面不能正确处理一个应用的多个启动入口，所以这里用快捷方式，而不是第二个桌面图标。）

每一项都可以在模块界面里单独开关。界面使用 [Miuix](https://github.com/compose-miuix-ui/miuix)，支持简体中文、繁体中文、日文和英文。

## 兼容性

上游版本在以下环境测试过（2.0.0 的新界面和更新功能尚未在真机上验证）：HyperOS OS4.0.16.0.XBMCNXM（Android 17，平板）、Vector（LSPosed 分支）v2.2 + NeoZygisk、KernelSU。

模块使用 [libxposed](https://github.com/libxposed/api) 现代 API（目标版本 102），要求框架支持 API 101 或更高（Vector 2.0+）；不再支持只有旧版 Xposed API 的框架。

## 安装

从本仓库的 [Releases](https://github.com/Lucas04-nhr/HyperPasskey/releases) 下载 APK。LSPosed 模块仓库中的 `pro.dotslash.hypernative` 是上游版本，与本应用包名不同；请不要同时启用两者。

1. 安装 APK，在 LSPosed 中启用。作用域只能在**系统框架**、**设置**、**手机管家**、**扫一扫**这四项中选择，不能添加其他应用。使用全部功能需要四项都勾选；不需要的项可以取消，对应的功能随之失效。
2. **重启手机**（文件选择器、凭据选择界面、跨设备 passkey 在 system_server 中生效）。
3. 如果之前装了 howard20181 的 HyperPasskey，请停用它，避免重复 hook。

Vector CLI（root）：

```sh
C=/data/adb/lspd/cli
$C scope set top.lucas04.hyperpasskey system/0 com.android.settings/0 com.miui.securitycenter/0 com.xiaomi.scanner/0
$C modules enable top.lucas04.hyperpasskey
```

模块的“设置 > 状态”会显示当前的首选 passkey 提供方。这个值（`credential_service_primary`）是隐藏的系统设置项，
Android 12 起普通应用无权读取；模块在 SettingsProvider 中只对本应用放行这几个键（重启后生效）。
也可以在 KernelSU / Magisk 中给 Hyper Passkey 授予 root 作为备用。

### 首次启动与隐私声明

- 首次打开应用时会显示引导页。阅读到声明末尾并输入其中的 6 位验证码，表示同意后才能使用；在此之前应用不会联网。
- 同意只针对应用界面。模块的功能默认开启，在 LSPosed 中启用并重启后即生效，与是否同意无关。
- 在“关于”页可以重新查看声明和引导页，也可以撤回同意。撤回会立即关闭全部功能并退出应用，不需要 Root 或重启；再次同意后会恢复原来的功能开关。

### 故障排查与日志

- 连续点按首页状态卡片 7 次，打开故障排查页面。它逐项检查模块、作用域、系统 Hook、Google Play 服务和提供方，并提示下一步。各进程的 Hook 安装结果读自系统日志，需要 Root。
- 在故障排查页面导出日志，或在“关于”页连续点按应用图标 7 次。压缩包保存在“下载”文件夹，包含本模块的日志，以及机型、系统版本、模块作用域、开关和当前提供方。没有 Root 时不含模块日志。
- 也可以使用 `adb logcat -s HyperNative`（日志标签沿用上游名称）。

## 更新

- 应用内可以检查更新，分为稳定版（GitHub Releases）和 Nightly（每次提交的自动构建）两个通道。Nightly 通过 [nightly.link](https://nightly.link) 下载，它只支持 zip，因此应用会先校验 zip，再解出并校验其中的 APK，最后打开系统安装程序。
- **只改动界面的更新不需要重启。** 首页会比较正在运行的系统 Hook 与当前版本是否一致，只有不一致时才提示软重启（需要 Root，也可以直接重启手机）。
- 从 2.0.0 之前的版本更新时需要重启一次，因为旧版 Hook 不会报告自己的版本。
- LSPosed 自己的“模块已更新，请重启”通知无法区分改动内容，以本应用首页显示的状态为准。

## 实现

| 进程 | Hook | 作用 |
| --- | --- | --- |
| system_server | `ActivityTaskManagerServiceImpl.mayReferToFileExplore`（miui-services） | 原样返回 Intent，不改道到 `hyper.intent.action.OPEN_DOCUMENT` |
| system_server | `IntentFactory.getOemOverrideComponentName` | 返回 GMS `CredentialChooserActivity` |
| system_server | `RequestSession` 构造函数 | `mHybridService` 设为 GMS `RemoteService` |
| 设置 | `DefaultCombinedPreferenceController.getCombinedProviderInfos`、`DefaultCombinedPicker.setDefaultKey`、`CredentialManagerPreferenceController$N.onLeftSideClicked` | 调用期间把 `miui.os.Build.IS_INTERNATIONAL_BUILD` 临时设为 true（Unsafe 写静态字段） |
| 手机管家 | `Settings.Secure.putString` / `putStringForUser` | 丢弃对 `autofill_service`、`credential_service`、`credential_service_primary` 的写入 |
| 扫一扫 | `MiFiDoBean.getAppPackageName` | 返回空字符串 |
| 设置存储（system_server） | `SettingsProvider.call`（`GET_secure`） | 仅对本应用读取 `credential_service*` / `autofill_service` 时以 system 身份执行（模块界面直接调用 `GET_secure`，绕过 `Settings.Secure` 客户端的隐藏键检查） |

配置通过 libxposed 的 remote preferences 共享给被 hook 的进程。模块未启用时界面中的开关不可用。

模块入口、API 版本和作用域在 `META-INF/xposed/` 中声明。设置存储运行在 system_server 中，由“系统框架”（`system`）作用域覆盖。

Hook 的代码、使用到的类和 `META-INF/xposed/` 会在构建时算出一个 SHA-256 指纹，写入 `Hook.java`。应用通过 SettingsProvider 读取 system_server 中的指纹并与自己的比较，以此判断是否需要重启。

## 构建

需要 JDK 21、Android SDK 37.2 和 Gradle 9.9.4（仓库不含 Gradle Wrapper）：

```sh
gradle :app:testDebugUnitTest :app:assembleRelease   # 输出 app/build/outputs/apk/release/app-release.apk
```

签名信息从环境变量 `SIGNING_STORE_FILE`、`SIGNING_STORE_PASSWORD`、`SIGNING_KEY_ALIAS`、`SIGNING_KEY_PASSWORD` 或 `local.properties` 中的 `signing.*` 读取，缺少时使用调试密钥。

- `src/`、`res/`、`META-INF/xposed/`：来自上游的 Hook、图标和模块信息，构建时把包名替换为 `top.lucas04.hyperpasskey`。
- `app/`：应用界面、更新功能和四种语言的文字；`ui/`：与 Hyper eSIM 共用的 Miuix 界面代码。
- 应用图标和“密码和账号”快捷方式的图标是 `res/drawable/` 中的矢量图层（`ic_launcher_*.xml`、`ic_passwords_*.xml`），颜色取自系统动态取色。

## CI / Release

所有构建都由 [nightly.yml](.github/workflows/nightly.yml) 完成：

- 每次推送和每天定时构建 Nightly，作为 workflow artifact 上传（zip 内含 APK 及其 SHA-256）；已构建过的提交会跳过。
- 推送与 `app/build.gradle.kts` 中 `versionName` 一致的三段式标签（如 `v2.0.0`）时，构建稳定版并创建 Release，说明取自 [CHANGELOG.md](CHANGELOG.md)。
- 发布后请提高 `versionName`，否则后续 Nightly 会报错停止。

APK 名为 `HyperPasskey-v<版本>-nightly.<构建号>.apk` 或 `HyperPasskey-v<版本>-stable.<构建号>.apk`，artifact 与其同名，扩展名为 `.zip`；Release 直接提供 APK。签名密钥来自仓库 Secrets `KEYSTORE_BASE64` 与 `KEYSTORE_PASSWORD`；`SERVERCHAN_SENDKEY` 可选，用于推送构建结果。

## 许可

上游项目没有许可证，其代码的权利仍属于原作者。本 fork 的改动使用 GPL-3.0-or-later，取自其他项目的文件保留各自的许可证，详见 [NOTICE](NOTICE)。

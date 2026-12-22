# 开源验证器 · 安卓移植版（OpenAuthenticator for Android）

基于鸿蒙版 [mroble/Authenticator](https://gitcode.com/mroble/Authenticator)（OpenAuthenticator V1.4.5）移植的原生 Android 二次验证令牌管理应用，使用 Kotlin 与经典 View 体系编写，无 Compose 依赖。

- 包名：`com.openauthenticator.android`
- 版本：`1.4.5-android.1`（versionCode `1000048`）
- 系统要求：Android 8.0（API 26）及以上，targetSdk 34，compileSdk 35
- 许可证：MIT（与上游一致）

## 功能

| 模块 | 内容 |
| --- | --- |
| 令牌列表 | 「令牌 / 我的」胶囊底栏、「令牌」大标题、搜索框、卡片（首字母圆形图标、名称（发行方）、分组验证码、圆环倒计时与秒数、HOTP 显示 HOTP 标记）、「- 共N个 -」页脚、空状态、右下角 + 悬浮按钮（录入 / 扫码 / 导入） |
| 令牌操作 | 点击复制验证码；长按菜单：置顶、编辑、删除（二次确认）、HOTP「下一组」（当前计数器 +1） |
| 算法 | TOTP / Steam（5 位 Steam 字母表，支持 Base64 密钥）/ HOTP；SHA1、SHA3（SHA3-256，低版本系统有纯 Kotlin Keccak 兜底）、SHA224、SHA256、SHA384、SHA512；30 / 60 秒步长；4 / 6 / 8 位（Steam 固定 5 位） |
| 新增 / 编辑 | 圆形首字母图标实时预览、名称、发行方、密钥（可切换明文）、类型 / 算法 / 令牌长度 / 刷新时间下拉、HOTP 计数器、与鸿蒙版一致的密钥校验与错误提示、按类型自动约束选项 |
| 扫码 | Camera2 + ZXing 相机预览取景框；支持 `otpauth://`、`otpauth-migration://`（Google Authenticator 迁移）、JSON、Steam maFile；支持从图库选图识别 |
| 导入 | 文件选择器多选：JSON（本应用 / 鸿蒙版导出 / Aegis / 2FA Authenticator Pro 等）、TXT 单列密钥、CSV / TSV / 分号（含表头与位置列）、otpauth 行、Google 迁移 URI、Steam maFile（sda）；去重校验、Steam 数据合并；也支持通过 `otpauth://` 链接直接添加 |
| 导出 | JSON 备份（与鸿蒙版完全相同的 schema：`encrypted / exportDate / app / format=otpauth-uri / version=2 / uris / tokens`，两边可互相导入）；逐令牌 otpauth 二维码 PNG（选择文件夹一次性批量导出） |
| 「我的」与设置 | 备份导出、外观与主题（深色模式：跟随系统 / 深色 / 浅色；6 套主题色：柠檬黄、奶油黄、鼠尾草绿、雾霾蓝、灰豆沙粉、清透炭黑；显示下一组令牌）、功能与安全（语言：跟随系统 / 简体中文 / 繁體中文 / English(US) / English(UK)；应用锁定：开启时校验系统锁屏，切后台 60 秒后重新锁定）、开源地址、用户协议、隐私声明、关于 |
| 安全 | 令牌落盘前使用 Android Keystore 内 AES-256-GCM 密钥加密（`tokens.dat`），`allowBackup=false` |

配色、圆角、间距、卡片高度等视觉参数取自鸿蒙版 `Index.ets`（页面底色、卡片色、主次文字色、搜索框、分割线、主题色深浅两套色值、倒计时 5 秒变色等）。简体 / 繁體 / English 三语文案中，繁体与英文译文直接取自鸿蒙版 `LocaleText.ets`。

## 与鸿蒙版的差异（未移植部分）

以下依赖 HarmonyOS 或工作量较大的子系统未包含在本安卓版：

- 华为账号登录、云空间同步、手表端 / 局域网同步、智感握姿、防窥保护（均为鸿蒙系统能力）
- Steam 生态功能：账号登录、交易确认、市场上架、库存管理、SDA 加密解密（Steam 令牌的生成、maFile 导入/导出、steamData 备份均保留）
- 桌面服务卡片（Android 小组件）
- 自定义背景图、自定义令牌图标图片（安卓版为自动首字母圆形图标）、双列/单列切换、导入/导出时逐令牌勾选（安卓版导入自动合并全部、导出全部令牌）

## 安装

从 [Releases](../../releases) 下载 APK，或在本地构建（见下文）。APK 使用 debug 证书签名，安装时需允许「安装未知来源应用」。

每次推送到 `main` 分支，GitHub Actions 会自动运行单元测试、构建 APK 并发布到 Releases（工作流见 `.github/workflows/release.yml`，发行说明见 `.github/RELEASE_NOTES.md`）。

## 从鸿蒙版迁移数据

1. 鸿蒙版：我的 → 备份导出 → 选择全部令牌 → 导出 JSON，把文件传到安卓手机；
2. 安卓版：我的 → 备份导出 → 导入备份 → 从文件导入，选中该 JSON 即可（反之亦然，安卓导出的 JSON 也能被鸿蒙版导入）；
3. 或在鸿蒙版里把二维码导出 / 显示出来，用安卓版「扫码」或「从图库选择二维码」识别。

## 构建

要求 JDK 17、Android SDK（platform 35、build-tools 35.0.0），Gradle 8.7（AGP 8.6.1、Kotlin 1.9.24）。

```bash
# 复制 local.properties.example 为 local.properties 并写入 sdk.dir，然后：
gradle :app:assembleDebug :app:testDebugUnitTest
```

仓库未附带 Gradle Wrapper 二进制，请使用本机已安装的 Gradle 8.7（或 Android Studio 打开工程自动同步）。

产物：`app/build/outputs/apk/debug/app-debug.apk`。

## 源码结构

```
app/src/main/java/com/openauthenticator/android/
├── App.kt
├── crypto/
│   ├── Totp.kt                 # TOTP / HOTP / Steam 码算法（Totp.ets 移植）
│   └── Keccak.kt               # SHA3-256 与 HMAC-SHA3-256 兜底实现
├── model/
│   └── TokenRecord.kt          # 令牌与 SteamGuardData 数据模型
├── data/
│   ├── ImportExport.kt         # 导入解析、otpauth 生成、导出 JSON、maFile
│   ├── GoogleAuthMigration.kt  # Google Authenticator 迁移协议
│   ├── TokenStore.kt           # Keystore AES-GCM 本地加密存储
│   └── SettingsStore.kt        # 设置
└── ui/
    ├── Theme.kt / Ui.kt / I18n.kt
    ├── MainActivity.kt         # 令牌 + 我的 + 底栏 + 应用锁
    ├── AddTokenActivity.kt / SettingsActivity.kt
    ├── BackupActivity.kt / ScanActivity.kt
    └── TokenCardView.kt / CountdownRingView.kt / TokenAdapter.kt
app/src/main/assets/i18n/      # 三语文案（zh-Hant.json / en.json，简体即 key 本身）
app/src/test/...                # 22 个 JVM 单元测试
```

单元测试覆盖：RFC 6238 / RFC 4226 测试向量、SHA224 / SHA384 / SHA3-256 / HMAC-SHA3-256、Steam 码向量、otpauth / Google 迁移 / JSON / CSV / maFile 解析、导出回环、合并去重。

## 验证状态

- Gradle 构建成功；22 项单元测试全部通过；Android Lint 0 error。
- 界面交互、相机扫码、Keystore 加密存储等真机路径尚未在实机验证，欢迎反馈 Issue。

## 致谢

- 上游项目：[mroble/Authenticator](https://gitcode.com/mroble/Authenticator)（MIT）
- 上游链接：用户协议与隐私声明 <https://gitcode.com/mroble/Tool_2FA/raw/main/cloud-hosting/public/user-agreement.html>

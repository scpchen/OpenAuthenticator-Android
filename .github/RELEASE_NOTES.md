# OpenAuthenticator for Android v1.4.5-android.1

基于鸿蒙版 OpenAuthenticator V1.4.5 移植的原生安卓版，首个发行版本。

## 本次内容

- TOTP / HOTP / Steam 令牌，支持 SHA1、SHA3、SHA224、SHA256、SHA384、SHA512
- 手动录入、相机扫码、从图库选二维码、文件导入（JSON / TXT / CSV / otpauth / Google 迁移码 / Steam maFile）
- JSON 备份导出（与鸿蒙版 schema 互通）与批量 otpauth 二维码导出
- 应用锁、深色模式、主题色、多语言（简体 / 繁體 / English）
- 令牌使用 Android Keystore AES-256-GCM 本机加密存储

## 安装包

- 文件名：OpenAuthenticator-1.4.5-android.1.apk
- 签名：debug 证书（安装时需允许未知来源）
- 系统要求：Android 8.0（API 26）及以上

## 说明

- 华为账号云同步、手表端、Steam 交易与库存等鸿蒙专属能力未移植，详见 README。
- 本 APK 由 GitHub Actions 从本仓库 main 分支源码直接构建，22 项单元测试全部通过。

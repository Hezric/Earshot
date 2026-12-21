# 耳畔 Earshot

[English](README.md) · [![CI](https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main)](https://github.com/Hezric/Earshot/actions/workflows/ci.yml) [![MIT](https://img.shields.io/badge/license-MIT-blue.svg)](LICENSE)

*声音去了哪里，抬眼就知道。*

从耳机到车载音响，耳畔能识别七类蓝牙音频设备，在 Android 状态栏里显示相应的图标。点一下已配对的设备，就能自己选图标，也能随时切回自动识别。偏好只存在手机上，应用不申请联网权限。

## 构建与安装

从 [耳畔 1.0.0](https://github.com/Hezric/Earshot/releases/tag/v1.0.0) 下载 `Earshot-1.0.0.apk`，按 `SHA256SUMS.txt` 核对摘要后安装。升级时请保持签名一致。如需自行构建，请按下文操作。

适用于 Android 12 及以上版本，主要面向三星 One UI。用 Git 克隆仓库，备好 Python 3.11+、wget、JDK 17（`JAVA_HOME`）、Android SDK（`ANDROID_HOME`）和 platform-tools。将 SDK 命令行工具加入 PATH，在仓库根目录执行以下命令。

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python build.py --fetch --keystore /path/to/your.keystore
adb install -r dist/Earshot.apk
```

请使用仓库外只含一把密钥的签名库。首次可用 `keytool -genkeypair -keystore /path/to/your.keystore -alias earshot -keyalg RSA -validity 10000` 创建，妥善保管以便日后升级。口令可按提示输入，或通过 `EARSHOT_STORE_PASS` 提供。若与已安装版本签名不符，请停止安装，保留原应用。

打开耳畔，允许访问附近设备、发送通知和后台运行。如需直接显示状态栏图标，请以 ADB 模式启动 [Shizuku](https://shizuku.rikka.app/) 并授权。也可以只用静默通知。[兼容性与工作原理](docs/features/badge.md)

## 交给智能体

把这段话发给你的智能体。

```text
请按 https://github.com/Hezric/Earshot 的说明构建耳畔。确认目标设备和本地签名库，执行 python build.py --fetch --keystore <路径> 和 adb install -r dist/Earshot.apk。签名不符就停止，不卸载原应用，不输出密钥或口令。用 adb shell pm path com.hezric.headphonebadge 核对安装结果。
```

## 测试

用 `python -B -m unittest` 检查词典和界面资源。运行 `python build.py --fetch` 还会执行 Java 测试并生成未签名 APK，签名后才能安装。首次下载依赖后可用 `python build.py` 离线构建。

[参与贡献](CONTRIBUTING.md) · [MIT 许可](LICENSE) · [Shizuku API 许可](assets/licenses/Shizuku-API.txt)

<p align="center"><img src="docs/images/icon.svg" alt="Earshot" width="88"></p>
<h1 align="center">耳畔 · Earshot</h1>
<p align="center">耳机连上了，抬眼就知道。</p>
<p align="center">
  <a href="https://github.com/Hezric/Earshot/releases/latest"><img src="https://img.shields.io/github/v/release/Hezric/Earshot?label=APK" alt="最新安装包"></a>
  <a href="https://github.com/Hezric/Earshot/actions/workflows/ci.yml"><img src="https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT"></a>
</p>
<p align="center"><a href="README.md">English</a> · <strong>简体中文</strong></p>

耳畔在状态栏标出已连接的蓝牙音频设备类型。戴上耳机，或是坐进车里，瞥一眼就知道手机连上了什么。设备识别和图标偏好都留在手机上，应用没有联网权限。

<p align="center"><img src="docs/images/status.zh-CN.png" width="435" alt="耳畔已识别真无线耳机，运行状态显示一切就绪"></p>

## 安装

在 Android 12 或更新版本上[下载最新 APK](https://github.com/Hezric/Earshot/releases/latest)，对照 `SHA256SUMS` 核验后安装。若系统提示签名不一致，请保留已安装的版本并核对来源。

### 交给助手安装

```text
从 https://github.com/Hezric/Earshot/releases/latest 下载最新耳畔 APK 和 SHA256SUMS。核验摘要并确认目标手机，用 adb install -r 安装，再用 adb shell pm path com.hezric.headphonebadge 验证。签名不匹配时停止，保留原应用，不索取签名密钥。
```

## 使用

允许访问附近设备、发送通知和后台运行，再连接蓝牙音频设备。点按已配对设备，可以从七种图标中选择，也可以恢复自动识别。

支持的 One UI 设备可在 ADB 模式下启动 [Shizuku](https://shizuku.rikka.app/) 并授权耳畔，直接显示状态图标。其他情况下，图标通过静默通知显示。详见[兼容性与恢复](docs/features/badge.md)。

## 从源码构建

准备 Git 工作副本、Python 3.11+、wget、JDK 17（`JAVA_HOME`）、Android SDK（`ANDROID_HOME`）及平台工具。请在仓库外保存自己的单密钥签名库，升级时沿用。

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python -B -m unittest
python build.py --fetch --keystore /path/to/your.keystore
adb install -r dist/Earshot.apk
```

按提示输入密码。首次下载依赖后，运行 `python build.py` 即可离线测试并生成未签名 APK。随包依赖见 [Shizuku API 许可](assets/licenses/Shizuku-API.txt)。

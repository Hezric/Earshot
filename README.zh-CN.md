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

### 交给智能体

如果智能体能连接你的手机，可以把下面这段话发给它。

```text
从 https://github.com/Hezric/Earshot/releases/latest 下载最新耳畔 APK 和 SHA256SUMS。核对文件的 SHA-256 并确认目标手机，用 adb install -r 安装，再用 adb shell pm path com.hezric.headphonebadge 验证。签名不匹配时停止，保留原应用，不索取签名密钥。
```

## 使用

允许访问附近设备、发送通知和后台运行，再连接蓝牙音频设备。主界面可直接选常用图标。窄屏点「设置」查看已记住的设备。点按已配对设备，可以从七种图标中选择，也可以恢复自动识别。

支持的 One UI 设备可在 ADB 模式下启动 [Shizuku](https://shizuku.rikka.app/) 并授权耳畔，授权后自动开启右侧图标。关闭增强可恢复左侧通知。其他情况下，图标通过静默通知显示。详见[兼容性与恢复](docs/features/badge.md)。

### 备份

在「配置备份」中可以备份或恢复手动选择的图标。备份文件里有蓝牙设备地址，请妥善保管。导入后，原有的手动选择会全部替换。使用 ADB 时，请先看[操作说明和限制](docs/features/badge.md#managed-backups)。

## 从源码构建

准备已初始化 `vendor/sill` 的 Git 工作副本（`git submodule update --init --recursive`）、Python 3.11+、wget、JDK 17（`JAVA_HOME`）、Android SDK（`ANDROID_HOME`）及平台工具。请在仓库外保存自己的单密钥签名库，升级时沿用。

```sh
sdkmanager "platforms;android-35" "build-tools;35.0.1"
python -B -m unittest
python build.py --fetch --keystore /path/to/your.keystore
adb install -r dist/Earshot.apk
```

按提示输入密码。首次下载依赖后，运行 `python build.py` 即可离线测试并生成未签名 APK。随包依赖许可见 [Shizuku API](assets/licenses/Shizuku-API.txt) 与 [Sill](assets/licenses/Sill.txt)。

## 发布签名

[发布工作流](.github/workflows/release.yml) 核对带签名的附注标签 `vX.Y.Z`、主分支历史和清单版本，再签署 `Earshot-X.Y.Z.apk` 并生成 `SHA256SUMS`。两个文件均附有构建溯源证明，可逐个用 `gh attestation verify FILE --repo Hezric/Earshot` 核验。手动发布前，下载工作流产物，核对摘要，确认 APK 签名证书与上次可信版本一致。

在仓库的 Actions Secrets 中设置四项。将 PKCS12 原始字节按标准 Base64 编成单行，填入 `RELEASE_KEYSTORE_BASE64`。库口令填入 `RELEASE_KEYSTORE_PASSWORD`，私钥别名填入 `RELEASE_KEY_ALIAS`，私钥口令填入 `RELEASE_KEY_PASSWORD`。即使口令相同也要分别填写。

<p align="center"><img src="docs/images/icon.svg" alt="Earshot" width="88"></p>
<h1 align="center">耳畔 · Earshot</h1>
<p align="center">耳机连上了，抬眼就知道。</p>
<p align="center">
  <a href="https://github.com/Hezric/Earshot/releases/latest"><img src="https://img.shields.io/github/v/release/Hezric/Earshot?label=APK" alt="最新安装包"></a>
  <a href="https://github.com/Hezric/Earshot/actions/workflows/ci.yml"><img src="https://github.com/Hezric/Earshot/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-blue.svg" alt="MIT"></a>
</p>
<p align="center"><a href="README.md">English</a> · <strong>简体中文</strong></p>

戴好耳机，正要按下播放，手机还连着车里的音响吗？

**与 Android 自带的蓝牙面板相比，耳畔有什么不同？**

用系统蓝牙面板查看连接对象，要先下拉再点开设备列表。耳畔把设备类型直接显示在状态栏里，耳机、音箱和汽车各有自己的图标。换设备，图标也跟着换。识别有误时，改一次就能记住。

<p align="center"><img src="docs/images/status.zh-CN.png" width="840" alt="耳畔浅色与深色双栏界面，自动识别 Luna Buds 为真无线耳机，状态栏右侧显示耳塞图标"></p>

## 安装

支持 Android 12 及以上版本。推荐用 [Obtainium](https://github.com/ImranR98/Obtainium) 添加 `https://github.com/Hezric/Earshot`，安装耳畔，系统允许时还可开启自动更新。也可以[直接下载最新版 APK](https://github.com/Hezric/Earshot/releases/latest)。

## 使用

允许访问「附近设备」，耳畔才能读取设备名称。如果图标更新不及时，可以在系统设置中解除后台运行限制。

- **设备类型**首选「自动识别」。识别有误时，可手动选择真无线、头戴式、开放式、颈挂式、音箱、车载或其他音频。
- **已记住的设备**会随屏幕空间调整显示条数。点按设备可更换图标，或点「重置」恢复自动识别。选择「忽略」后该设备不再影响状态栏图标，但仍保留在列表中并标为已忽略，可随时改回。点「查看全部」管理完整列表。删除记录会保留系统蓝牙配对。
- **状态栏图标**默认「关闭」。选「左侧」需允许通知，图标通过静默通知显示。选「右侧」可在[支持的机型](docs/features/badge.md)上显示原生图标，需以 ADB 模式启动 [Shizuku](https://shizuku.rikka.app/) 并授权。
- **声音保护**从入口弹出底部面板：宽屏锚定在右栏，窄屏从屏幕底部弹出。**断开蓝牙时自动静音外放**默认开启：蓝牙音频断开、声音切回手机外放时，媒体音量只会归零一次；之后自己按音量键调大，不会再次被按回去。**连接蓝牙时自动限高音量**默认开启：连上蓝牙音频设备时，若媒体音量达到保护阈值（默认 60%），会一次性降到目标音量（默认 20%）；此后手动调节不会受到干预。**限制蓝牙最高音量**默认关闭：开启后，蓝牙音频播放期间音量始终不超过上限（默认 60%，可在 20%–90% 间调整），后续手动调高也会被拉回。任意一项保护开启时，主徽章的设备剪影后会叠出一面盾牌；全部关闭后，盾牌退场，恢复原本的徽章。

## 备份与隐私

宽屏下，设置就在右栏。窄屏下，点右上角的齿轮打开设置。点主界面底部的「关于」可查看版本和 GitHub 项目链接。在「配置备份」中可导出手动选择的图标和声音保护设置，导入时会替换这些内容。文件含蓝牙地址，请妥善保管。

耳畔在手机上识别设备，没有联网权限。

[参与贡献或从源码构建](CONTRIBUTING.md) · [MIT 许可证](LICENSE)

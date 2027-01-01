# 肥鱼助手

为 Android 手机开发的中文语音助手。说「肥鱼肥鱼」即可唤醒，也能从桌面搜索栏或系统助理入口打字提问。语音唤醒可以朗读答复，按键和文字入口默认静音。

[**下载最新版 APK**](https://github.com/Ling-LA/FeiyuAssistant/releases/latest/download/FeiyuAssistant-arm64-v8a.apk) · [版本记录](https://github.com/Ling-LA/FeiyuAssistant/releases) · [SHA-256 校验文件](https://github.com/Ling-LA/FeiyuAssistant/releases/latest/download/FeiyuAssistant-arm64-v8a.apk.sha256)

适用于 Android 11 及以上的 arm64-v8a 手机，主要测试设备为小米 15 Pro。安装包内含离线模型和「大肥鱼」音色，建议使用 Wi-Fi 下载。下载后打开 APK 安装，在「模型」填写自己的接口与密钥。

后续公开版使用同一发布签名，可直接覆盖更新。自行编译的版本和个人版本可能使用不同签名。如果手机提示签名冲突，请先备份配置，避免卸载造成数据丢失。

## 可以怎么用

| 场景 | 操作 |
| --- | --- |
| 日常问答 | 在「模型」里填写 OpenAI 兼容接口和模型名，再问「为什么海水是咸的」 |
| 看懂屏幕 | 唤醒后直接问「屏幕上这个是什么」，也可以在屏幕上画圈选取局部。图片识别需要支持视觉的模型 |
| 搜索文件 | 在「文件检索」开启本机索引，按名称、路径、文档正文、图片文字或录音内容查找 |
| 连续对话 | 在首页启用，选择空闲收起时间。说「结束对话」结束本轮 |
| 手机操作 | 管理日程、启动应用、控制手电筒。智能家居通过自行配置的 Home Assistant 接入 |
| 后台任务 | 配对 [DSH Go](https://github.com/ccch1mneyyy/dsh-Go) 的本机插件后，说「交给任务助手」并描述任务 |

后台任务完成时，原对话仍在就直接更新浮窗。浮窗收起后，屏幕顶部会显示答复摘要。点按展开全文，上划收起。摘要和详情跟随系统明暗，设备支持时使用窗口模糊。

## 从源码构建

使用 Windows、PowerShell 7、Python 3.11 或更高版本、JDK 21、Node.js 24、Android SDK Platform 36 和 Build Tools 36.0.0。设置 `ANDROID_HOME` 指向 SDK 目录，并将 JDK 的 `bin` 加入 PATH。无需 Android Studio 或 Gradle。

```powershell
git clone https://github.com/Ling-LA/FeiyuAssistant.git
Set-Location FeiyuAssistant
python prepare.py
.\v2\test\verify.ps1
node .\v2\test\worker.mjs
.\v2\build.ps1
```

首次运行准备脚本下载约 500 MB 的依赖，逐个校验 SHA-256 后还原模型与运行库。已下载文件缓存在 `.cache/`。之后可用 `python prepare.py --offline` 离线还原。可在 [Actions](https://github.com/Ling-LA/FeiyuAssistant/actions/workflows/build.yml) 手动运行编译检查。

| 版本 | 构建命令 | 本地输出 |
| --- | --- | --- |
| 默认，包含大肥鱼音色 | `.\v2\build.ps1` | `stage/v77-default/EchoCheck.apk` |
| 不含预置录音，使用系统音色 | `.\v2\build.ps1 -WithoutFishVoice` | `stage/v77-generic/EchoCheck.apk` |

默认版使用 [ref.pcm](v2/assets/fish/ref.pcm) 作为音色参考，[wake.pcm](v2/assets/fish/wake.pcm) 用于唤醒回应。两份文件均为 24 kHz、单声道、16 位小端 PCM。两个版本都可在「音色」页导入有权使用的音频。

首次编译会在本地生成测试签名。保留 `stage/test.jks` 可继续覆盖自己编译的版本。请自行保管正式签名，不要把密钥、生成的配对文件或个人配置提交到仓库。

## 自动发布

维护者在 [AndroidManifest.xml](v2/AndroidManifest.xml) 中同时递增 `versionName` 和 `versionCode`，随代码推送到 `main`。例如，2.10.1（77）的下一版可用 2.10.2（78）。应用内显示的版本号也来自这份清单。

- 首次发布或版本升高时，Actions 依次执行测试、编译、签名和验证。工作流将 APK 和校验文件上传到草稿，核对远端文件摘要后再公开，并生成对应的版本标签。
- 版本未变时只检查构建。任一版本号倒退，或只修改其中一项，发布检查会报错。已发布文件不会被覆盖。
- 也可在 Actions 中手动运行。默认只检查，勾选「发布尚未上线的新版本」可补发未上线的版本。不含预置录音的构建仅用于检查。
- 发布签名由 `android-release` 环境管理。[公开证书指纹](.github/scripts/release-cert.sha256) 可与 `apksigner verify --print-certs` 的输出核对。工作流不会使用本机的测试签名。

## 首次使用

1. 按需授权麦克风、通知、无障碍、日历或文件访问。无障碍用于显示浮窗、圈选和桌面入口。系统的麦克风指示和前台服务通知会保留。
2. 在「模型」配置自己的接口。语音唤醒、转写和文件索引在本机处理。向模型提问时，问题、选取的文件片段或识屏内容可能发送到所配置的服务。
3. 可选接入 DSH Go。在「连接」页生成并导入本机后台插件。MCP 工具配对包单独导入。配对文件含本机密钥，导入后请清理。
4. 如需按需恢复引擎，开启 DSH Go 的「打开 App 时自动启动」，授权 Shizuku 后在肥鱼「连接」页打开按需启动。该功能依赖系统支持临时私有副屏，仅在亮屏解锁时尝试。强行停止应用后可能需要手动恢复。

## 代码与依赖

- [功能与实现说明](v2/README.md) 涵盖唤醒、识屏、文件索引、语音合成和本机任务。
- [Android 源码](v2/src) 和 [DSH Go 插件](v2/assets/feiyu-plugin.mjs) 分别处理手机交互和配对任务。仓库内插件是模板，实际使用时由应用生成配对包。
- [模型准备脚本](prepare.py) 固定上游版本和校验值。语音合成使用 [ZipVoice 与 Vocos](https://k2-fsa.github.io/sherpa/onnx/tts/zipvoice.html)。其他依赖见 [第三方声明](v2/licenses) 和 [Shizuku 许可](v2/Shizuku-LICENSE.txt)。请分别核对模型、依赖和音色素材的使用条件。

# 对话助手 (ConvoAssistant)

一个**完全本地离线**的实时对话参谋 Android 应用:

- 点「开始」后开启录音,**实时**把语音转成文字
- 用 **VAD(静音检测)自动分段**,不同句子分开显示
- 用**声纹识别**区分说话人:把你自己的声纹「静音」,只对**别人**说的话生成回答
- 调用**你自己配置的大模型**(OpenAI 兼容接口),结合上下文生成「建议回答」
- 用 **TTS 念出来**,让你知道该怎么接话

语音识别(ASR)、声纹、分段全部基于 [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) 在设备本地运行,不联网。只有调用大模型那一步走网络(取决于你填的接口)。

> ⚠️ 使用前请注意:录音识别他人讲话在很多地区需要对方知情同意。是否合规使用由你自行负责。

---

## 构建方式(GitHub Actions,推荐)

你不需要在本地装 Android 环境。

1. 把本项目推到一个 GitHub 仓库(`main` 分支)。
2. 进入仓库的 **Actions** 标签页,等待 `Build APK` 工作流自动运行(或手动点 `Run workflow`)。
3. 运行结束后,在该次运行页面底部的 **Artifacts** 里下载 `convo-assistant-debug`,解压得到 `app-debug.apk`。
4. 传到手机安装(需允许「安装未知来源应用」)。

CI 会自动:下载 sherpa-onnx 的 AAR、下载 ASR/VAD/声纹三个模型并放进 `assets/`、用 Gradle 打包出 APK。

### 关于版本和下载地址

`.github/workflows/build.yml` 顶部用变量标注了所有下载地址。如果某个 URL 失效(上游改了 release),只需到
[sherpa-onnx releases](https://github.com/k2-fsa/sherpa-onnx/releases) 找到对应文件替换那几行:

- `SHERPA_VERSION` —— AAR 版本号
- ASR 模型 —— 双语流式 zipformer(zh-en)
- VAD 模型 —— `silero_vad.onnx`
- 声纹模型 —— 3D-Speaker / WeSpeaker 的 embedding 模型

> sherpa-onnx 的 Kotlin API 字段名在不同版本间偶有变化。如果 CI 在编译
> `AsrEngine.kt` / `VadEngine.kt` / `SpeakerEngine.kt` 时报构造参数错误,请对照
> 你所选 AAR 版本上游仓库里的示例 `MainActivity.kt` 调整字段名(调用流程不变)。

---

## 首次使用

1. 打开 App,授予**麦克风**和**通知**权限。
2. 进「设置」页,填入大模型 **Base URL / API Key / 模型名称**。
   - OpenAI: `https://api.openai.com/v1`
   - DeepSeek: `https://api.deepseek.com/v1`
   - 本地 Ollama: `http://<电脑IP>:11434/v1`(手机和电脑同网络)
3. 进「声纹」页,输入名称(例如「我」),点录制 4 秒并说话,把**自己的声纹**加进去。
   - 之后识别到你自己的声音只显示、不生成回答。
4. 回「实时」页点**开始**。对方说话 → 自动转写分段 → 生成建议回答并朗读。

---

## 工程结构

```
app/src/main/java/com/convo/assistant/
├── App.kt                     通知渠道
├── data/                      配置模型 + 持久化 (DataStore / JSON)
├── asr/                       sherpa-onnx 封装
│   ├── Assets.kt              把 assets 模型解压到 filesDir
│   ├── AsrEngine.kt           流式语音识别
│   ├── VadEngine.kt           静音检测 / 分段
│   ├── SpeakerEngine.kt       声纹 embedding + 余弦比对
│   └── EnrollRecorder.kt      声纹采集录音
├── llm/LlmClient.kt           OpenAI 兼容大模型客户端
├── tts/TtsSpeaker.kt          系统 TTS 朗读
├── pipeline/PipelineState.kt  UI<->Service 共享状态
├── service/RecognitionService.kt  前台服务:串起整条管线
└── ui/                        Compose 界面 (实时/声纹/设置)
```

## 已知可调项

- **声纹匹配阈值** `matchThreshold`(`RecognitionService.kt`,默认 0.5):调高更严格。
- **分段灵敏度**:`VadEngine.kt` 里 `minSilenceDuration`(默认 0.5s 静音断句)。
- **TTS 语言**:`TtsSpeaker.kt` 默认简体中文。

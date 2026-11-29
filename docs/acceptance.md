# Mneko 验收记录（docs/acceptance.md）

## 环境

| 项 | 值 |
|---|---|
| 主机 | Windows，PowerShell 5 |
| 基线 | Trime `v3.3.13`（`b5cad1a`） |
| JDK | Temurin 21.0.13 |
| Android SDK | Platform 37.0、Build-Tools 37.0.0、Platform-Tools 37.0.3、NDK 30.0.16248370、CMake 4.1.2 |
| Gradle | 9.8.1（本机直接调用发行版，不经 wrapper 下载） |
| 设备 | OnePlus `PKG110`，Android 15（SDK 35），arm64-v8a，已开 USB 调试 |
| 安装包 | `com.osfans.trime.debug` 3.3.13，产物 `dist/喵语-mneko-arm64-v3.3.13-debug.apk` |

### 工具链路径与网络说明

系统盘根目录与默认安装路径在本次执行环境中不可写，工具链安装在：

- JDK：`C:\Users\vitoriga\AppData\Local\Temp\mneko-toolchain\jdk21`
- Android SDK：`C:\Users\vitoriga\AppData\Local\Temp\mneko-toolchain\sdk`
- Gradle 发行版：`C:\Users\vitoriga\AppData\Local\Temp\mneko-toolchain\gradle-9.8.1`
- Gradle 用户目录：`C:\Users\vitoriga\AppData\Local\Temp\mneko-toolchain\gradle-home`

网络限制与对应处理：

- `dl.google.com` 的 PowerShell/Java 下载可能中断，SDK 组件改用 `googledownloads.cn` 镜像手工安装；
- Gradle 依赖通过 `GRADLE_USER_HOME/init.d/mirrors.gradle.kts` 指向阿里云 Maven 镜像（仓库外文件，不进入工程）；
- `github.com` 连接不稳定，`git submodule update` 未能拉取 librime 等子模块；
- 工作副本位于中文路径，`gradle.properties` 增加 `android.overridePathCheck=true`（仅关闭 AGP 路径检查）。

`trime/local.properties` 指向上述 SDK，属于本机文件，不应提交。

## 已执行

| 项 | 命令 | 结果 |
|---|---|---|
| 硬编码/合规扫描 | `python tools/check_hardcode.py` | **通过** |
| 材料库合规扫描 | 同上（含 `assets/mneko/kaomoji` 计数/长度/Emoji/重复/写死条目） | **通过**，12 个分类文件共 21,019 条 |
| Manifest 无 INTERNET | 由扫描脚本覆盖 | **通过** |
| 配置大小/颜文字/Emoji 校验 | 扫描脚本 + `MnekoConfigLoader.validate` | **通过** |
| Kotlin 编译 | `gradle :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| 单元测试 | `gradle :app:testDebugUnitTest` | **448 tests, 0 failures**（全量） |
| 材料库合并 | `KaomojiLibraryTest`（含真实 assets 加载） | **通过**：12 类细情绪共 21,019 条，neutral 为空，全部 ≤16 码点且无 Emoji |
| 情绪模型训练 | `python materials/emotion_model/train.py` | **通过**：生成 8,685 条原创语料，剔除评估集重合 185 条后训练 8,500 条；旧留出集 77.8%，全新留出集 67.2%；模型 433,476 bytes，sha256 `cb747c7c...9ff1` |
| 情绪模型加载 | `EmotionModelTest` + `MnekoConfigTest` | **通过**：资产 sha256 与配置一致，12 类可选，推理与 Python 训练侧一致 |
| 模型主导融合 | `EmotionFusionTest` + `MnekoCommitterTest` | **通过**：模型可覆盖规则细分类，模型 neutral 时抑制颜文字，低置信/无特征自动回退规则 |
| arm64 Debug APK | `gradle :app:assembleDebug -PbuildABI=arm64-v8a -x :app:installOpenCCData` | **BUILD SUCCESSFUL**（约 18.6 MB，含真实 Rime 共享数据） |
| 真机安装/启用 | `adb install -r` + `ime enable/set` | **成功**，默认输入法为 `com.osfans.trime.debug/...TrimeInputMethodService` |
| Rime 部署 | 主界面刷新按钮 / `am broadcast ... .action.DEPLOY` | **成功**，`luna_pinyin`、`luna_pinyin_simp`、`stroke` 共 3 个方案 `3 success, 0 failure` |

## 真机实测（2026-11-20）

| 场景 | 输入 | 结果 |
|---|---|---|
| 拼音输入 | 微信聊天框输入 `jin tian hao lei` | 候选正常，上屏「今天好累」 |
| 句末标点自动兜底 | 微信/测试框输入「好累啊。」后静置 | 约 1.2s 自动变「好累啊喵 (－o－) .zZ。」 |
| 单行框回车 | Trime 测试框输入「他今天好累啊」→ 完成 | 「他今天好累啊喵 ( - _ - ) zzZ」 |
| 情绪区分 | `累` / `会议` → tired；`好耶！！！` → happy | 颜文字取自对应情绪分组 |
| 多行框收起键盘 | 微信多行框输入「好累啊」不带标点 → 收起键盘 | 追加一次：`好累啊喵 (－o－) .zZ` |
| 重复收起键盘 | 重新唤起后再次收起（文本未变） | 不重复追加（精确文本幂等） |
| 光标在颜文字内部 | 光标点进上次插入的 `(－o－)` 中间再收起键盘 | 判重跳过，不插入到句子中间 |
| 无标点停顿追加 | 短信输入框输入「哈利好」（无标点）后静置 3s，键盘不收起 | 自动变「哈利好喵」；`idle_fallback_ms=2000` 生效 |
| 端侧语音追加 | 长按空格说话，松手结束，播放中文语音「今天好累啊。」 | 上屏「今天好累呀喵 ( - _ - ) zzZ」，无分词空格、单次追加，6s 后无重复 |

## 自测效果（2026-11-21，无语音）

用生产配置 + 真实材料库 + 真实模型，在纯 JVM 侧跑完整 `MnekoCommitter` 链路（不涉及语音、不涉及真机键盘），30 句典型输入全部 `ALLOWED`，细分类与回退符合预期。代表用例：

| 输入 | 上屏结果 | 细分类 |
|---|---|---|
| `今天的会议真的好长。` | `今天的会议真的好长喵 _( _* -﹏-)_。` | tired |
| `真的好耶！！！` | `真的好耶喵 d(•́u•̀)b！！！` | happy |
| `我要抱抱好不好嘛～` | `我要抱抱好不好嘛喵 / (•︿•) \～` | cute |
| `烦死了。` | `烦死了喵 ψ(・∀・＠)。` | angry |
| `我真的很喜欢你。` | `我真的很喜欢你喵 (≧3≦(ᴗ●ᴥ●)。` | love |
| `人家有点害羞。` | `人家有点害羞喵 (●මᴗමσ)σணღ*。` | shy |
| `我一个人好害怕。` | `我一个人好害怕喵 (ﾉllﾟДﾟllヽ)。` | fear |
| `头好痛。` | `头好痛喵 (///_ಥ)。` | pain |
| `笑死我了。` | `笑死我了喵 (｡-‿-)。` | happy |
| `这也能算完成任务。` | `这也能算完成任务喵 (｀ー´)ﾉ。` | speechless |
| `连续加班三天了。` | `连续加班三天了喵 Oo。.(・。・。)y-～。` | tired |
| `今天心情不错。` | `今天心情不错喵 ( ⋆ᗜ⋆)。` | happy |
| `收到文件了。` | `收到文件了喵。` | neutral，仅加喵 |

自测中发现 `连续加班三天了`、`今天心情不错` 最初只加喵，已补规则词条并加单测锁定。

## 语音输入实现（端侧离线）

| 项 | 实现 |
|---|---|
| 识别引擎 | Vosk 中文小模型（16kHz 单声道），模型随 APK 打包在 `assets/mneko/vosk-model-cn.zip`，首次使用解压到 `files/mneko-vosk-model-cn` |
| 权限 | 仅新增 `RECORD_AUDIO`；首次长按语音时由透明页 `MnekoVoicePermissionActivity` 申请 |
| 录音入口 | 长按空格（`VOICE_ASSIST`）开始，松手结束并上屏；长按不松手时受 `record_max_ms` 保护 |
| 识别结果整理 | 删除中文分词空格（`VoiceText.compact`），英文单词间保留一个空格 |
| 识别结果追加 | 先 `commitText` 上屏，再以 `VOICE_INPUT` 触发情绪判定与追加，多行输入框同样生效 |
| 外部语音回填 | 语音输入法写入整句（以句末标点收尾）后切回喵语键盘，`VoiceReturn` 判定为外部新增，延迟 350ms 追加一次 |
| 语音期间收起键盘 | `beginVoiceInput()` 置挂起态，识别期间键盘隐藏不触发追加 |
| 主题入口 | `VOICE_ASSIST` 加入 `更多` 固定按键条；`default`/`qwerty0`/`us_intl` 等布局空格长按绑定语音 |

## 构建注意事项

- `app/src/main/assets/shared` 下 14 个 YAML 在上游是 Git 符号链接，Windows 检出后变成仅含目标路径的文本，Rime 部署会失败（`copy on write failed; incompatible node type: schema_list`）。本地已用官方 v3.3.13 APK 内真实文件替换，这些文件在 git 中显示为已修改。
- GitHub 子模块不可达，原生库改用官方 v3.3.13 arm64 包内的 `librime_jni.so` 放入 `app/prebuilt/lib/arm64-v8a/`；OpenCC 词典从官方包提取到 `app/src/main/assets/shared/opencc/` 并跳过 `installOpenCCData`。

## 真机待办

| 项 | 原因 |
|---|---|
| 语音真人验收 | 需真人对设备近距离说话，确认短句识别准确率与静音自动结束（本次用 TTS 与桌面音箱验证链路） |
| 情绪模型真机验收 | 需在真机输入 12 类细情绪短句，确认模型主导时的颜文字分组符合预期 |
| 连续 20 句快速输入 | 观察重复追加、崩溃、OOM |
| `getTextBeforeCursor` 实测延迟 | 与 20ms 规则预算分开统计 |
| 飞行模式验收 | 需手动开飞行模式 |

## 已知差异

- 本机 `onFinishInputView` 的 `finishingInput` 恒为 `false`（切标签、按 Home、退出备忘录均已实测），因此追加改由"本轮提交过文字 + 收起键盘"触发；完全未输入过内容的旧文本不会被动追加。
- 设备未安装任何 `mode=voice` 的输入法子类型，系统 `RecognizerIntent` 也不可用；语音输入不再依赖二者，改用随包的端侧模型。
- APK 因内置中文模型（约 42MB）体积增至约 62MB；首次使用需解压到应用私有目录（约 66MB），期间提示"正在准备离线语音模型…"。
- 情绪模型约 423KB，随 assets 打包；加载失败、sha256 不符或格式异常时静默回退规则，用户无感知。
- 模型在"已见词根"的旧留出集上较可靠（主导子集精确率 95%），在全新留出集上准确率 67.2%、主导率 25%，因此对自然口语仍以回退规则为主，表现为宁可少加也不乱加。
- 训练脚本会在训练前剔除与评估集字符 3-gram 重合度 ≥0.34 的句子；此前的 80.6% / 84.7% 旧数字含重合样本，不可作为泛化指标。
- 情绪细分为 12 类（`love/shy/fear/pain` 独立），8 类粗情绪仍负责阈值；旧配置只写 8 类时，细分类自动回退粗类变体。
- 每次 `adb install -r` 后 ColorOS 会把默认输入法切回百度输入法，需要重新 `ime set`；首次启动还会进引导页，测试时需跳过。
- 跨字段幂等窗口为 5s，另有"追加后光标前文本完全未变"的精确幂等兜底。
- 物理键盘 ENTER 由宿主直接处理，输入法不可见，不在覆盖范围。

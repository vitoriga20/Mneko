# Mneko 验收记录（docs/acceptance.md）

## 2026-12-15 稳定性复测

修改前基线为 `fc7b13fa`。下列结果来自该基线加本次修复后的工作区。后文旧版设备、功能和构建记录仅供追溯。

| 检查项 | 本轮结果 |
|---|---|
| Gradle | `:app:testDebugUnitTest`、`:app:assembleDebug` 成功。41 份测试报告共 538 项，含喵语 202 项，失败、错误和跳过均为 0 |
| 输入保护 | 清空、限长 43、仅接收前三个字符、忽略定位及删除等模拟场景各重复 100 次。可撤销时原文和标点保持完整。拒绝撤销时验证暂停本输入框，不把残留算作成功 |
| 时序 | 虚拟时间覆盖 249/250/251 ms 和 299/300/301 ms、回车及收键盘竞争。覆盖补标点、清空重输、撤销不回填、旧录音回调失效 |
| 旧用例变更 | 删除根据外部文本增长推断语音的测试，改测外部来源不触发和录音令牌一次有效。用实时快照替代历史原文缓冲，验证不可读时跳过。忽略删除时用标点前定位替代预删和重写 |
| 隐私 | 敏感输入类型、搜索、屏蔽应用及英文直通在模拟测试中读取次数为 0。合并清单和 APK 均未发现 INTERNET 权限，硬编码扫描通过 |
| APK | 仅生成 arm64-v8a 调试包，已验证 v1、v2 调试签名。运行 `python tools/check_apk.py app/build/outputs/apk/debug` 通过，覆盖三项原生库、离线模型、方案、OpenCC 配置、默认日志设置和归档完整性。旧包中三份缺少 Rime JNI 的产物被拒绝 |

调试包 `com.osfans.trime-v3.3.13-6-gfc7b13fa-arm64-v8a-debug.apk` 的 SHA-256 为 `99bbb7c80b69d5521083cc527cb8e4b8acd978641f6f5e1adbef1131cde9386a`。文件名中的提交号指向修改前基线。

本机构建使用 Gradle 9.8.1 离线缓存、现有 ARM64 预编译库和已展开的 OpenCC 资源，跳过 `:app:installOpenCCData`。Windows 上通过临时初始化脚本把 javac 依赖复制到可读写目录，保留 Java 和 Kotlin 编译及全部测试任务。

**发布验收仍待完成。** 本轮 ADB 未发现设备。尚需两台 ARM64 真机进行输入、跨应用、语音授权与离线复测，检查日志、卡顿和确认键延迟，完成干净检出、正式签名、安装升级及回退演练。若宿主接受部分后缀且拒绝撤销，须拦截该组合的发布。

## 历史环境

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
| 材料库合规扫描 | 同上（含 `assets/mneko/kaomoji` 计数/长度/Emoji/重复/写死条目） | **通过**，12 个分类文件共 1,657 条（清洗后只留热门站与老牌词库的干净条目） |
| Manifest 无 INTERNET | 由扫描脚本覆盖 | **通过** |
| 配置大小/颜文字/Emoji 校验 | 扫描脚本 + `MnekoConfigLoader.validate` | **通过** |
| Kotlin 编译 | `gradle :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| 单元测试 | `gradle :app:testDebugUnitTest` | **448 tests, 0 failures**（全量） |
| 材料库合并 | `KaomojiLibraryTest`（含真实 assets 加载） | **通过**：12 类细情绪合并后共 1,449 条（材料库 1,657 条、精选 64 条，去重后入池），neutral 只保留精选 6 条，全部 ≤16 码点且无 Emoji |
| 情绪模型训练 | `python materials/emotion_model/train.py` | **通过**：生成 8,685 条原创语料，剔除评估集重合 185 条后训练 8,500 条；旧留出集 77.8%，全新留出集 67.2%；模型 433,476 bytes，sha256 `cb747c7c...9ff1` |
| 情绪模型加载 | `EmotionModelTest` + `MnekoConfigTest` | **通过**：资产 sha256 与配置一致，12 类可选，推理与 Python 训练侧一致 |
| 模型主导融合 | `EmotionFusionTest` + `MnekoCommitterTest` | **通过**：模型可覆盖规则细分类，模型 neutral 时抑制颜文字，低置信/无特征自动回退规则 |
| arm64 Debug APK | `gradle :app:assembleDebug -PbuildABI=arm64-v8a -x :app:installOpenCCData` | **BUILD SUCCESSFUL**（约 18.6 MB，含真实 Rime 共享数据） |
| 真机安装/启用 | `adb install -r` + `ime enable/set` | **成功**，默认输入法为 `com.osfans.trime.debug/...TrimeInputMethodService` |
| Rime 部署 | 主界面刷新按钮 / `am broadcast ... .action.DEPLOY` | **成功**，`mneko_pinyin`、`mneko_pinyin_simp`、`stroke` 共 3 个方案 `3 success, 0 failure` |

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
| 无标点停顿追加 | 微信/短信输入框输入「哈利好」（无标点）后静置约 0.5s，键盘不收起 | 自动变「哈利好喵」；`idle_fallback_ms=300` 生效 |
| 端侧语音追加 | 长按空格说话，松手结束，播放中文语音「今天好累啊。」 | 上屏「今天好累呀喵 ( - _ - ) zzZ」，无分词空格、单次追加，6s 后无重复 |

## 真机回归（2026-11-29，微信「文件传输助手」）

| 场景 | 输入 | 结果 |
|---|---|---|
| 发送前结算 | 选词后 250ms 内点「发送」 | 发出「好的喵 (・ω・)」，后缀在发送前已插入 |
| 两字消息 | 「好了」静置 0.5s | 「好了喵 (´・ω・`)」 |
| 单字消息 | 「好」静置 0.5s | 「好喵 (・ω・)」 |
| 多行框回车换行 | 「喜爱见」后立刻按回车 | 换行前变「喜爱见喵 (´ω｀)」，发送后后缀保留 |
| 清空后重发同句 | 发送「好的喵」后再输入「好的」 | 再次追加为「好的喵 (´ω｀)」 |
| 已知余量 | 选词后远快于 300ms 点发送 | 300ms 内实测可追加；极端连发仍可能抢在结算前，属于该实现的上限 |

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

## 应用内设置自检（2026-11-29，JVM 侧）

| 检查 | 命令 | 结果 |
|---|---|---|
| Kotlin 编译 | `gradle :app:compileDebugKotlin :app:compileDebugUnitTestKotlin` | **BUILD SUCCESSFUL** |
| 喵语单测 | `gradle :app:testDebugUnitTest --tests "com.osfans.trime.mneko.*"` | **151 tests, 0 failures**（含新增 `MnekoOverridesTest` 6 项） |
| 硬编码/资产自检 | `python tools/check_hardcode.py` | **Mneko 扫描通过** |

## 应用内设置真机验收（2026-11-29）

设备：PKG110 / arm64-v8a，Debug 包 `com.osfans.trime.debug`，`adb install -r` 后 `ime set` 为默认输入法。

| 场景 | 操作 | 结果 |
|---|---|---|
| 设置入口 | 主界面 → 喵语 | 进入「喵语」页，显示出厂值：启用开、材料库开、搜索框关、已屏蔽 3 个应用、3 条、30%、60%、35% |
| 滑块持久化 | 最近去重窗口 3 → 5 → 7 | `shared_prefs` 写入 `mneko__avoid_recent=5/7`，页面回显同步 |
| 保存即生效 | 改滑块后不重启应用 | logcat 出现 `Mneko config loaded, kaomoji=1449`，运行时已重载 |
| 总开关关闭 | 关闭「启用喵语」 | 日志 `Mneko disabled by config`；短信框输入「哈利哈里」后不追加，子项全部置灰 |
| 总开关恢复 | 重新打开「启用喵语」 | 同进程内立即恢复，输入「哈利哈喽」后追加为 `哈利哈喽喵 (´・ω・`)` |
| 材料库开关 | 关闭 / 打开内置材料库 | 重载日志中的总数 1449 → **64** → 1449，池缓存按开关重建 |
| 搜索框开关 | 打开「搜索框里也追加」 | `mneko__allow_in_search=true`；在搜索框输入后追加，关闭后同一输入框不追加 |
| 不追加的应用 | 进「不追加的应用」勾选当前应用 | 候选 = 最近输入目标 ∪ 出厂黑名单，显示「应用名 · 包名」；确定后 `mneko__blocked_packages` 写入完整列表，回到该应用输入不再追加 |
| 黑名单回退 | 全部取消勾选后确定 | 写入空集合，该应用恢复追加；把覆盖改回与出厂一致时不落盘，继续跟随配置默认值 |
| 随机不重样 | 同一情绪两次触发 | 分别追加 `(･ω･)` 与 `(´・ω・`)`，不再固定同一条 |
| 恢复默认 | 点「恢复默认」 | `mneko__*` 键全部清空，页面回到 3 条 / 30% / 20% / 60% / 35%、搜索框关、黑名单回出厂三项，运行时按出厂值重载；`mneko__user_kaomoji` 与 `mneko__recent_apps` 不受影响 |
| 默认值回显 | 打开设置页后退出 | 开关不再把默认值写进覆盖层（仅真实改过的键保留） |
| 键盘内开关 | 输入栏工具栏点「喵开」 | 按钮变「喵关」，`mneko__enabled=false`，日志 `Mneko disabled by config` |
| 关闭后输入 | 关闭状态输入「哈利哈喽」并停顿 | 文本保持「哈利哈喽」，不追加后缀与颜文字，行为与普通输入法一致 |
| 重新开启 | 再点「喵关」 | 同进程内恢复，输入追加为 `哈利哈喽喵 (・ω・)` |
| 设置页与键盘联动 | 设置页关闭/开启总开关后回到键盘 | 工具栏按钮同步变为「喵关」/「喵开」，不需要重开键盘 |
| 开关跨重启保持 | 隐藏再弹出键盘 | 按钮按 `mneko__enabled` 显示，不会因 Rime 选项默认值而回退 |

### 真机待验证

| 项 | 说明 |
|---|---|
| 语音追加与设置联动 | 关闭总开关后语音是否同步停用，需真人说话验证 |
| 连续 20 句快速拖动滑块 | 观察防抖重载下的内存与掉帧 |

## 颜文字库（2026-11-29，JVM 侧）

| 检查 | 命令 | 结果 |
|---|---|---|
| Kotlin 编译 | `gradle :app:compileDebugKotlin` | **BUILD SUCCESSFUL** |
| 喵语单测 | `gradle :app:testDebugUnitTest --tests "com.osfans.trime.mneko.*"` | **181 tests, 0 failures**（含新增 `MnekoKaomojiOverlayTest` 与三层池、禁用过滤用例） |
| 硬编码/资产自检 | `python tools/check_hardcode.py` | **Mneko 扫描通过** |
| 调试打包 | `gradle :app:assembleDebug` | 失败于 `installOpenCCData`：`src/main/jni/librime/deps/opencc/data` 目录缺失（librime 子模块未拉取），与本轮改动无关 |

### 真机验收（2026-11-29，PKG110 / ColorOS）

| 场景 | 操作 | 结果 |
|---|---|---|
| 总览 | 设置 → 喵语 → 颜文字库 | 12 类齐全，分类名取自 `index.json`；「喜欢」显示“属于 卖萌”，「害怕」「痛苦」显示“属于 难过”；「日常」标注“中性只在精选层抽取” |
| 模型能力 | 查看顶部标注 | “模型可判定：开心、卖萌、喜欢、害羞、生气、难过、害怕、痛苦、累困、无语、惊讶、日常”，与 `model.json` 的 labels 一致 |
| 详情 | 进入「开心」 | 标题“开心 · 模型可判定 · 共 221 条”，精选在前、材料库在后并带层级标签 |
| 搜索 | 输入 `=^` | 列表即时过滤为 `(=^･ω･^=)` 等匹配项 |
| 添加 | FAB 输入 `(=test=)` 后确定 | 条数 221 → 222，条目带「我的」标签，`mneko__user_kaomoji` 落盘为 `{"mine":{"happy":["(=test=)"]}}` |
| 从其他分类选择 | FAB → 从其他分类选择 → 生气 → 点 `(￣^￣)` | 面板列出除「开心」外的 11 类及条数；选中后回到「开心」，条数 221 → 222，`(￣^￣)` 落在「我的」层，落盘同上格式 |
| 长按自定义 | 长按 `(=test=)` | 菜单项「删除」 |
| 长按内置 | 长按 `(＾▽＾)` | 菜单项「不再使用」；执行后条目消失、条数 -1，落盘 `{"hidden":["(＾▽＾)"]}` |
| 占比收敛 | 把「我的占比」拖到 100% | 确认后显示 70%，精选 30% 不变；「默认」按钮回到 20% |
| 管理分组 | 连续执行「恢复全部禁用」「清空我的颜文字」 | 两次均正确写入 `{}`，后一次不会覆盖前一次 |

### 真机发现并修复

1. **添加对话框崩溃**：`MaterialAlertDialogBuilder` 在项目 AppCompat 主题下取不到 `attr/colorSurface`，点 FAB 直接 FATAL。改用项目统一的 `androidx.appcompat.app.AlertDialog`。
2. **管理项互相覆盖**：两个清空项使用了渲染时的覆盖层快照，连续操作会把前一次结果覆盖回去。改为点击当下重新读取覆盖层，并在保存后刷新页面。
3. **选择面板空白**：`DialogFragment` 用自定义 `Dialog` + `setContentView` 时 Fragment 没有自己的视图，`onViewCreated` 不会回调，标题、分类列表都没初始化。初始化挪到 `onCreateDialog`，window 尺寸改在 `onStart` 设置。

### 真机待验证

| 项 | 说明 |
|---|---|
| 上屏抽取 | adb 注入的按键无法驱动 Trime 自绘键盘，需手动打字确认能抽到自己添加的条目 |
| 拦截提示 | 超 16 码点、含 Emoji、重复条目三条错误提示未逐一走查 |
| 列表性能 | happy（221 条）/ cute（221 条）分类长列表滚动与搜索的帧率 |

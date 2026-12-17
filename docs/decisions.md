# Mneko 关键决策（docs/decisions.md）

## 2026-12-15　稳定性修订

本节覆盖后文旧版计时、语音、幂等及回退决策。首次运行需要先完成离线资源加载。普通候选和键入仍按 250 ms 标点、300 ms 停顿的默认配置计时。键盘动作键优先取得本轮任务，确认后派发一次原动作。用户点击宿主的发送按钮时，输入法无法拦截已发出的文字。

- 每次上屏重新取有界快照，按输入连接、一次性任务、光标和两侧文本复核。无法读取、内容清空、开始组字、用户移光标、修改设置和切换输入框均取消旧任务。退格不重新计时。
- 先按输入类型、应用名单、搜索设置和英文状态过滤，再读取。喵语不留跨输入框原文缓冲，不从外部文本增长猜测语音。内置语音授权完成后需要再次主动开始录音，迟到结果直接丢弃。
- 在标点前写入时先定位并读回，永不预删标点。单轮最多一次后缀写入。截断时须核实绝对位置和左右锚点，仅允许撤销本轮可证明的新增片段。撤销后必须读回。若删除没有产生任何可见变化，且光标、整个新增片段和两侧文本均与删除前一致，才允许清空一次确切区间。Android 14 及以上使用 replaceText，旧版先选中该区间并再次核实选区和前后文。成功以原文和光标同时恢复为准。若部分删除、读数异常或两种方式都不可用，停止处理并暂停本输入框自动追加。此类宿主仍可能残留片段。
- 夜间与正式发布流程从仓库变量 `MNEKO_VOICE_MODEL_URL` 指定的 HTTPS 地址取得与本地完全相同的语音模型压缩包，并核验 SHA-256。若已预置该资产，直接校验。未配置来源且文件缺失时禁止发布。变量不得包含公开凭据。产品运行时不下载模型。
- 预编译 JNI 模式仅打包具备对应 Rime 库的架构。发布之前运行 `python tools/check_apk.py app/build/outputs/apk/release`，逐包检查 ABI、原生依赖、内置资源、调试日志开关、网络权限和压缩包完整性。签名、安装、升级、真机体验仍须另验。


## 1. 基线版本

选用最新稳定 tag `v3.3.13` 而非 `develop`：锚点稳定、可直接对应发布产物；`develop` 的 3.3.14 行号已漂移。

## 2. 提交出口收敛

`TrimeInputMethodService.commitText(text)` 是唯一汇聚点（其余模块均调用它）。因此不重写调用方，只在该方法尾部通知 `MnekoCommitter`，保持 P0 零差异。

## 3. 追加文本绕过 `commitText()`

追加内容直接通过 `AndroidCommitSink` 写入 `InputConnection`，不经过 `commitText()`。原因：
- `commitText()` 会调用 `InputFeedbackManager.textCommitSpeak(text)`，追加文本会被朗读，违反"零感知/静默"。
- 避免追加内容再次触发 `onTextCommitted`，造成计时器与缓冲自激。

## 4. 配置缺键即禁用

代码中不复制任何阈值默认值。配置解析或校验失败时整功能禁用，只保证"单一配置源、代码零字面量"；默认值只存在于 `assets/mneko/mneko_config.json` 与 `docs/config.md`。

## 5. 阈值与归一化

- `intensity = clamp(S, 0, 1)`，`confidence = 1 - exp(-S)`；并列最高分视为 `neutral`。
- 颜文字阈值与"仅喵"阈值只从 `emotion.kaomoji_min_confidence` / `emotion.neutral_max_confidence` 读取。

## 6. 注入与降级

- 默认 `before_terminal`：删除整个标点串后提交 `喵 + 分隔符 + 颜文字 + 标点`。
- 复核失败时按"实际插入长度"回滚，避免误删原文。
- 检测到删除无效（删除前后长度差为 0）时，回滚本次插入并降级为 `after_terminal`，本进程不再重试 `before_terminal`。
- 长度受限（`maxLength`）导致复核失败时，只回滚实际插入部分并放弃本次，不做第二次尝试。

## 7. 幂等

判重分三层，不做“同句一律只追加一次”的硬去重——那会把用户在清空输入框后重发的同一句吞掉（真机复现）：

1. **精确尾串**：`appliedTail` 记录上次追加后光标前的 48 个字符；若本次读到的光标前文本与之完全一致，说明用户没再动过，直接判重。
2. **不同阵窗口**：`recent_applied_*`（默认 5s / 16 条）按 `package + normalize(sentence)` 记录，用于“收起键盘→重新唤起→再收起”以及发送后输入框被清空、只能用 fallbackBuffer 兜底的场景，避免把后缀塞进空输入框。
3. **清空后重输旁路**：若光标前文本整体恰好就是当前这句（`normalize(before) == sentence`），视为新的一次发言，不套用第 2 层窗口。

`normalize` 先 trim、再剥离本次注入的 `injected_suffix`、再 NFC + trim，尾随空白不会影响后缀剥离。

## 8. 粘贴判定

`commitText` 增量维护“期望光标长度”；确认时只有实际光标前文本**突然变长**且超过 `paste_burst_chars` 才判定为粘贴。宿主发送后清空输入框会让文本变短，这属于正常状态变化，需同步期望长度而不是跳过，否则下一条消息会被这次长度差误伤一次。系统上下文菜单粘贴不经过 `commitText`，只能靠长度差检出。

## 9. 多行、收起键盘与物理键盘

- `TYPE_TEXT_FLAG_MULTI_LINE` 的 ENTER 也触发结算：微信回车是换行、QQ 回车常是发送，两者都需要在动作发生前把后缀插到当前句末尾；空行回车读不到句子，自然不追加。
- 无句末标点时使用“输入停顿”兜底：最后一次提交后 `idle_fallback_ms`（默认 300ms）内无新提交且未在拼音组字，结算一次；期间继续输入会重置计时。该值必须短于“选词→点发送”的手指移动时间，否则消息会先发出去（真机复现：600ms 时连发两条都补不上）。
- 追加前要求光标不在上一次插入的后缀内部（用户把光标点进颜文字时句子被截断，直接判重跳过）；其余情况按用例 18 只处理光标前的句子。
- 失焦追加在 `onFinishInputView(finishingInput = true)` 执行；同时新增“收起键盘”触发（`finishingInput = false`），但要求本轮输入会话内确实由喵语提交过文字，避免对旧文本原样收起键盘时误追加。
- 物理键盘 ENTER 由宿主直接处理，输入法不可见，不在覆盖范围。

## 9.1 语音输入

- 采用端侧离线识别（Vosk 中文小模型，随 APK 打包在 `assets/mneko/vosk-model-cn.zip`，首次使用解压到应用私有目录），不申请 `INTERNET`。
- 唯一新增权限为 `RECORD_AUDIO`，由透明页 `MnekoVoicePermissionActivity` 在首次使用时申请；录音只在长按开始到松手之间进行。
- 入口：长按空格（`VOICE_ASSIST`）开始录音，松手结束并上屏；长按不松手时受 `record_max_ms` 保护。按键释放经 `KeyboardActionListener.onActionReleased` 回传到服务，不新增按键状态。「更多」面板里的语音键是点击开关（与长按互不影响）。
- 识别结果先做中文分词空格清理（`VoiceText.compact`），再上屏，再以 `VOICE_INPUT` 触发器按情绪追加，多行输入框同样生效；情绪判定复用同一个规则引擎。
- 录音期间显示一条提示条（"正在聆听…"），这是"零感知 UI"的唯一例外，用于让用户确认麦克风状态；其余追加行为仍保持静默。
- 外部语音输入法在喵语不活跃期间写入整句后，键盘重新出现时按 `VoiceReturn` 判定（以隐藏时文本为前缀、严格变长、以句末标点收尾）延迟追加一次。

## 10. 方案 YAML

Mneko 功能本身不需要 Rime 侧配置。后续按使用要求调整了默认字型与切换入口：

- `mneko_pinyin.schema.yaml` 的 `simplification` 开关设 `reset: 1`，默认输出简体；`default.yaml` 的 `save_options` 已包含该项，用户切换后仍可记住。
- 首次部署方案列表收敛为 `mneko_pinyin` 单方案（`default.yaml` 与 `UserDataManager.SCHEMA_LIST_CUSTOM_PATCH` 同步），避免出现第二套使用 `zh_simp` 的简化字方案导致切换入口失效。
- 繁简切换入口放在主题 `tool_bar`：默认主题与同文风主题各加一个 `Henkan` 按钮，`option_styles: [繁, 简]` 显示当前状态；点击经 `CommonKeyboardActionListener` 切换 `simplification` 选项。

## 11. 性能

规则引擎预算 20ms（`EmotionEngine.BUDGET_MS`）；加载模型后规则 + 模型预算 50ms（`EmotionEngine.MODEL_BUDGET_MS`）。超预算仍加固定后缀，只是不出颜文字。`InputConnection` 读取不计入该预算。

## 12. 情绪细分与模型主导

原提示词 §4.1 固定 8 类、§4.3 模型仅作灰区校准。本次按产品要求升级为：

- **12 类细情绪**：`happy/cute/love/shy/angry/sad/fear/pain/tired/speechless/surprised/neutral`。8 类粗情绪继续负责阈值与旧配置兼容，细类只负责精准选取颜文字；`love/shy` 归 cute，`fear/pain` 归 sad。
- **内置字符 n-gram 模型**：2-3 gram TF-IDF + Softmax 回归，权重以 JSON 内置，纯 Kotlin 推理，零新依赖、零联网。
- **模型为主、规则兜底**：模型 top1 概率与 top1-top2 间隔同时越过 `emotion.model.min_confidence` / `min_margin` 时采用模型；否则回退规则。模型判 neutral 时抑制颜文字。
- **保守平滑**：训练语料为合成短句，交叉验证温度容易偏小；最终固定温度 2.0，确保只有非常明确的样本才由模型主导。留出集上 `min_confidence=0.30`、`min_margin=0.10` 时模型主导子集精确率 100%，覆盖 64%，其余交给规则。
- **完整性校验**：模型文件加载前校验 `sha256`；缺失、损坏或不匹配时静默回退规则，不影响固定后缀。
- **语料合规**：全部语料由本项目原创，训练脚本与 `report.json` 入库，不引入第三方语料或预训练权重。

## 13. 颜文字材料库

- 大库不塞进 `mneko_config.json`：配置有 64KB 上限，且加载即全量校验，放大库会让配置源失去可读性。
- 材料库放在 `assets/mneko/kaomoji`：`index.json` 提供 `id`（细分类）与 `app_emotion`（粗类）→ 文件映射，`categories/*.json` 为纯字符串数组；App 只按清单读取，不硬编码分类名。
- 合并时机在启动线程内（`MnekoRuntime.start`），先与配置精选分层合并再构造 `MnekoCommitter`；运行期由 `KaomojiSelector` 按策略抽取（见 §14）。
- 精选与材料库分层保留（`KaomojiPool.curated` / `library`）：扁平合并会让手挑的几条被上千条材料库稀释，分层是精选加权的前提。
- 材料库按 `id` 归并到 12 类细情绪，不再把 `love/shy` 折叠进 `cute`、`fear/pain` 折叠进 `sad`；细分类为空时选择器自动回退到粗类。
- 材料库条目过同一套红线：≤16 码点、无 Emoji、无控制字符、跨情绪去重；不合法条目静默丢弃，不影响功能。
- `neutral` 分类跳过：`MnekoCommitter` 只在非 neutral 情绪追加颜文字，提示词 §5 也要求 neutral 变体为空。
- 材料库由 `materials/kaomoji/tools/collect.py` 生成并导出到 assets；生成阶段就按 App 的 16 码点上限与同一套红线过滤，materials 与 assets 两份产物内容一致，不靠导出时二次收紧。
- `tools/check_hardcode.py` 新增材料库扫描：清单计数、长度、Emoji、跨分类重复、源码写死条目，以及模型资产 sha256/维度校验。
- **2026-12 大清洗**：原库两万余条里大量是「同一模板刷十几条」的变体、残缺半张脸（`:<` `:(`）、日文词句与异体符号拼接，观感差且不热门。改为以中文热门站（biemoyu、emoticonfun）的热度为基准，日文老牌词库只做补量，砍掉 emoji/纯标签数据集；每条过同一套结构闸门（括号残缺、ASCII 冒号脸、连续假名、其他文种、组合符超量、折断残句）后按来源权重排序截断，最终约 1,600 条。冷门情绪（害怕/痛苦/累困）保留现有数量，不再堆砌噪声补量。
- **装饰符号放行**：`♡ ★ ✧ ✿ ♪` 这类排版装饰符号在颜文字里极常用，但落在 2600–27BF 的 Emoji 判定区段内。用同一份 `DECORATIVE_SYMBOLS` 清单在 `KaomojiRules`、`check_hardcode.py`、`collect.py` 三处放行，既保住 Emoji 红线，又不误杀热门颜文字。

## 14. 颜文字随机抽取

提示词 §5 原本要求「必须确定性可复现，不能每次随机」。产品侧反馈同一情绪反复说话时颜文字永远一样，本次按产品要求改为**分层随机 + 最近去重**，这是对提示词 §5 的有意偏离，记录在此便于回溯。

- 抽两层：`KaomojiPool` 把精选与材料库分开存放；每次抽取先抛一次随机，按 `kaomoji_selection.curated_weight` 决定走精选层还是材料库层，再在层内均匀随机。某层为空时直接落到另一层，避免权重把结果锁死。
- 最近去重：每个情绪记住最近 `avoid_recent` 条，抽新条目时排除；层内条目少于窗口时允许整层重抽，保证不会抽不出东西。记录只在进程内存中，不落盘，符合喵语无持久化状态的约束。
- 幂等不受影响：去重键仍是 `fieldInstanceId`/`package + normalize(sentence)`，判断全部发生在选取之前；注入后缀剥离记录的是实际插入的那一条，所以同一句重复触发不会因为随机而重复追加，也不会剥离失败。
- 随机源只允许经 `KaomojiSelector` 构造参数注入（生产 `Random.Default`，单测固定种子）。`tools/check_hardcode.py` 相应改写：禁止其他位置出现 `java.util.Random` / `Random(...)`，并保留「随机只准在 KaomojiSelector」的守卫。
- 代价：失去「同一句必得同一条」的可复现性，排障只能靠配置与情绪日志定位；随机取值的正确性由单测（固定种子、分层、去重窗口）覆盖，而不是靠现场复现。
- `kaomoji_selection` 两个键纳入配置校验：`avoid_recent` 不得为负、`curated_weight` 必须在 0..1；新增字段无默认值，配置与测试夹具必须同步，否则严格解析会让整份配置作废（表现为喵语静默关闭）。

## 15. 应用内设置与覆盖层
颜文字相关的旋钮原本只能改 `assets/mneko/mneko_config.json`，但 assets 在 APK 内只读，用户没有可用的操作面。本次在主设置页新增「喵语」页，并加一层用户覆盖。

- **覆盖层**：`data/prefs/MnekoPrefs.kt` 的 `Mneko` 只存用户改过的键（`mneko__enabled`、`mneko__library_enabled`、`mneko__avoid_recent`、`mneko__curated_weight`、`mneko__mine_weight`、`mneko__kaomoji_min_confidence`、`mneko__neutral_max_confidence`）。读取顺序是 assets 出厂值 → 用户覆盖 → 范围收敛，`MnekoOverrides` 只携带非 null 字段。
- **默认值单源**：设置页的默认值在 `Mneko` 构造时从 assets 配置读取（`MnekoPrefDefaultsSource`），代码里不再写一份阈值。用户没改过的键不写入覆盖层，所以 app 升级换了出厂配置时仍会自动跟随。配置缺失时喵语本身不可用，设置页给全零占位值退化展示。
- **默认值回显不落盘**：androidx 的 `SwitchPreference` 首次渲染会把默认值持久化，导致没点过的开关也被当成用户覆盖。设置页渲染完成后调用 `dropPinnedDefaults()` 删掉与出厂值相同的开关写入；滑块本身只在用户确认时才写值，不需要额外处理。
- **收敛而非报错**：两个阈值被调反时，合并阶段直接把 `neutral_max_confidence` 收敛到不超过 `kaomoji_min_confidence`，避免校验失败导致整份配置作废、功能静默消失。
- **生效路径**：`TrimeInputMethodService` 注册 `OnSharedPreferenceChangeListener`，只认喵语的键，回调 `MnekoRuntime.reload()`。重载防抖 300ms，并用代次号丢弃过期线程，保证连续拖动滑块只让最后一次配置生效；重载前取消已排队的句末兜底，避免用旧配置结算。
- **池子缓存**：材料库开关与用户覆盖层都未变时复用已解析的 `KaomojiPool`，否则每次调阈值都要重读上千条材料。缓存指纹已扩展到覆盖层本身，见第 16 条。
- **「恢复默认」**：清空全部覆盖键并按出厂值重建设置页，不新增额外的“默认值快照”存储。
- **总开关语义**：覆盖值可以覆盖 assets 里的 `enabled`；关闭时运行时把 `config`/`committer` 置空，语音追加与颜文字一起停用，重新打开后下一次输入恢复。
- **键盘内开关**：输入栏工具栏新增 `Mneko_switch` 按钮（`command: switch_mneko`），与设置页共用 `mneko__enabled`，不新增第二份状态。关闭后运行时为 null，键盘行为回到普通输入法。
- **工具栏状态**：按钮用 `toggle: mneko_mode` + `option_styles: [喵关, 喵开]` 显示状态。`mneko_mode` 不是 Rime 方案选项，`setRuntimeOption` 只用来触发 `onRimeOptionUpdated` 刷新按钮；`syncToolbarOptionStates` 与刷新回调都以应用内偏好为准，避免重启后 Rime 选项默认 false 把文案带偏。
- 键盘按键（若主题叠在键盘布局里）通过 `KeyAction.getLabel` 读偏好取 `states`，同样不依赖 Rime 选项。

## 16. 颜文字库与用户自定义层

内置上千条颜文字此前只存在于 assets，用户在界面上既看不到也改不了。本次新增「喵语 → 颜文字库」独立页面，并把颜文字池从两层扩为三层。

- **三层池**：`KaomojiPool` 变成 `curated / mine / library`。`mine` 是用户自己添加的条目，独立成层是为了让它有可单独调节的抽取概率，而不是被并进精选后只能整体调整「精选占比」。
- **权重语义**：一次骰子切三段，`[0, mine_weight)` 走我的、`[mine_weight, mine_weight + curated_weight)` 走精选、其余走材料库。某层为空时只跳过该区间，不把概率重分配给其他层；材料库为空时回落到其他已有层。配置与覆盖层都保证两段之和不超过 1，覆盖层先给精选占位、剩余才给「我的」。
- **禁用而不是编辑**：内置条目来自只读 assets，不可能真编辑。用户不喜欢某条时把原文写进 `hidden` 集合，加载时精选与材料库统一过滤；自定义条目则直接删除。这样既能保护内置资产，又不用处理「恢复默认时逐条回滚覆盖」的复杂度。
- **单一存储键**：自定义与禁用清单一起序列化成 JSON 放进 `mneko__user_kaomoji`，与阈值覆盖同属 SharedPreferences，不引入数据库或文件权限。设备加密存储同步时该键随 `mneko` 一起搬运，避免换存储后用户手写内容丢失。
- **恢复默认不碰自定义**：`mneko__user_kaomoji` 故意不放进 `Mneko.KEYS`，所以「恢复默认」只回滚阈值与开关；清空入口单独放在颜文字库的「管理」分组，避免误删用户手写内容。
- **池子缓存指纹**：`MnekoRuntime` 原来只按材料库开关判断能否复用池子。加入自定义层后缓存键改为「开关 + 覆盖层对象」，否则新增或禁用一条要重启输入法才生效。
- **界面数据路径**：总览页只解析 `index.json` 清单（含 `name_zh` 与 `count`）展示 12 类概览；进入具体分类才读取该分类文件并复用 `KaomojiLibrary.load`，上千条数据不会在打开设置时一次性铺开。模型能力标注来自 `EmotionModel.labels`（解析 `model.json` 后暴露），不写死 12 类。
- **容量上限进配置**：`kaomoji_user` 限定单类、总量与禁用数量上限，避免 SharedPreferences 里的 JSON 无上限膨胀；超限时返回明确的 `LIMIT` 错误而不是静默丢弃。
- **校验复用**：用户输入与内置资产走同一套 `KaomojiRules`（≤16 码点、无 Emoji、非空），重复条目单独报错；被禁用的条目再次添加视为恢复使用。

## 17. 闸门的应用内调控

闸门阈值本来全部来自配置，但设置页只能改抽样与情绪项，用户想「某些应用别追加」只能改 assets 重装。

- **只放开两处**：`allow_in_search` 与 `blocked_packages` 进设置页；密码/URL/邮箱/纯数字、ascii 直通、句尾已含「喵」这几条保持只读，它们是功能正确性的底线，不该被误改。
- **不申请包可见性权限**：枚举已安装应用要 `QUERY_ALL_PACKAGES`（Google Play 敏感权限，输入法不在允许用途内），与「喵语不得申请额外权限」冲突。改为记录输入法真正被唤起过的包名（`context.packageName`），设置页用它做候选，零权限。
- **候选 = 最近应用 ∪ 当前黑名单**：出厂黑名单里的 Termux、VS Code 可能从没在这台设备上出现过，不并进来用户就永远取消不掉。
- **覆盖语义是完整列表**：不是追加。用户取消勾选即真正解除，避免「改了配置甩不掉出厂项」。空列表是合法覆盖，所以判断用 `contains(key)` 而不是判空。
- **写入前收敛**：包名按 `a.b.c` 校验、去重、限 50 条；非法项直接丢，绝不因为一条脏数据让整份配置失效。
- **写盘频率**：只在目标包名变化时写一次历史，并去重提前，不做按键级写入；`mneko__recent_apps` 不进 `KEYS`，改它不触发运行时重载，也不被「恢复默认」清空。
- **正则仍然只读**：`gate.mention_pattern` 若开放编辑，用户写出一条回溯爆炸的正则会让每次上屏卡住输入法，因此永久留在配置里。

## 18. 热词叠加表

产品侧反馈「颜文字」等热门词无法直接输入。排查发现主词库仍是旧版 luna_pinyin 传统词表（约 7 万条），`essay.txt` 预置词表虽覆盖部分常用词，但缺少近年网络热词、ACG 词与科技新词。调研 GitHub 主流做法（雾凇拼音、万象拼音、白霜/薄荷、萌娘百科词库）后，选用**轻量热词叠加**，不整库替换：

- 新增 `assets/shared/mneko_hotwords.dict.yaml`（897 条，约 24KB），收录网络流行语、ACG、科技与生活类热门词，如「颜文字」「显眼包」「尊嘟假嘟」「电子榨菜」「松弛感」「哈基米」等；拼音与部分词频参考雾凇拼音（https://github.com/iDvel/rime-ice ，GPL-3.0）并人工校订。
- 主词库 `mneko_pinyin.dict.yaml` 头部加 `import_tables: [mneko_hotwords]`，由 Rime 部署时并入主词库；`mneko_pinyin`、`_fluency`、`_simp`、`_tw`、`_quanpin` 与反查共用同一编译产物，全链路自动生效。
- **字形与权重**：词条沿用主词库的传统字形，简体输出仍由 `simplifier` 统一转换；「谷子」「内卷」等 ACG/新词保留实际习惯写法，避免 OpenCC 转成「穀子」「內捲」。权重统一 1000，高于旧词库的无权重条目，又低于 `essay.txt` 的高频常用词（如「打字」3447），防止「搭子」压过「打字」这类同音冲突。
- **简拼无需重复维护**：主翻译器 `pinyin:/abbreviation` 会自动为首字母简拼生成候选，`ywz` 可直接命中「颜文字」。
- 纯英文或含拉丁字母的热词无法用拼音音节表达，放入 `mneko_shortcuts.dict.yaml`：`emoji`、`AIGC`、`B站`（`bzhan`）。
- `tools/check_apk.py` 增加热词表存在性与 `import_tables` 生效检查。
- 提示词 §2 原要求不改词库与方案文件；本次只新增独立热词表并在主词库头部声明导入，不修改方案 YAML 结构，属于产品需求驱动的有意偏离。上游雾凇拼音持续更新，后续可按同一流程增量合并并保留许可声明。

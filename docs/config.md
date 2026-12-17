# Mneko 配置说明（docs/config.md）

唯一配置源：`app/src/main/assets/mneko/mneko_config.json`。
代码中不保存任何默认值；任一必填键缺失、类型错误或取值非法时，功能整体禁用（仅 DEBUG 日志）。

点喵语键盘的「发送」键时，输入法先确认宿主声明的动作为 `IME_ACTION_SEND`，再核对输入框、光标和文本快照。宿主应用自带的发送按钮不会触发追加。更换输入框、收起键盘和修改选区会使原快照失效。

## 顶层

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `version` | int | 1 | 配置版本，必须 > 0 |
| `enabled` | bool | true | 控制键盘发送时的后缀和颜文字，语音输入有独立开关 |
| `debug_log` | bool | false | 仅控制 DEBUG 级别 Timber 日志，默认关闭 |
| `meow_token` | string | "喵" | 固定追加词，不得为空 |
| `separator` | string | " " | 喵与颜文字之间的分隔符；无颜文字时不出现 |
| `insert_mode` | enum | `before_terminal` | `before_terminal` 保留句末标点；`after_terminal` 追加在标点后 |
| `terminal_chars` | string | `。！？!?…～~.` | 句末标点字符集合，按单字符匹配 |
| `terminal_max_chars` | int | 4 | 连续句末标点串上限，超出部分归入句子 |
| `max_scan_chars` | int | 200 | 向前扫描句子的最大字符数 |
| `max_sentence_chars` | int | 60 | 超长句不处理（视为正文/粘贴） |
| `min_cjk_chars` | int | 1 | 整句最少汉字数；1 表示单字消息也会追加 |
| `min_cjk_ratio` | double | 0.2 | 汉字占非空白字符的最低比例 |
| `paste_burst_chars` | int | 8 | 无快照调用时拦截光标异常增长。运行时以剪贴板来源和当前快照共同防止误写 |
| `terminal_fallback_ms` | long | 250 | 兼容旧配置，输入标点不触发追加 |
| `idle_fallback_ms` | long | 300 | 兼容旧配置，停顿不触发追加 |
| `recent_applied_ttl_ms` | long | 5000 | 旧版兼容字段。去重按有效输入轮次执行，清空重输不受时间窗限制 |
| `recent_applied_limit` | int | 16 | 旧版兼容字段。已取消跨输入框历史记录 |
| `allow_in_search` | bool | false | 是否允许在 `IME_ACTION_SEARCH` 输入框追加；设置页「搜索框里也追加」可覆盖 |
| `blocked_packages` | string[] | termux / vscode | 命中即整句跳过；设置页「不追加的应用」可按完整列表覆盖（取消勾选即真正解除，不是追加） |

## voice

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `enabled` | bool | true | 语音输入总开关 |
| `return_append_delay_ms` | long | 350 | 兼容旧配置，语音结束只上屏识别文字 |
| `result_max_chars` | int | 120 | 单次识别结果最多采纳的字符数 |
| `record_max_ms` | long | 15000 | 单次录音上限（长按不松手时的保护） |

## gate

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `command_prefix_chars` | string | `/!#>` | 行首出现即视为命令语义 |
| `mention_pattern` | string | `@[A-Za-z_][A-Za-z0-9_]*` | 提及语义正则，预编译后使用 |

这两项不开放到设置页：正则一旦被改成回溯爆炸的写法，每次上屏都会卡住输入法；命令前缀属于语义约定，误改会让正常句子被误判。需要在应用内控制的场景用 `allow_in_search` 与 `blocked_packages`。

## emotion

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `kaomoji_min_confidence` | double | 0.60 | 规则判定 ≥ 该置信度输出情绪 + 颜文字 |
| `neutral_max_confidence` | double | 0.35 | 低于该值使用中性池，池为空时仅加喵 |
| `weights.*` | double/int | 见文件 | 规则权重：标点、语气词、程度词、重复字符、短句/长句修正 |
| `interjections` | string[] | 啦/呀/呢… | 语气词表 |
| `lexicon` | entry[] | 好耶/烦/累… | 情绪词典：`words`、`emotion`、`weight`，可选 `mood` |
| `intensifiers` | string[] | 真的/超级… | 程度副词 |
| `negations` | string[] | 不是吧/哪有/才不 | 否定修正，只反转 happy/cute |
| `topic_words` | entry[] | 会议/加班… | 场景话题词 |
| `english_patterns` | entry[] | !!!/???/T_T/QAQ/hhh | 英文与符号映射 |
| `model` | object | 见下 | 内置字符 n-gram 情绪模型；缺省或 `enabled=false` 时只用规则 |

`lexicon[].mood` 是可选细分类：`love` / `shy` / `fear` / `pain` 等。必须属于同一词条的 `emotion` 粗类，
例如 `{"emotion":"cute","mood":"love"}`；非法组合会让整份配置校验失败。

### emotion.model

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `enabled` | bool | true | 是否加载模型；加载失败静默回退规则 |
| `asset` | string | `mneko/emotion/model.json` | 模型资产路径（相对 assets 根） |
| `sha256` | string | 见文件 | 模型文件 sha256，加载前校验；不符即回退规则 |
| `min_confidence` | double | 0.30 | top1 概率达到该值才允许模型主导 |
| `min_margin` | double | 0.10 | top1 与 top2 概率差达到该值才允许模型主导，必须小于 `min_confidence` |

模型为主、规则兜底：
- 同时满足 `min_confidence` 与 `min_margin` 时，采用模型给出的 12 类细情绪；
- 模型不自信、无命中特征、未加载或校验失败时，采用规则引擎结果；
- 模型给出 neutral 时，使用中性池；
- 模型主导的判定不再套用 `kaomoji_min_confidence`，其阈值由 `min_confidence` / `min_margin` 负责。

模型由 `materials/emotion_model/train.py` 训练并导出，语料为本项目原创，训练脚本与 `report.json` 一并入库。

## kaomoji_library

内置颜文字材料库（随 APK 打包，不需要联网）。

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `enabled` | bool | true | 是否在启动时把材料库并入配置内精选 |
| `index_asset` | string | `mneko/kaomoji/index.json` | 材料库清单路径（相对 assets 根）；不得为空 |

材料库结构：`index.json` 的 `taxonomy[]` 给出 `id`（12 类细分类）、`app_emotion`（8 类粗情绪）、`name_zh`（中文名，设置页总览用）、`count`（申报条数）与 `file`（相对 `index.json` 所在目录），各分类文件为字符串数组。
加载时优先按 `id` 归并到细分类，旧清单只有 `app_emotion` 时回退到粗类；`neutral` 分类直接跳过；配置内精选、用户自定义与材料库三层保留，跨分类重复条目只保留首次出现。
清单缺失、文件损坏或条目不合规时只丢弃对应条目，不影响 `kaomoji` 精选与整体功能。

## kaomoji_selection

颜文字抽取策略：同一情绪反复出现时随机抽取，避免每次都一样。

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `avoid_recent` | int | 3 | 每个情绪记忆最近抽中的条数，抽新条目时排除；0 表示不去重；不得为负 |
| `curated_weight` | double | 0.3 | 走精选层的概率；0 只抽材料库、1 只抽精选；某层为空时自动落到另一层；必须在 0..1 |
| `mine_weight` | double | 0.2 | 走用户自定义层的概率，与精选层各自独立；两者之和不得超过 1；必须在 0..1 |

抽取流程：按 `mine_weight` → `curated_weight` → 剩余给材料库的顺序切三段，抛一次随机决定层，再在层内均匀抽一条，并排除该情绪最近 `avoid_recent` 条；层内条目少于去重窗口时允许整层重抽。
某层为空时跳过该区间而不是把概率重分配，材料库为空时回落到其他已有层。
`neutral` 只用手挑精选；细分类池为空时回退到粗情绪池；两处都为空返回 null，只追加「喵」。

## kaomoji_user

用户自定义颜文字的容量上限，防止覆盖层在 SharedPreferences 里无限膨胀。

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `max_per_mood` | int | 200 | 单个情绪最多保存多少条自定义颜文字；必须大于 0 |
| `max_total` | int | 1000 | 全部自定义条目总数上限；不得小于 `max_per_mood` |
| `max_hidden` | int | 2000 | 被禁用的内置条目上限；必须大于 0 |

## kaomoji

按 12 个细分类分组的精选变体数组：`happy` `cute` `love` `shy` `angry` `sad` `fear` `pain` `tired` `speechless` `surprised` `neutral`。
`neutral` 可配置精选条目；`love`/`shy` 属于 cute 粗类，`fear`/`pain` 属于 sad 粗类。细分类没有变体时，选择器自动回退到粗类变体。
材料库加载后与精选分层保留：精选一层、材料库一层，两层互不重复。

约束（加载时校验，违反即禁用）：
- 单条 ≤ 16 个 Unicode 码点；
- 不含换行/制表符；
- 不含 Emoji（U+1F000–U+1FAFF、U+2600–U+27BF、变体选择符、ZWJ、肤色修饰符）；
- 不同情绪之间不得重复；
- `neutral` 可配置精选条目。

材料库条目在加载时按同一套红线过滤（超长、含 Emoji、重复直接丢弃）。
`tools/check_hardcode.py` 会额外扫描 `assets/mneko/kaomoji`，校验清单计数、长度、Emoji、跨分类重复，并确认源码没有写死材料库条目。

选取规则：分层随机。按「我的 → 精选 → 材料库」三段权重决定层，再在层内均匀抽一条，并排除该情绪最近抽过的 `avoid_recent` 条；同一句不再固定同一条。
随机源由 `KaomojiSelector` 注入（生产 `Random.Default`，单测固定种子），`tools/check_hardcode.py` 禁止其他位置自行构造随机源。

## 应用内设置（覆盖层）

主设置页的「喵语」页可以直接调以下项，不需要改配置文件：

| 设置项 | 覆盖的配置键 | 范围 |
|---|---|---|
| 启用喵语 | `enabled` | 开关 |
| 内置颜文字材料库 | `kaomoji_library.enabled` | 开关 |
| 搜索框里也追加 | `allow_in_search` | 开关 |
| 不追加的应用 | `blocked_packages` | 完整列表；候选 = 最近输入目标 ∪ 出厂黑名单，最多 50 条 |
| 最近去重窗口 | `kaomoji_selection.avoid_recent` | 0–10 |
| 精选占比 | `kaomoji_selection.curated_weight` | 0%–100% |
| 我的占比 | `kaomoji_selection.mine_weight` | 0%–100%，与精选占比之和不得超过 100% |
| 颜文字置信度 | `emotion.kaomoji_min_confidence` | 0%–100% |
| 中性阈值 | `emotion.neutral_max_confidence` | 0%–100% |

黑名单候选取自输入法真正被唤起过的包名（`mneko__recent_apps`，最多 20 个，最新在前），加上出厂黑名单——后者即使没在这台设备出现过也列出来，否则用户无法取消。不枚举已安装应用，因此不需要 `QUERY_ALL_PACKAGES` 等包可见性权限。
黑名单按完整列表覆盖而不是追加：取消勾选即真正解除。覆盖值写入前会丢弃非法包名与重复项，整份写坏时回落到出厂值；与出厂值一致时不落盘，保证配置升级后仍能跟随。

「颜文字库」页：从喵语设置页进入，按 12 类细情绪展示精选、自定义与材料库条目，顶部标注情绪模型实际支持的细类与每类条数。
长按条目可删除自定义条目或禁用内置条目；添加条目与内置资产走同一套红线（≤16 码点、无 Emoji、去重），并受 `kaomoji_user` 容量上限约束。
添加框的「从其他分类选择」可先浏览其他 11 类再挑一条，等价于把该条加入当前情绪的自定义层，同样走一遍红线与容量校验。
自定义与禁用清单存在 `mneko__user_kaomoji` 一个键里，写入即触发运行时重载，下一次输入生效；「恢复默认」只回滚阈值与开关，不清理这部分内容，清空入口单独放在颜文字库的「管理」分组。

优先级：`assets/mneko/mneko_config.json` 出厂值 → SharedPreferences 覆盖值（键前缀 `mneko__`）→ 范围收敛。
设置页的默认值在启动时从 assets 配置读取，代码里不另存一份阈值；没被用户改过的键不会写入覆盖层，因此配置文件升级后仍会自动跟随新默认值。

生效时机：保存后输入法服务监听到喵语键变更，防抖 300ms 重载运行时并重建选择器，下一次输入即用新值，不需要重启应用。
重载时若材料库开关未变，会复用已解析的颜文字池，避免反复读取上千条材料。
两个阈值的覆盖值会在合并时收敛为 `neutral_max_confidence <= kaomoji_min_confidence`，不会因为调反而让整份配置作废；设置页在冲突时也会把中性阈值改写为颜文字阈值并刷新显示。
「恢复默认」清空全部覆盖键，立即回到 assets 配置。

### 键盘内开关

输入法工具栏（候选栏右侧）有一个「喵开 / 喵关」按钮，对应主题 `tool_bar.buttons` 里的 `Mneko_switch`，预设键定义在 `preset_keys.Mneko_switch`。
按钮走 `command: switch_mneko`，只改写 `enabled` 覆盖值，和设置页的总开关是同一份状态；关闭后缓冲区不再追加固定后缀与颜文字，表现与普通输入法一致。
按钮文案通过 `toggle: mneko_mode` + `option_styles` 切换；`mneko_mode` 不是 Rime 方案选项，只作为输入栏刷新信号，真实状态以 `mneko__enabled` 为准。

# Mneko 配置说明（docs/config.md）

唯一配置源：`app/src/main/assets/mneko/mneko_config.json`。
代码中不保存任何默认值；任一必填键缺失、类型错误或取值非法时，功能整体禁用（仅 DEBUG 日志）。

## 顶层

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `version` | int | 1 | 配置版本，必须 > 0 |
| `enabled` | bool | true | 总开关 |
| `debug_log` | bool | false | 仅控制 DEBUG 级别 Timber 日志，默认关闭 |
| `meow_token` | string | "喵" | 固定追加词，不得为空 |
| `separator` | string | " " | 喵与颜文字之间的分隔符；无颜文字时不出现 |
| `insert_mode` | enum | `before_terminal` | `before_terminal` 保留句末标点；`after_terminal` 追加在标点后 |
| `terminal_chars` | string | `。！？!?…～~.` | 句末标点字符集合，按单字符匹配 |
| `terminal_max_chars` | int | 4 | 连续句末标点串上限，超出部分归入句子 |
| `max_scan_chars` | int | 200 | 向前扫描句子的最大字符数 |
| `max_sentence_chars` | int | 60 | 超长句不处理（视为正文/粘贴） |
| `min_cjk_chars` | int | 3 | 整句最少汉字数 |
| `min_cjk_ratio` | double | 0.35 | 汉字占非空白字符的最低比例 |
| `paste_burst_chars` | int | 8 | 单次光标长度跳变超过该值即判为粘贴 |
| `terminal_fallback_ms` | long | 1200 | 句末标点兜底触发的等待时间 |
| `idle_fallback_ms` | long | 2000 | 无标点时"停止输入"多久自动结算；拼音组字期间不计时 |
| `recent_applied_ttl_ms` | long | 5000 | 跨字段幂等窗口：同一 App 内同句在该时间内不重复追加 |
| `recent_applied_limit` | int | 16 | 跨字段幂等记录上限，超出后淘汰最早记录 |
| `allow_in_search` | bool | false | 是否允许在 `IME_ACTION_SEARCH` 输入框追加 |
| `blocked_packages` | string[] | termux / vscode | 命中即整句跳过 |

## voice

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `enabled` | bool | true | 语音输入总开关 |
| `return_append_delay_ms` | long | 350 | 外部语音输入法写入整句后，切回喵语键盘时延迟多久追加 |
| `result_max_chars` | int | 120 | 单次识别结果最多采纳的字符数 |
| `record_max_ms` | long | 15000 | 单次录音上限（长按不松手时的保护） |

## gate

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `command_prefix_chars` | string | `/!#>` | 行首出现即视为命令语义 |
| `mention_pattern` | string | `@[A-Za-z_][A-Za-z0-9_]*` | 提及语义正则，预编译后使用 |

## emotion

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `kaomoji_min_confidence` | double | 0.60 | 规则判定 ≥ 该置信度输出情绪 + 颜文字 |
| `neutral_max_confidence` | double | 0.35 | 低于该值视为 neutral，仅加喵 |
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
- 模型给出 neutral 且足够自信时，本次只追加固定后缀，不追加颜文字；
- 模型主导的判定不再套用 `kaomoji_min_confidence`，其阈值由 `min_confidence` / `min_margin` 负责。

模型由 `materials/emotion_model/train.py` 训练并导出，语料为本项目原创，训练脚本与 `report.json` 一并入库。

## kaomoji_library

内置颜文字材料库（随 APK 打包，不需要联网）。

| 键 | 类型 | 默认 | 说明 |
|---|---|---|---|
| `enabled` | bool | true | 是否在启动时把材料库并入配置内精选 |
| `index_asset` | string | `mneko/kaomoji/index.json` | 材料库清单路径（相对 assets 根）；不得为空 |

材料库结构：`index.json` 的 `taxonomy[]` 给出 `id`（12 类细分类）、`app_emotion`（8 类粗情绪）与 `file`（相对 `index.json` 所在目录），各分类文件为字符串数组。
加载时优先按 `id` 归并到细分类，旧清单只有 `app_emotion` 时回退到粗类；`neutral` 分类直接跳过；配置内精选始终排在最前，跨分类重复条目只保留首次出现。
清单缺失、文件损坏或条目不合规时只丢弃对应条目，不影响 `kaomoji` 精选与整体功能。

## kaomoji

按 12 个细分类分组的精选变体数组：`happy` `cute` `love` `shy` `angry` `sad` `fear` `pain` `tired` `speechless` `surprised` `neutral`。
`neutral` 必须为空；`love`/`shy` 属于 cute 粗类，`fear`/`pain` 属于 sad 粗类。细分类没有变体时，选择器自动回退到粗类变体。
材料库合并后，精选排在每个细分类的最前面，其后是材料库条目。

约束（加载时校验，违反即禁用）：
- 单条 ≤ 16 个 Unicode 码点；
- 不含换行/制表符；
- 不含 Emoji（U+1F000–U+1FAFF、U+2600–U+27BF、变体选择符、ZWJ、肤色修饰符）；
- 不同情绪之间不得重复；
- `neutral` 必须为空数组。

材料库条目在加载时按同一套红线过滤（超长、含 Emoji、重复直接丢弃）。
`tools/check_hardcode.py` 会额外扫描 `assets/mneko/kaomoji`，校验清单计数、长度、Emoji、跨分类重复，并确认源码没有写死材料库条目。

选取规则：`crc32(UTF-8(NFC(去后缀、去首尾空白、不含句末标点))) % variants.size`，同一句必得同一变体。

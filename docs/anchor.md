# Mneko 接入锚点（docs/anchor.md）

基线：Trime tag `v3.3.13`（commit `b5cad1a49095a3652e9188982de400ca3a653f37`），本地路径 `e:\喵语\trime`。
本文件记录改造时实际定位到的接入点；行号以本仓库当前工作区为准（改造后）。

## 1. 唯一提交出口

| 项 | 值 |
|---|---|
| 文件 | `app/src/main/java/com/osfans/trime/ime/core/TrimeInputMethodService.kt` |
| 方法 | `fun commitText(text: String)` |
| 行号 | 624 |
| 原实现 | `ic.commitText(text, 1)`（composing 文本相同时 `finishComposingText()`） |
| 改造 | 末尾追加 `mneko.onTextCommitted(text)` |

全工程搜索结论：InputBarDelegate、LiquidWindow、ClipboardWindow、CommonKeyboardActionListener 等提交点都调用 `service.commitText(...)`；`updateComposingText` 属于 composing 预览，不进入后处理。

## 2. 触发点

| 事件 | 文件/方法 | 行号 | 说明 |
|---|---|---|---|
| 回车/动作键 | 同文件 `handleReturnKey()` | 357 | 在 `performEditorAction` / `sendDownUpKeyEvents` 之前同步调用 `mneko.onConfirmEnter()` |
| 失焦 | 同文件 `onFinishInputView()` | 605 | 先 `mneko.onFinishInput()`（内部探测 InputConnection），结束后 `mneko.onEditorFinished()` |
| 编辑器开始 | 同文件 `onStartInput()` | 546 | `mneko.onEditorStarted(attribute)` |
| 输入视图开始 | 同文件 `onStartInputView()` | 578 | `mneko.onInputViewStarted(attribute)` |
| Rime 上屏 | 同文件 `handleRimeMessage` → `RimeMessage.CommitTextMessage` | — | 最终仍经过 `commitText`，无需改 Rime 层 |

## 3. 动作位与 ascii 状态

| 项 | 位置 |
|---|---|
| 动作位解析 | `app/src/main/java/com/osfans/trime/ime/core/EditorEnterAction.kt:10` `resolve(inputType, imeOptions, actionId, actionLabel)` |
| ascii 缓存字段 | `app/src/main/java/com/osfans/trime/core/RimeApi.kt:17` `statusCached`；`core/RimeProto.kt:50` `StatusProto.isAsciiMode` |
| 读取方式 | `rime.run { statusCached.isAsciiMode }`（由 `MnekoRuntime` 注入，异常回退 false） |

## 4. 资源与配置

| 项 | 位置 |
|---|---|
| 配置源 | `app/src/main/assets/mneko/mneko_config.json` |
| 读取时机 | `TrimeInputMethodService.onCreate()`（第 186 行起创建 `MnekoRuntime` 并 `start()`，IO 线程加载，主线程不阻塞） |
| Manifest | `app/src/main/AndroidManifest.xml`（未新增任何权限，尤其无 `INTERNET`） |

## 5. 新增模块

`app/src/main/java/com/osfans/trime/mneko/`：

- `MnekoConfig.kt`、`MnekoContext.kt`、`AndroidInputTypes.kt`、`Hashing.kt`
- `SentenceTracker.kt`、`MnekoCommitter.kt`、`TextInjector.kt`、`KaomojiSelector.kt`
- `gate/`（GateModels、GateRules、ContextGate）、`emotion/`（Emotion、EmotionResult、EmotionEngine）
- `AndroidCommitSink.kt`、`MnekoRuntime.kt`（仅这两个依赖 Android）

## 6. 未改动的部分

librime / C++ 源码、Rime 方案 YAML、词库、键盘 UI、候选栏、主题、Manifest 权限。

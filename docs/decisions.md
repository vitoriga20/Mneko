# Mneko 关键决策（docs/decisions.md）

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

去重键 = `fieldInstanceId * 31 + crc32(normalize(sentence))`；`normalize` 先剥离本次注入的 `injected_suffix`，再 NFC + trim。`injected_suffix` 跨字段保留，配合 `recent_applied_*`（默认 5s / 16 条）防止"收起键盘→重新唤起→再收起"把同一句重复追加。

## 8. 粘贴判定

`commitText` 增量维护"期望光标长度"；确认时若实际光标前文本长度与期望差值超过 `paste_burst_chars`，判定为粘贴并跳过本次。系统上下文菜单粘贴不经过 `commitText`，只能靠该长度差检出。

## 9. 多行、收起键盘与物理键盘

- `TYPE_TEXT_FLAG_MULTI_LINE` 的 ENTER 视为换行，不在 ENTER 触发追加。
- 无句末标点时使用"输入停顿"兜底：最后一次提交后 `idle_fallback_ms`（默认 2000ms）内无新提交且未在拼音组字，结算一次；期间继续输入会重置计时。
- 追加前要求光标不在上一次插入的后缀内部（用户把光标点进颜文字时句子被截断，直接判重跳过）；其余情况按用例 18 只处理光标前的句子。
- 失焦追加在 `onFinishInputView(finishingInput = true)` 执行；同时新增"收起键盘"触发（`finishingInput = false`），但要求本轮输入会话内确实由喵语提交过文字，避免对旧文本原样收起键盘时误追加。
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

- `luna_pinyin.schema.yaml` 的 `simplification` 开关设 `reset: 1`，默认输出简体；`default.yaml` 的 `save_options` 已包含该项，用户切换后仍可记住。
- 首次部署方案列表收敛为 `luna_pinyin` 单方案（`default.yaml` 与 `UserDataManager.SCHEMA_LIST_CUSTOM_PATCH` 同步），避免出现第二套使用 `zh_simp` 的简化字方案导致切换入口失效。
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
- 合并时机在启动线程内（`MnekoRuntime.start`），先与配置精选合并再构造 `MnekoCommitter`；运行期不再区分来源，`KaomojiSelector` 仍是 `crc32 % size` 的确定性选取。
- 精选始终排在最前：`crc32 % size` 的落点若命中精选区，行为与未接材料库时一致，可解释、可回滚。
- 材料库按 `id` 归并到 12 类细情绪，不再把 `love/shy` 折叠进 `cute`、`fear/pain` 折叠进 `sad`；细分类为空时选择器自动回退到粗类。
- 材料库条目过同一套红线：≤16 码点、无 Emoji、无控制字符、跨情绪去重；不合法条目静默丢弃，不影响功能。
- `neutral` 分类跳过：`MnekoCommitter` 只在非 neutral 情绪追加颜文字，提示词 §5 也要求 neutral 变体为空。
- 材料库由 `materials/kaomoji/tools/collect.py` 生成并导出到 assets，导出时按 App 的 16 码点上限再收紧一次，避免 APK 装无用数据。
- `tools/check_hardcode.py` 新增材料库扫描：清单计数、长度、Emoji、跨分类重复、源码写死条目，以及模型资产 sha256/维度校验。

# Long Tasks, Markdown Tables, Accept-All & Deferred Fixes Implementation Plan

> **For agentic workers:** Steps use checkbox (`- [ ]`) syntax. Execute inline; verify each component with tests before moving on.

**Goal:** 支持长程工具任务、Markdown 表格渲染与全权限「全部接受」确认按钮，并清理上轮 UI 遗留项。

**Architecture:** `KeiConfig` 扩大 `maxToolRounds` 默认与上限；`MarkdownRenderer` 引入 `Block`/`Table` 模型 + `MarkdownTableLayout` 纯布局 + `KeiScreen` 表格绘制；`ConfirmationResult.ALLOW_ALL` + `ToolRegistry` 会话级自动接受 + `KeiScreen`/`KeiConfirmationOverlay` 两行网格按钮（含全部接受）；修复滑条步进吸附、确认卡警告重叠与主界面窄宽度输入框/按钮重叠。

**Tech Stack:** Java 17 / Forge 1.20.1 / JUnit 5.

**Spec/context:** 用户测试记录 `chat-35fde406ad10.jsonl`（markdown 表格未渲染、达到 32 轮上限）与 `latest.log`。

## Global Constraints

- 既有确认策略仍保留 `ALLOW_ONCE`/`ALLOW_SESSION` 语义：operator 工具默认仍逐次确认且隐藏“本会话允许”；新增 `ALLOW_ALL` 在**所有权限**确认卡显示，点击后本会话所有后续确认都跳过，无需二次确认；`clearSessionApprovals()`（新建/切换/删除会话）会清除。
- 不改现有工具权限等级、文件保护、审计脱敏；不引入第三方库。
- Markdown 表格保持纯 Java 解析；表格布局/列宽可单测；聊天区宽度窄时单元格换行。
- 构建/测试：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test build`。

## Tasks

- [x] **Task 1: 扩大连续工具轮次 + 滑条步进吸附**
  - `KeiConfig`：`maxToolRounds` 默认 64，范围 1–256（comment 更新）；`uiOpacity` 读写吸附到 5 的倍数（40–100）。
  - `KeiSliderMath.snapValue(value,min,max,step)` + `KeiSlider` 构造/setValue 吸附；`KeiSliderMathTest` 补用例。
  - 同步测试实例 `config/mykei-client.toml` 的 `maxToolRounds=64`（仅改该键）。
- [x] **Task 2: Markdown 表格渲染**
  - `MarkdownRenderer`：`Block` sealed、`Line implements Block`、`Alignment`、`Table`；`parse` 返回 `List<Block>`；解析 GFM pipe 表格、对齐、转义 `\|`、单元格补空列，表格遇空行/无管道行结束。
  - `MarkdownTableLayout.columnContentWidths(naturalWidths, availableWidth)`：按比例分配列宽、最小列宽、填满可用宽度；测试 `MarkdownTableLayoutTest`。
  - `KeiScreen`：`ChatLine` 支持表格视觉行；表头 accent 加粗、body 用正文色、外框/分隔线/表头强调线；单元格按列宽 `KeiAppearance.split` 换行、按对齐偏移；行数参与滚动/裁剪。
  - `MarkdownRendererTest` 更新为 Block 断言并新增表格测试。
- [x] **Task 3: 「全部接受」确认策略与 UI**
  - `ConfirmationResult` 增加 `ALLOW_ALL`；`ToolRegistry` 增加 `sessionAllowAll`，`needsConfirmation` 优先跳过；`ALLOW_ALL` 对 operator/ALWAYS 均生效；`clearSessionApprovals` 清除；`ToolRegistryTest` 覆盖。
  - `KeiChatController.resolveConfirmation` 对 `ALLOW_ALL` 不降级；`KeiChatControllerTest` 覆盖 operator 下 ALLOW_ALL 一次后不再确认。
  - `ConfirmationOverlayLayout` 改两行网格（allowOnce/allowSession/allowAll/deny；operator 时 deny 占满第二行），新增 `allowAll` 字段；测试更新。
  - `ConfirmationCardLayout` 纯类 + 测试；`KeiScreen` 确认卡两行网格按钮 + `allowAllButton`，修复多行 operator 摘要/警告/按钮重叠；`KeiConfirmationOverlay` 渲染与点击 `ALLOW_ALL`。
  - i18n：`kei.button.allow_all`、更新 operator 描述/警告（中英同步）；`KeiPrompt` 更新确认规则 + Markdown 表格提示。
  - 修复主界面字段具体类型（`KeiTextField`/`KeiButton`）与 427px 宽输入框/发送按钮 2px 间距。
- [x] **Task 4: 全量验证、部署、文档与审查**
  - `./gradlew --no-daemon test build`，确认测试数并更新 `docs/DESIGN.md`/`docs/HANDOFF.md`（maxToolRounds 64/1–256、Markdown 表格、ALLOW_ALL 策略、测试数）。
  - 部署 jar 到 `my-KEI-Test/mods/mykei-0.1.0.jar`；测试配置 `maxToolRounds=64`。
  - 最终 fresh subagent 审查；修复 Critical/Important；清理工作区。

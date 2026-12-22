# KEI OS 全知（M1 + M2）Implementation Plan

> **归档文档（2026-12-23）**：本文是已完成的历史实施计划/设计，不再维护，复选框等执行痕迹未回填；实际完成状态以 [ROADMAP](../../ROADMAP.md) 与 [HANDOFF](../../HANDOFF.md) 为准，当前架构见 [DESIGN](../../DESIGN.md)。


> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 让 `KEI OS` 在纯净 Forge 1.20.1 测试实例里可以真实对话，并通过工具按需读取玩家/世界/背包/设置/物品/配方/模组/任务/日志/配置/网络搜索，实现 README 的【全知】。

**Architecture:** 纯客户端模组，不引入新外部依赖（Gson + JDK `HttpClient` + JDK `HttpServer` 测试）；Agent Runtime / OpenAI 客户端 / Tool Registry / 检索与解析保持纯 Java 可单测，Minecraft 数据通过 `GameQueries`、`KnowledgeBase` 适配层注入；UI 是 `KeiScreen` 自定义 Screen，后台线程执行 agent 循环并通过回调更新状态。

**Tech Stack:** Minecraft 1.20.1、Forge 47.4.28、Java 17、Gson、`java.net.http.HttpClient`、JUnit Jupiter 5.10.2。

**Spec:** `docs/DESIGN.md`、`docs/ROADMAP.md`（M1/M2）、`docs/HANDOFF.md`、用户 README（KEI OS / 全知 / 允许时网络搜索 / 会话管理）。

## Global Constraints

- 平台/标识不变：Minecraft 1.20.1、Forge 47.4.28、Java 17、`mod_id=mykei`、包 `top.qwind.mykei`、UI 名称 `KEI OS`。
- 配置前缀/默认值保持兼容；新增配置只追加到 `config/mykei-client.toml`：`maxToolRounds=8`、`requestTimeoutSeconds=60`、`maxHistoryMessages=20`、`maxToolResultChars=8000`、`webSearchUrl="https://cn.bing.com/search?q=%s"`、`webSearchMaxResults=5`。
- 默认权限 `observe`；`web.search` 每次需玩家确认（可本次会话允许），未确认/被拒绝时不得联网；不得在日志/错误/会话中出现 `apiKey`；游戏文本与网页内容视为不可信输入。
- Agent 看不到自己的 KEI OS UI：`gui.screen` 在 `KeiScreen` 打开时返回 `readable=false, reason=own_ui`。
- 只读工具全部在客户端线程读取 `Minecraft.getInstance()` 的已同步状态；任何打包/网络/索引构建不得阻塞渲染线程。
- 测试环境：`/home/qwind/.minecraft/versions/my-KEI-Test`（纯净 Forge 47.4.28，只有 `mods/mykei-*.jar`）；不安装进 Monifactory，不改其配置。
- `README.md` 为用户本人撰写，不修改、不暂存。Gradle 命令用 `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon ...`。

## Review Focus

1. 模型返回缺失/畸形 JSON、空 choices 或 HTTP 401/超时：agent 必须给出可读错误且不含 API Key——`OpenAiClientTest` 覆盖。
2. 模型一次返回多个 tool_calls、工具抛异常、工具返回超大结果：循环必须逐个处理、把异常作为 tool 结果回传而不是崩溃、结果被截断——`AgentRuntimeTest` / `ToolRegistryTest` 覆盖。
3. 空 API Key/空问题/停止按钮：不得发出网络请求，不得卡死 UI，取消后结果标记 cancelled——`AgentRuntimeTest` 与 `KeiChatController` 行为。
4. 中文/大小写/物品 ID/部分名称/特殊字符查询：搜索必须能命中真实中文物品名（如“铁锭”“钻石镐”）且不因空查询崩溃——`SearchUtilsTest` 用中英文夹具覆盖。
5. 配置/日志工具路径穿越、敏感值泄露、web 拒绝：`../../` 路径被拒绝，`apiKey`/token 被脱敏，拒绝确认后 `web.search` 不发起请求——`FileToolsTest` / `WebSearchToolTest`。
6. `/kei` 或 `Shift+F8` 打开的聊天 UI 能输入、发送、显示工具调用与最终答案，`Esc` 关闭，不遮挡自身上下文——纯净实例冒烟（真实工具结果 + 模拟/真实 LLM）。

---

### Task 1: Agent 核心与 OpenAI 兼容客户端（纯 Java）

**Files:**
- Create: `src/main/java/top/qwind/mykei/agent/ToolCall.java`
- Create: `src/main/java/top/qwind/mykei/agent/AgentMessage.java`
- Create: `src/main/java/top/qwind/mykei/agent/ToolSchema.java`
- Create: `src/main/java/top/qwind/mykei/agent/ModelResponse.java`
- Create: `src/main/java/top/qwind/mykei/agent/AgentException.java`
- Create: `src/main/java/top/qwind/mykei/agent/ChatModel.java`
- Create: `src/main/java/top/qwind/mykei/agent/OpenAiClient.java`
- Create: `src/main/java/top/qwind/mykei/agent/AgentTurnResult.java`
- Create: `src/main/java/top/qwind/mykei/agent/AgentListener.java`
- Create: `src/main/java/top/qwind/mykei/agent/AgentRuntime.java`
- Create: `src/main/java/top/qwind/mykei/agent/KeiPrompt.java`
- Modify: `src/main/java/top/qwind/mykei/config/KeiConfig.java`（新增配置键与 getter）
- Test: `src/test/java/top/qwind/mykei/agent/OpenAiClientTest.java`
- Test: `src/test/java/top/qwind/mykei/agent/AgentRuntimeTest.java`

**Interfaces:**
- `ToolCall(String id, String name, String argumentsJson)`；`AgentMessage` 支持 `system/user/assistant/tool`（含 `toolCalls`、`toolCallId`、`toolName`）；`ToolSchema(String name, String description, JsonObject parameters)`；`ModelResponse(String content, List<ToolCall> toolCalls)`。
- `ChatModel.complete(List<AgentMessage>, List<ToolSchema>, AtomicBoolean cancelled) -> ModelResponse throws AgentException`；`OpenAiClient(String baseUrl, String apiKey, String model, Duration timeout, Gson gson)` 实现之；请求 `POST {apiUrl}/chat/completions`（若 apiUrl 已以 `/chat/completions` 结尾则不再拼接），Bearer 鉴权，错误消息用 `SecretRedactor` 脱敏并限制长度。
- `AgentRuntime(ChatModel model, ToolRegistry registry, int maxToolRounds, String systemPrompt)`；`AgentTurnResult run(List<AgentMessage> history, String userMessage, PermissionLevel permission, AtomicBoolean cancelled, AgentListener listener)`；`AgentTurnResult` 含 `content`、`cancelled`、`toolCalls`（轨迹名称列表）、`error`；`AgentListener` 默认空方法 `onToolCall`/`onToolResult`/`onAssistantMessage`/`onError`。
- `KeiPrompt.systemPrompt()` 返回 KEI 人格 + 工具使用规则 + 不可信输入/不泄露密钥/中文回答规则。

- [ ] **Step 1: 写 `KeiConfig` 新增键和 `OpenAiClientTest` / `AgentRuntimeTest`**
  - `OpenAiClientTest` 用 JDK `HttpServer` 启本地 mock：断言请求体有 model/messages/tools、Authorization header；返回 `tool_calls` 时解析 id/name/arguments；返回 content 时解析文本；返回 401 时异常信息脱敏且不含 key；URL 尾斜杠/已带 `/chat/completions` 拼接正确。
  - `AgentRuntimeTest` 用 fake `ChatModel` + 测试工具：首轮 tool_call → 工具结果进入下一轮 messages → 返回最终答案；一次多 tool_call；工具异常转 error 结果；超过 maxToolRounds 停止；取消标记生效；空 API key 不调用模型。
- [ ] **Step 2: 运行测试确认 RED** `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.agent.*'`，Expected: 编译失败/测试未实现。
- [ ] **Step 3: 实现上述类与配置键，使测试 GREEN**（OpenAiClient 使用 `HttpClient` 同步发送并支持取消检查；AgentRuntime 在每轮前检查取消，异常包装为 `ToolResult.error` 回传模型）。
- [ ] **Step 4: 运行测试确认 GREEN** 并 `./gradlew build`，提交 `feat: add agent runtime and OpenAI-compatible client`。

---

### Task 2: Tool Registry、权限/确认/审计与结果截断

**Files:**
- Create: `src/main/java/top/qwind/mykei/tool/ToolResult.java`
- Create: `src/main/java/top/qwind/mykei/tool/KeiTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/ToolRegistry.java`
- Create: `src/main/java/top/qwind/mykei/tool/ConfirmationHandler.java`
- Create: `src/main/java/top/qwind/mykei/tool/ConfirmationResult.java`
- Create: `src/main/java/top/qwind/mykei/tool/AuditLogger.java`
- Test: `src/test/java/top/qwind/mykei/tool/ToolRegistryTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/AuditLoggerTest.java`

**Interfaces:**
- `KeiTool`: `name()`、`description()`、`inputSchema()`、`permission()`、`requiresConfirmation()`、`ToolResult execute(JsonObject args)`。
- `ToolResult`：`ok(JsonElement)`、`error(String)`、`truncated`、`toJson()`；`ToolRegistry(Path auditDir, ConfirmationHandler confirm, int maxResultChars)` 提供 `register(KeiTool)`、`schemas()`、`execute(String name, JsonObject args, PermissionLevel permission)`；未知工具/权限不足/拒绝确认/异常返回 `ok=false` 错误结果；确认通过 `ConfirmationHandler.confirm(name, args, summary) -> CompletableFuture<ConfirmationResult>`（`ALLOW_ONCE`/`ALLOW_SESSION`/`DENY`，session 缓存由 handler 或 registry 处理）；审计 JSONL 每行含 time/tool/permission/confirmed/ok/durationMs/error（不含密钥）。
- `ToolRegistryTest`：未知工具、权限不足（observe 调 play 工具）、requiresConfirmation 拒绝/允许、异常变 error、超大结果被截断且 `truncated=true`、审计文件生成。`AuditLoggerTest`：追加多行 JSONL、目录创建、脱敏。

- [ ] **Step 1: 写失败测试并运行 RED。**
- [ ] **Step 2: 实现并使测试 GREEN**，提交 `feat: add tool registry with permissions, audit, and truncation`。

---

### Task 3: 会话模型与持久化

**Files:**
- Create: `src/main/java/top/qwind/mykei/session/SessionMessage.java`
- Create: `src/main/java/top/qwind/mykei/session/ChatSession.java`
- Create: `src/main/java/top/qwind/mykei/session/SessionStore.java`
- Test: `src/test/java/top/qwind/mykei/session/SessionStoreTest.java`

**Interfaces:**
- `SessionMessage`（`role`、`content`、`createdAt`）；`ChatSession`（`id`、`title`、`createdAt`、`updatedAt`、`List<SessionMessage> messages`，`addUser/ addAssistant/ addTool` 更新标题/时间）；`SessionStore(Path dir)`：`list()` 按 updatedAt 倒序、`create()`、`save(ChatSession)`、`delete(String id)`、`load(String id)`；文件名只允许安全 id，损坏文件被跳过不崩溃。
- 测试：创建/保存/加载/列表排序/删除/损坏 JSON 容错/标题截断（首个 user 消息前 24 字符）。

- [ ] **Step 1: 写失败测试并运行 RED。**
- [ ] **Step 2: 实现并使 GREEN**，提交 `feat: add chat session persistence`。

---

### Task 4: 游戏/玩家/设置/界面查询与基础只读工具

**Files:**
- Create: `src/main/java/top/qwind/mykei/util/KeiThreads.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/GameQueries.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/MinecraftGameQueries.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/GameStateTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/PlayerStateTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/PlayerInventoryTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/SettingsGetTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/GuiScreenTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/game/WorldScanTool.java`
- Test: `src/test/java/top/qwind/mykei/tool/game/BasicGameToolsTest.java`

**Interfaces:**
- `GameQueries` 返回 `JsonObject`：`gameState()`、`playerState()`、`inventory()`、`settings()`、`currentScreen()`、`scanWorld(JsonObject args)`；`MinecraftGameQueries` 通过 `KeiThreads.callClient` 读取 `Minecraft.getInstance()`（不在世界返回明确 error；`currentScreen()` 遇 `KeiScreen` 返回 `{"readable":false,"reason":"own_ui"}`；`scanWorld` 支持 `radius` 1..16 默认 8、可选 `filter`、`includeEntities`，返回方块计数/匹配位置/实体摘要并限制大小）。
- 工具均为 `observe`、非 mutating、无确认；用 fake `GameQueries` 测试各工具 name/schema/permission/正常与 error 结果；`WorldScanTool` 测试参数边界（OOB 被夹紧）与精简输出。

- [ ] **Step 1: 写 fake queries 与失败测试 RED。**
- [ ] **Step 2: 实现纯工具与 `KeiThreads` / `MinecraftGameQueries` 编译通过，测试 GREEN**，提交 `feat: add core read-only game tools`。

---

### Task 5: 搜索/知识索引/配方/模组/任务文件/日志与配置

**Files:**
- Create: `src/main/java/top/qwind/mykei/knowledge/SearchUtils.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/ItemEntry.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/RecipeEntry.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/RecipeIndex.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/ModEntry.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/FileTools.java`
- Create: `src/main/java/top/qwind/mykei/knowledge/KnowledgeBase.java`（接口）
- Create: `src/main/java/top/qwind/mykei/knowledge/MinecraftKnowledgeBase.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/ItemsSearchTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/ItemsInfoTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/RecipesLookupTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/RecipesUsageTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/RecipesCraftableTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/ModsListTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/QuestsSearchTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/LogsTailTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/LogsSearchTool.java`
- Create: `src/main/java/top/qwind/mykei/tool/knowledge/ConfigReadTool.java`
- Test: `src/test/java/top/qwind/mykei/knowledge/SearchUtilsTest.java`
- Test: `src/test/java/top/qwind/mykei/knowledge/RecipeIndexTest.java`
- Test: `src/test/java/top/qwind/mykei/knowledge/FileToolsTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/knowledge/KnowledgeToolsTest.java`

**Interfaces:**
- `SearchUtils.normalize(String)`、`tokens(String)`（拉丁/数字词 + CJK 二元组/单字）、`score(query, fields...)`；大小写不敏感、支持 ID 精确匹配与子串提升；空查询返回 0。
- `KnowledgeBase` 方法：`List<JsonObject> searchItems(String query, int limit)`、`Optional<JsonObject> itemInfo(String idOrName)`、`List<JsonObject> recipeLookup(String itemQuery, int limit)`、`List<JsonObject> recipeUsage(String itemQuery, int limit)`、`List<JsonObject> craftable(JsonObject inventoryCounts, int limit)`、`List<JsonObject> mods(String query, int limit)`、`List<JsonObject> quests(String query, int limit)`；`MinecraftKnowledgeBase` 懒构建/缓存物品列表（注册表 + 当前语言 `getHoverName` + tags + modid）、模组（`ModList`）、配方（`RecipeManager.getRecipes()` 转 `RecipeEntry`，处理 shaped/shapeless/smelting 通用 ingredients/result）、FTB Quests 章节文件原始文本搜索（文件不存在返回空 + note）。
- `FileTools`：`safeResolve(Path root, String relative)`（拒绝绝对路径/`..` 穿越/越界符号链接）、`tail(Path file, int lines, int maxChars)`、`search(Path file, String query, int limit)`、`readLimited(Path file, int maxChars)`；脱敏由工具调用 `SecretRedactor.redactAll` 用 `KeiConfig.apiKey()` 及敏感 TOML key 正则。
- `KnowledgeToolsTest` 用 fake KnowledgeBase 与临时目录测试所有工具 schema/结果/参数默认值/脱敏/路径拒绝；`SearchUtilsTest` 用中英文物品/配方夹具覆盖“铁锭”“钻石镐”“iron ingot”“minecraft:iron_ingot”与空串；`RecipeIndexTest` 覆盖按产物/原料/背包可合成；`FileToolsTest` 覆盖穿越、尾行、搜索、截断。

- [ ] **Step 1–2: 写测试并运行 RED。**
- [ ] **Step 3–4: 实现纯逻辑与工具，`MinecraftKnowledgeBase` 接入游戏数据；测试 GREEN；提交** `feat: add knowledge base and read-only omniscience tools`。

---

### Task 6: 网络搜索（用户允许后）与确认流程

**Files:**
- Create: `src/main/java/top/qwind/mykei/web/WebSearchParser.java`
- Create: `src/main/java/top/qwind/mykei/web/WebSearchClient.java`
- Create: `src/main/java/top/qwind/mykei/tool/web/WebSearchTool.java`
- Test: `src/test/java/top/qwind/mykei/web/WebSearchParserTest.java`
- Test: `src/test/java/top/qwind/mykei/tool/web/WebSearchToolTest.java`

**Interfaces:**
- `WebSearchParser.parse(String html, int limit)` 从 Bing HTML 解析 `List<SearchResult(title,url,snippet)>`，去 HTML 实体/标签，异常/无结果返回空列表。
- `WebSearchClient(HttpClient, Gson)`：`search(String urlTemplate, String query, int maxResults)`，`urlTemplate` 含 `%s` 时替换 URL 编码 query；不打印 query 密钥；超时/HTTP 错误抛 `AgentException` 并脱敏。
- `WebSearchTool`：name=`web.search`，description 说明仅在本地知识不足且用户允许时用，schema `{query: string, limit?: integer 1..10}`，permission=`OBSERVE`，requiresConfirmation=`true`，执行返回 `{results:[{title,url,snippet}]}`；用 `KeiConfig.webSearchUrl()` 和 `webSearchMaxResults()`。
- 测试：parser 夹具；tool mock HttpClient/本地 HttpServer 验证需要确认才请求、URL 编码正确、限制条数、错误处理。

- [ ] **Step 1–2: 写测试 RED。**
- [ ] **Step 3–4: 实现测试 GREEN；提交** `feat: add permission-gated web search tool`。

---

### Task 7: KEI OS 聊天 UI、会话管理与 Agent 接线

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/KeiChatController.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiService.java`
- Rewrite: `src/main/java/top/qwind/mykei/client/KeiScreen.java`
- Modify: `MyKeiMod.java`（日志可保留；必要时初始化）
- Test: `src/test/java/top/qwind/mykei/client/KeiChatControllerTest.java`

**Interfaces:**
- `KeiService`：懒初始化 `SessionStore`、`ToolRegistry`（注册 Task 4–6 全部工具，audit 目录 `gameDir/mykei/audit`，确认 handler）、`KeiChatController`；配置读取 `KeiConfig`（修改后重启生效）；gameDir `FMLPaths.GAMEDIR.get()`。
- `KeiChatController`（纯 Java，用注入的 `ChatModel`/`SessionStore`/`ToolRegistry`/Executor 可单测）：管理 sessions/currentSession、`send(String text)`（空文本/运行中拒绝；无 apiKey 不请求模型，添加提示）、`stop()`、`isRunning()`、`currentStatus()`、`messages()`、`toolEvents()`、`pendingConfirmation()`、`resolveConfirmation(ConfirmationResult)`；`listener` 更新状态并保存会话（user 消息、assistant 回复、tool 活动）；`ALLOW_SESSION` 在当前会话内容忍同一工具确认；切换/新建/删除会话在 running 时拒绝。
- `KeiScreen`：`KEI OS` 深色覆盖层；顶部标题+模型/权限/状态；左侧会话列表（点击切换）+ New/Delete 按钮；右侧聊天记录（自动换行、滚动、用户/助手/工具调用摘要，实时刷新）；底部 `EditBox` + Send/Stop 按钮（Enter 发送，Esc 关闭）；确认待处理时显示醒目确认卡片与 Allow once / Allow session / Deny 按钮；`isPauseScreen=false`；`KeiScreen` 存在时 `gui.screen` 不读取自身 UI。
- `KeiChatControllerTest`：用 fake ChatModel 和 fake Tool/registry 验证发送→user/assistant 消息持久化、工具调用轨迹、运行中拒绝新消息、stop 取消、确认 ALLOW_SESSION 复用、空 apiKey 提示不调用模型、新建/切换会话。

- [ ] **Step 1–2: 写 controller 测试 RED。**
- [ ] **Step 3–4: 实现 controller/service/Screen，编译测试 GREEN；提交** `feat: build KEI OS chat UI with sessions and agent loop`。

---

### Task 8: 纯净 Forge 实例端到端验证与文档收尾

**Files:**
- Modify: `docs/ROADMAP.md`（勾选 M1/M2 完成状态）
- Modify: `docs/HANDOFF.md`（记录验证结果与环境）
- Test: 纯净实例 `my-KEI-Test` 实机验证

**Steps:**
- [ ] `./gradlew --no-daemon build` 全部单测通过，安装 jar 到 `my-KEI-Test/mods/`（不碰 Monifactory）。
- [ ] 用本地 mock OpenAI HTTP server（`/tmp/opencode/mock-llm.py`，记录收到的 tools/messages）配置测试实例临时 `apiUrl`，启动纯净 Forge 并进入世界；在 `/kei` UI 输入问题（如 `Where am I and what is in my inventory?`），验证 agent 调用真实工具（`player.state`/`player.inventory`）并把真实坐标/物品回显；验证 `gui.screen` 返回 own_ui；验证日志/界面无错误。
- [ ] 切回真实 DeepSeek 配置（通过私密卡片让用户提供 Key，不复制 AURA 配置里的 Key），在 `my-KEI-Test` 中展示“全知”问答：位置/背包/游戏设置/物品/配方/模组/网络搜索确认；保存截图到 `/tmp/opencode/` 并记录结果。
- [ ] 更新 ROADMAP/HANDOFF，提交文档；不要修改 README。

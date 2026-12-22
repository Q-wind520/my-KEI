# 参与贡献

欢迎提交 Issue 和 PR！项目仍处于早期实现阶段，暂时没有严格的流程或格式限制；功能、修复、测试、文档、体验改进都欢迎。

## 项目简介

`my-KEI` 是 Minecraft 1.20.1（Forge 47.4.28）的纯客户端 AI Agent 模组，Java 17。

- **全知**：KEI OS 对话界面 + 工具调用，读取玩家/世界/背包/设置、物品/配方/模组/FTB Quests 任务书、日志/配置、截图，并在确认后联网搜索。
- **全能**：在权限、确认、审计与备份保护下，执行命令、修改设置/配置、直接交互方块/实体/背包/容器，以及回退界面键鼠操作。

当前进度见 [`docs/ROADMAP.md`](docs/ROADMAP.md)，详细设计与边界见 [`docs/DESIGN.md`](docs/DESIGN.md)，下一次会话的开发交接见 [`docs/HANDOFF.md`](docs/HANDOFF.md)。

## 开发环境

- JDK 17、Gradle 8.8（使用仓库自带 wrapper）
- Minecraft 1.20.1、Forge 47.4.28

```bash
export JAVA_HOME=/path/to/jdk17
./gradlew --no-daemon test
./gradlew --no-daemon build
```

构建产物位于 `build/libs/mykei-<version>.jar`。纯 Java 逻辑尽量保持不依赖 Minecraft 客户端，可直接用 JUnit 测试；游戏内验证建议使用独立 Forge 测试实例，避免影响日常整合包。

## 代码结构

| 目录 | 作用 |
| --- | --- |
| `src/main/java/top/qwind/mykei/agent/` | OpenAI 兼容客户端、tool-calling 循环、上下文与消息模型 |
| `src/main/java/top/qwind/mykei/tool/` | `KeiTool`、`ToolRegistry`、权限/确认/审计；下含 `game/`、`knowledge/`、`settings/`、`web/` 工具 |
| `src/main/java/top/qwind/mykei/action/` | 服务端直接动作、调度器、寻路、触及/视线校验、回退输入模拟 |
| `src/main/java/top/qwind/mykei/knowledge/` | 物品/配方/模组/任务书索引与检索 |
| `src/main/java/top/qwind/mykei/client/` | KEI OS Screen、设置页、确认覆盖层、HUD、截图、客户端事件 |
| `src/main/java/top/qwind/mykei/config/` | Forge 配置、主题颜色、敏感信息脱敏 |
| `src/main/java/top/qwind/mykei/session/` | append-only 会话 JSONL 持久化 |
| `src/test/java/` | JUnit 5 单元测试 |

## 改动建议

- **工具接入**：新工具在 `KeiService` 注册，并在 `KeiTool` 中声明正确的权限（`observe` / `play` / `operator`）与确认策略；写操作遵循现有确认、审计、备份与取消机制，不要绕过安全边界。
- **UI 文案**：同时更新 `src/main/resources/assets/mykei/lang/en_us.json` 和 `zh_cn.json`。
- **测试**：优先把纯逻辑抽成可测类并补 JUnit；暂时无法自动化的游戏内行为，在 PR 中写清手动验证步骤。新增不稳定/不确定的测试前先考虑是否真的必要。
- **安全**：不要提交真实 API Key、测试实例配置/存档、日志或截图中的隐私信息；处理配置和日志时注意脱敏。
- **文档**：改动行为或进度时同步更新相关文档；历史计划/设计归档在 `docs/archive/`，不要混入现行文档。
- **提交**：保持提交聚焦；提交信息建议使用 `feat: ...`、`fix: ...`、`docs: ...`、`test: ...`、`chore: ...`，不强制。

## 提交 PR

1. Fork 仓库并从 `main` 创建分支（也可以直接提交小修复）。
2. 确认 `./gradlew --no-daemon test` 通过，并在 PR 中说明改动内容、原因与验证方式。
3. 涉及游戏内交互/UI 时，附截图或复现步骤会更方便审阅，但不是必须。

不需要等作品完美再提 PR，草稿或早期方案也欢迎先开 Issue/PR 讨论。

## 许可证

项目使用 GPL-3.0。提交贡献即表示同意以相同许可证发布；引入第三方代码或素材前请确认许可证兼容并更新 `THIRD_PARTY_NOTICES.md`。

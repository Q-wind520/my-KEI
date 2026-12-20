# my-KEI

> 在 Minecraft 里召唤属于你的「替身」式 AI agent：输入 `/kei` 呼出，读取世界、状态与设置，回答问题、替你动手，甚至自己写脚本执行。

**状态：设计阶段（v0.0.0）** —— 本仓库目前只有设计与规划文档，尚未开始实现。下一次实现会话请从 [`docs/HANDOFF.md`](docs/HANDOFF.md) 开始。

## 这是什么

`my-KEI` 是一个 Minecraft Java 版模组项目，目标是做一个真正能“看到、查到、做到”的游戏内 agent，而不是只会聊天的悬浮窗。

玩家在游戏内输入 **`/kei`** 打开一个玩家侧 UI，直接提问或下达任务。agent 可以按需调用工具读取游戏里的真实数据、执行玩家动作、修改设置，并在需要时编写和执行脚本；它不会看到自己的 UI，也不会把 `/kei` 窗口内容当成游戏状态。

### 规划中的核心能力

- **全知检索（按需查询，不一次性塞满上下文）**
  - 玩家 / 世界 / 背包 / 附近方块与实体 / 当前打开的 GUI
  - FTB Quests 任务文本与进度
  - 物品、配方、标签、模组列表、日志、配置
  - 截图（自动排除 `/kei` 自身 UI）
- **替玩家行动（Takeover）**
  - 视角、移动、交互、攻击、选择快捷栏、挖掘、放置、合成、容器、聊天等
  - 接管模式显示明显状态；玩家一动键鼠或按 `Esc` 立即交还控制
- **设置与配置**
  - 读取/修改游戏选项与模组配置；写前备份、diff、确认、可回滚
- **脚本执行**
  - agent 可以编写、保存、运行、停止沙箱化 JavaScript 脚本
  - 脚本只能调用白名单工具 API，没有 Java / 文件 / 网络权限
- **真正的 agent 运行时**
  - 模组内置 OpenAI 兼容的 tool-calling 循环，默认接入 DeepSeek，也支持 Ollama 等本地/自定义端点
- **权限与安全**
  - `observe` / `play` / `operator` 三级权限；危险操作确认；审计日志；紧急停止
- **可扩展**
  - 统一 Tool 注册表按 MCP-ready 设计，后续可暴露本地 MCP/HTTP 给外部 agent

## 为什么做

现有方案各自只覆盖了一部分：

- **AURA** 能扫描整合包并用关键词查物品/配方/任务，但不能行动、不能改设置，泛问时上下文很薄；
- **mcAI** 有截图识屏和本地查配方，但只是聊天覆盖层，不是 agent；
- **Allay Guide / MineSystem** 能读一部分游戏数据，但仍不是“全知 + 可执行 + 可改设置”的完整宿主；
- **Synapse / mc-blockpilot / PackMind / MCPMCP** 证明了本地桥接、权限分级、状态/GUI 读写的可行性，但大多依赖外部 agent 或只做单一层。

`my-KEI` 想把这些能力统一进一个模组：**游戏内 `/kei` UI + 内置 agent + 统一工具层 + 脚本沙箱 + 权限/回滚**，并保留未来接入外部 agent 的口子。

## 名字与致敬

`my-KEI` / `/kei` 的名字灵感来自《Blue Archive》的 **Kei**，以及“钥匙 / 系统权限 / 接管”的意象。

本项目是非官方同人项目，与 Nexon / Blue Archive 官方无关，不使用其官方美术、音频或文本素材；公开分发时请保持这一点。

## 目标平台

- Minecraft **1.20.1**
- **Forge 47.x**，Java 17
- 首个适配整合包：**Monifactory**（1.20.1 Forge 47.4.28）
- 单人优先；多人服务端 companion 与本地 MCP 出口在后续阶段

## 文档导航

| 文档 | 内容 |
| --- | --- |
| [`docs/DESIGN.md`](docs/DESIGN.md) | 完整设计文档：目标、非目标、架构、工具层、权限、脚本沙箱、设置修改、风险 |
| [`docs/ROADMAP.md`](docs/ROADMAP.md) | 分阶段路线图与每阶段验收标准 |
| [`docs/PRIOR_ART.md`](docs/PRIOR_ART.md) | 现有同类模组/项目的调研与借鉴点 |
| [`docs/HANDOFF.md`](docs/HANDOFF.md) | 给下一次实现会话的交接：已定决策、待确认问题、环境信息、起步步骤 |

## 项目结构（规划）

```text
my-KEI/
├── README.md
├── docs/
│   ├── DESIGN.md
│   ├── ROADMAP.md
│   ├── PRIOR_ART.md
│   └── HANDOFF.md
├── build.gradle / gradle.properties / settings.gradle   # 实现阶段添加
├── src/main/java/...                                    # 实现阶段添加
└── src/main/resources/                                  # 实现阶段添加
```

## License

待定（TBD）。在公开仓库或发布构建前，请先由作者选择许可证。

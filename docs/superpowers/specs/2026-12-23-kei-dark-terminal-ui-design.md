# KEI OS 暗色终端控件统一与不透明度设计

- 日期：2026-12-23
- 类型：中等规模 UI 改造（主题 token + 自绘控件层 + 不透明度设置）
- 状态：待确认
- 已选方向：**A. 暗色终端精修**（延续深梅子底 + 粉色强调色，硬边平面、1px 边框、扁平按钮与清晰状态层级）

## 1. 背景与目标

当前 KEI OS 的视觉语言存在三套并存的样式：

1. `KeiScreen` / `KeiSettingsScreen` 的大部分面板是自绘的深梅子扁平终端。
2. 按钮和输入框仍是原版 `Button` / `EditBox`（石质像素浮雕）；设置页还用 `●` / `○` 字符充当单选标记。
3. 确认覆盖层 `KeiConfirmationOverlay` 又已经自绘了扁平按钮，和主界面按钮不一致。

同时颜色常量在 `KeiScreen`、`KeiSettingsScreen`、`KeiConfirmationOverlay`、`KeiActionHud` 中各自硬编码，主题色只影响强调色；界面没有任何不透明度配置。

目标：

- 建立统一的 `KeiTheme` 颜色/透明度 token，取代各屏幕硬编码颜色。
- 在现有 `GuiGraphics` 自绘体系上补一层轻量控件层，替换主界面和设置页中的原版 `Button` / `EditBox`，统一按钮、输入框、选项卡、开关、滑条的视觉与状态。
- 增加 `uiOpacity` 设置，让玩家调整 KEI OS 界面不透明度。
- 收敛信息色与文字层级：标签降为次要色，数值默认正文色，语义色只表示状态。
- 保持所有现有功能、快捷键、确认策略、输入法/选区/光标行为、`KeiScreen`/`KeiSettingsScreen` 的 `own_ui` 检测逻辑不变。

非目标：

- 不引入第三方 UI 框架或运行时 SVG 库。
- 不做圆角玻璃、九宫格贴图、shader 或像素原生风格。
- 不改变聊天/会话/工具/权限/动作核心逻辑；不改 `README.md` 与其他用户维护文案。
- 不改动已完成的图标资源。

## 2. 视觉语言（方向 A）

- 形状：直角矩形，1px 边框；不使用圆角与阴影。唯一保留的柔光元素是顶栏光环图标。
- 材质：扁平填充；面板深梅子，卡片略亮/略暗分层；不使用原版按钮纹理。
- 层级：`accent` 只用于主操作、当前选中、焦点与关键状态条；默认文字用正文色，说明性文字用次要色。
- 字体：沿用现有 `KeiAppearance` 字体与字号缩放（默认/Droid Sans Fallback，85–130%）。控件高度统一 20px（覆盖层受布局限制保持 18px，但复用同一渲染器）。
- 状态（所有可交互控件统一）：
  - **hover**：填充提亮一档或边框转为 accent。
  - **active/pressed**：填充在 hover 基础上压暗一档。
  - **selected**：accent 边框/底部 2px 指示条 + 低饱和 accent 混合底色。
  - **disabled**：保留边框，文字降为 dim 色，不响应 hover。
  - **focused**：边框使用 accentBright（文本框聚焦时同样使用 accent 边框）。

## 3. 颜色与透明度 token（`client/KeiTheme.java`）

### 3.1 基础色板

| Token | 值 / 来源 | 用途 |
| --- | --- | --- |
| `bg` | `#100D12`，alpha `0xF2` | KEI OS 全屏背景（保留现有 95% 底色） |
| `panel` | `#140E13` | 左右侧栏/设置页底色 |
| `card` | `#1B1318` | 卡片、输入框底、确认面板 |
| `surface` | `#2D1A20` | 次按钮/默认控件底 |
| `surfaceHover` | `#3E2831` | 次按钮/行悬停底 |
| `surfaceActive` | `#25151B` | 按下态底 |
| `headerTop` / `headerBottom` | `#2E1D25` / `#1C1318` | 顶栏渐变 |
| `border` | `#4A2E38` | 默认 1px 边框 |
| `text` | `#F8ECEE` | 正文 |
| `textMuted` | `#C9AEAF` | 次要文字、标签 |
| `textDim` | `#A58A90` | 占位、禁用文字 |
| `assistantText` | `#FFE4E2` | 助手消息正文/前缀（保留现有暖白色） |
| `toolText` | `#CCAEAF` | 工具消息 |
| `accent` | `KeiConfig.themeColor()`，默认 `#FDA1A0` | 强调色 |
| `accentBright` | `mix(accent, #FFFFFF, 0.28)` | hover/焦点/标题高亮 |
| `accentSoft` | `mix(accent, #FFFFFF, 0.62)` | 用户消息前缀等软强调 |
| `selectedBg` | `mix(accent, #1B1318, 0.22)` | 选中行/选中选项底 |
| `success` | `#9FE3B0` | 成功/健康状态 |
| `warning` | `#F5CE86` | 警告/中等状态 |
| `danger` | `#FF8C8C` | 错误/危险/operator 警告 |
| `info` | `#9ADCF0` | 信息/辅助状态 |

- `onAccent` 根据 accent 感知亮度自动选择：亮色 accent 用深色文字 `#1B1318`，深色 accent 用 `#F8ECEE`，保证主按钮对比度。
- 删除原 `INFO_BLUE` / `INFO_LAVENDER` / `INFO_ORANGE` / `INFO_PURPLE` 等额外信息色。右栏卡片标题保留 accent，字段标签改 `textMuted`，数值默认 `text`；仅生命/饥饿/FPS/TPS/CPU/内存等状态使用 `success/warning/danger/info`。
- `KeiAppearance.accent()/brightAccent()/softAccent()/selectedBg()` 保留为 `KeiTheme` 的委托，减少调用点破坏。

### 3.2 不透明度

- 新增配置 `uiOpacity`：整数 `40–100`，默认 `100`，步进 `5`。
- 语义：只缩放**表面填充色**（`bg`、`panel`、`card`、`surface`、`surfaceHover`、`surfaceActive`、`headerTop`、`headerBottom`、输入框底、确认面板、HUD 底）的 alpha；文字、边框、accent、语义状态色保持完全不透明，保证可读性。
- `bg` 原本 alpha 为 `0xF2`，所以默认 `100` 时与现状一致；降低时在现有 alpha 基础上按百分比缩放（例如 70% 时侧栏 alpha ≈ 179，主背景 alpha ≈ 169）。
- 覆盖层全屏遮罩（`0x99000000`）是模态聚焦遮罩，不随 `uiOpacity` 改变；确认面板底仍随 token 缩放。
- `KeiConfig` 增加 `DEFAULT_UI_OPACITY = 100`、`uiOpacity()`（读取并 clamp）、`updateUiOpacity(int)`（clamp 后写入并 `save()`）；Forge 配置注释说明范围与语义。

## 4. 控件层

新文件均位于 `src/main/java/top/qwind/mykei/client/`。

### 4.1 `KeiButton`

- 继承 `net.minecraft.client.gui.components.Button`，保留原版输入、焦点、朗读与点击行为；重写 `renderWidget` 完全自绘，不绘制原版纹理。
- 变体枚举 `Variant`：
  - `PRIMARY`：accent 实心填充 + `onAccent` 文字 + accentBright 边框；hover 用 accentBright 填充；按下压暗；用于发送、允许一次、保存等主操作。
  - `SECONDARY`：`surface` 填充 + `border` + 正文文字；hover 用 `surfaceHover` + accent 边框；用于设置、新对话、停止、允许本会话、应用、返回等。
  - `DANGER`：`surface` 填充 + `danger` 边框/文字；hover 用带 danger 色调的深底 + danger 边框；用于删除对话等破坏性操作。
  - `GHOST`：无填充/无边框，`textMuted` 文字；hover 出现 `surfaceHover` 底与正文文字；用于拒绝等低权重点击项。
  - `TAB`：无边框；未选中 `textMuted`，选中 `selectedBg` 底 + accentBright 文字 + 底部 2px accent 指示条；hover 显示 `surface` 底。用于设置页顶部标签页。
  - `OPTION`：分段选项样式；未选中 `card` 底 + border + `textMuted`；选中 `selectedBg` 底 + accent 边框 + accentBright 文字；hover 提亮。用于筛选器/字体/字号/权限档位等单选组。
- 提供 `setSelected(boolean)` / `isSelected()`；标签文本不再使用 `●` / `○` 前缀。
- 共用绘制入口（静态绘制方法）接收矩形、文字、变体、选中/悬停/按下/禁用/焦点状态，供 `KeiButton` 与 `KeiConfirmationOverlay` 复用，确保覆盖层按钮和主界面按钮一致。
- 按下反馈：记录鼠标按下状态，按下时填充压暗；不改变布局尺寸。
- 文本居中，超宽时截断加 `...`；文字绘制沿用 `KeiAppearance` 字体与字号缩放。

### 4.2 `KeiTextField`

- 继承 `EditBox`，构造签名与 `EditBox` 相同。
- 构造后设置 `setBordered(false)`、`setTextColor(0xF8ECEE)`，保留原版输入法、选区、复制粘贴、光标闪烁、提示文本、formatter 行为。
- 重写 `renderWidget`：先绘制 `card` 色背景 + 1px `border`（聚焦或悬停时用 `accent`），再调用 `super.renderWidget` 绘制文本/光标/选区。
- 高度统一 20px；`KeiScreen` 输入框与设置页所有 `EditBox` 全部替换为 `KeiTextField`。

### 4.3 `KeiSwitch`

- 继承 `AbstractWidget`，尺寸约 `32×16`，用于“写操作需要确认”开关。
- 方形终端风格：轨道为 `surface` / 开启态为 accent 混合底 + 1px 边框，滑块为 12×12 方块（开启时亮色/深色对比，关闭时 muted）；hover 边框转 accent。
- 点击切换并通过回调传入新值；标签与说明仍由设置页绘制。

### 4.4 `KeiSlider`

- 继承 `AbstractWidget`，用于不透明度滑条（可复用于后续滑块）。
- 参数：min、max、step、当前值、`IntConsumer onChange`；绘制 4px 轨道、accent 已完成段、8×16 滑动手柄；hover/拖动时手柄边框 accentBright。
- 支持点击定位和拖动；按 step 吸附；只在值变化时回调。
- 额外提供纯函数用于像素坐标到步进值的映射，便于单测（不依赖 Minecraft 客户端初始化）。

## 5. 各界面改造

### 5.1 `KeiScreen`

- 所有硬编码颜色改为 `KeiTheme` token；保留现有布局坐标、文本、图标与交互逻辑。
- 控件替换：
  - 输入框 → `KeiTextField`（20px 高，仍位于 `chatX + 6, inputY`，宽度 `chatW - 96`）。
  - 发送 → `KeiButton` PRIMARY；停止 → SECONDARY；设置/新对话 → SECONDARY；删除对话 → DANGER。
  - 确认卡片按钮：仅本次允许 → PRIMARY；本会话允许 → SECONDARY；拒绝 → GHOST。高度 20px，确认卡尺寸与按钮位置保持兼容。
- 悬停反馈：
  - 左侧会话行增加 hover 底（`selected` 行保持 accent 混合底 + 左侧 2px accent 条）。
  - 右侧卡片标题可点击区域在 hover 时显示 `surfaceHover` 底或标题提亮；折叠箭头保持现有字符 `▾`/`▸`。
  - 保留滚动条与 scissor 逻辑不变。
- 右栏文字层级：字段标签改 `textMuted`，值默认正文色；仅状态类数值使用语义色；KV 进度条保留语义色。三张卡片标题仍用 accent。
- 确认卡片的边框与文字改用 token；operator 警告用 danger。
- 聊天区保持现有整行着色语义：用户消息用 `accentSoft`，助手消息用 `assistantText`（`#FFE4E2`），工具消息用 `toolText`，空状态提示用 `textMuted`；仅替换为 token，不改变消息体颜色结构。Markdown 渲染颜色暂保持 `MarkdownRenderer` 现有逻辑。

### 5.2 `KeiSettingsScreen`

- 所有颜色改用 `KeiTheme` token；移除本地重复颜色常量。
- 顶部 4 个标签页 → `KeiButton` TAB 变体 + `setSelected`；文案不再带 `●/○`。
- API 页：
  - Provider 选择 → 两个 OPTION 按钮（DeepSeek / OpenAI），去 `●/○`。
  - 密钥/URL/模型输入框 → `KeiTextField`；Show/Hide → SECONDARY；保存 → PRIMARY。
- 主题与字体页（紧凑两列重排，容纳不透明度设置）：
  - 主题颜色：标题 + 色块行（保留 8 个色块；选中白框、hover accent 边框）。
  - 自定义颜色与不透明度同一行：左侧自定义 hex 输入 + 应用按钮；右侧“界面不透明度”滑条 + 百分比值。滑条变化时即时调用 `KeiConfig.updateUiOpacity`，界面即时生效。
  - 字体选择 → 两个 OPTION 按钮（默认 / Droid Sans Fallback），去 `●/○`；预览文本保留。
  - 字体尺寸 → 四个 OPTION 按钮（85/100/115/130%），去 `●/○`。
  - 底部字体说明保留；布局需避免与底部返回按钮、状态文字重叠（按现有高度自适应/保持合理间距）。
- 权限页：
  - 三档权限 → 三个 OPTION 按钮（observe/play/operator），去 `●/○`；右侧说明保持不变。
  - “写操作需要确认”改为标签 + `KeiSwitch` 控件；切换后立即保存并显示状态。
- 关于页：Ko-fi / GitHub 按钮 → SECONDARY；返回按钮 → SECONDARY。
- 状态提示成功用 `success`，失败用 `danger`。
- 新增 i18n（`zh_cn.json` 与 `en_us.json` 同步）：
  - `kei.settings.opacity.title` = `界面不透明度` / `UI Opacity`
  - `kei.settings.permissions.confirm_label` = `写操作需要确认` / `Confirm write actions`
  - 需要时新增开启/关闭状态文本（如 `kei.settings.toggle.on/off`）；原有 `confirm_on/off` 可保留但不再用于按钮标签。

### 5.3 `KeiConfirmationOverlay` / `KeiActionHud`

- `KeiConfirmationOverlay`：颜色改用 token；`drawButton` 移除本地样式，改为调用 `KeiButton` 共享绘制入口；允许一次 = PRIMARY，本会话允许 = SECONDARY，拒绝 = GHOST；悬停状态一致。布局尺寸（`ConfirmationOverlayLayout`）不变，保持现有小屏适配与测试。
- `KeiActionHud`：背景/边框/文字改用 token，保留顶部 HUD 的 alpha 语义。

## 6. 文件清单

新增：

- `src/main/java/top/qwind/mykei/client/KeiTheme.java`
- `src/main/java/top/qwind/mykei/client/KeiButton.java`
- `src/main/java/top/qwind/mykei/client/KeiTextField.java`
- `src/main/java/top/qwind/mykei/client/KeiSwitch.java`
- `src/main/java/top/qwind/mykei/client/KeiSlider.java`
- 测试：`src/test/java/top/qwind/mykei/client/KeiThemeTest.java`（alpha 缩放/clamp、onAccent 亮度选择等纯逻辑）；视需要为滑条步进映射补纯函数测试。

修改：

- `src/main/java/top/qwind/mykei/client/KeiAppearance.java`（颜色委托到 `KeiTheme`）
- `src/main/java/top/qwind/mykei/client/KeiScreen.java`
- `src/main/java/top/qwind/mykei/client/KeiSettingsScreen.java`
- `src/main/java/top/qwind/mykei/client/KeiConfirmationOverlay.java`
- `src/main/java/top/qwind/mykei/client/KeiActionHud.java`
- `src/main/java/top/qwind/mykei/config/KeiConfig.java`
- `src/main/resources/assets/mykei/lang/zh_cn.json`
- `src/main/resources/assets/mykei/lang/en_us.json`

## 7. 验证

- 单元测试：现有 210 个测试全部通过；新增纯逻辑测试覆盖：
  - opacity 映射：`40/70/100` 对表面色 alpha 的缩放、clamp 到 `40–100`、原色不可变；
  - `onAccent`：亮色/深色 accent 分别选深色/亮色文字；
  - 滑条坐标→步进值映射（边界、步进、clamp）。
- 构建：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test build` 成功；jar 内语言文件包含新 key。
- 实机验证（部署到 `my-KEI-Test` 后）：
  - 主界面：控件全部为深色终端风格；hover/按下/禁用态正常；发送/停止/设置/新对话/删除与确认按钮可点击；输入框文字、光标、选区、Enter 发送正常。
  - 设置页：四个标签切换正常；API 页输入/保存/show-hide 正常；主题页色块、自定义颜色、字体、字号、不透明度滑条正常，调整不透明度时主界面与设置页表面即时变化且文字保持不透明；权限页切换与开关正常；关于页链接与返回正常；中英文文案无缺 key。
  - 覆盖层：箱子等界面上的确认覆盖层按钮样式、悬停、点击、Esc 拒绝正常。
  - 字号 115%/130% 下按钮文字不溢出、布局不明显重叠。
  - 现有 210 个测试与所有工具行为不受影响。

## 8. 已知边界

- 不透明度只作用于表面填充，文字/边框/accent/状态色保持不透明；极端亮场景下低不透明度仍以可读性优先。
- `KeiTextField` 复用 `EditBox` 文本布局与光标，字号缩放主要作用于自绘文本/按钮标签；输入框高度固定 20px 以保持输入与光标定位逻辑简单可靠。
- 覆盖层按钮高度仍由 `ConfirmationOverlayLayout` 决定（最大 18px），复用同一渲染器但采用紧凑内边距。
- 不引入动画框架；交互反馈以即时状态切换（无补间动画）为主，避免增加每帧状态管理复杂度。

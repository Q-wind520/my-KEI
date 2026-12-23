# KEI OS 暗色终端控件统一 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 用统一 token 与自绘控件层替换 KEI OS 中的原版按钮/输入框，收敛颜色层级并加入不透明度设置。

**Architecture:** 新增 `KeiTheme` 统一颜色与透明度 token；新增 `KeiButton`/`KeiTextField`/`KeiSwitch`/`KeiSlider` 自绘控件（`KeiSliderMath` 提供可单测的纯计算）；`KeiScreen`、`KeiSettingsScreen`、`KeiConfirmationOverlay`、`KeiActionHud` 改用主题与控件；`KeiConfig` 增加 `uiOpacity`。

**Tech Stack:** Forge 1.20.1 / Java 17 / `GuiGraphics` / 原版 `Button`、`EditBox`、`AbstractWidget` 继承。

**Spec:** [`docs/superpowers/specs/2026-12-23-kei-dark-terminal-ui-design.md`](../specs/2026-12-23-kei-dark-terminal-ui-design.md)

## Global Constraints

- 方向 A「暗色终端精修」：直角、1px 边框、扁平填充、accent 只用于主操作/选中/焦点/关键状态；唯一柔光元素是顶栏光环图标。
- 不引入第三方 UI 框架/运行时 SVG 库，不新增依赖。
- 不改变聊天/会话/工具/权限/动作核心逻辑，不改 `own_ui` 检测；保留所有现有文案与行为。
- `uiOpacity` 范围 `40–100`，默认 `100`，只缩放表面填充 alpha；文字/边框/accent/语义色保持不透明。
- 覆盖层按钮由 `ConfirmationOverlayLayout` 决定尺寸（最大 18px），布局类与既有测试不变。
- 构建/测试：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test build`。

## Review Focus

- 自定义 accent（亮色/深色）下主按钮文字对比度：`onAccentFor` 必须按亮度选深/浅文字，由 `KeiThemeTest` 覆盖。
- `uiOpacity` 极端值（低于 40、高于 100、40/100）只改变 alpha 不改变 RGB；由 `KeiThemeTest` + `KeiSliderMathTest` 覆盖。
- 滑条拖动边界、步进吸附与非法参数；由 `KeiSliderMathTest` 覆盖。
- 窄屏/覆盖层小按钮文字截断与不溢出：覆盖层渲染复用 `KeiButton` 渲染器，实机/构建后人工检查。
- `EditBox` 改 `setBordered(false)` 后输入、光标、选区、提示文本仍正常：实机人工验证。

---

### Task 1: 主题 token、配置与纯逻辑测试

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/KeiTheme.java`
- Modify: `src/main/java/top/qwind/mykei/config/KeiConfig.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiAppearance.java`
- Test: `src/test/java/top/qwind/mykei/client/KeiThemeTest.java`

**Interfaces:**
- Produces:
  - `KeiTheme.clampOpacity(int) -> int`
  - `KeiTheme.applyOpacity(int color, int opacity) -> int`
  - `KeiTheme.onAccentFor(int accent) -> int`
  - `KeiTheme` token accessors: `bg()`, `panel()`, `card()`, `surface()`, `surfaceHover()`, `surfaceActive()`, `headerTop()`, `headerBottom()`, `border()`, `text()`, `textMuted()`, `textDim()`, `assistantText()`, `toolText()`, `accent()`, `accentBright()`, `accentSoft()`, `selectedBg()`, `onAccent()`, `success()`, `warning()`, `danger()`, `info()`, `hudBg()`, `overlayScrim()`, `withUiOpacity(int color)`
  - `KeiConfig.uiOpacity() -> int`, `KeiConfig.updateUiOpacity(int)`；`DEFAULT_UI_OPACITY = 100`
- 约束：token 访问器读取 `KeiConfig` 失败时回退默认值（同现有 `KeiAppearance` 风格）。

- [ ] **Step 1: 写失败测试**

在 `KeiThemeTest` 写：
- `applyOpacity(0xFF140E13, 70) == 0xB3140E13`，`applyOpacity(0xF2100D12, 50) == 0x79100D12`，`applyOpacity(0xFF140E13, 100) == 0xFF140E13`。
- clamp：`clampOpacity(1) == 40`、`clampOpacity(200) == 100`；`applyOpacity(0xFF140E13, 10) == 0x66140E13`。
- `onAccentFor(0xFFFDA1A0) == 0xFF1B1318`、`onAccentFor(0xFF8FB8FF) == 0xFF1B1318`、`onAccentFor(0xFF1B2A5E) == 0xFFF8ECEE`。

- [ ] **Step 2: 运行测试确认失败**

Run: `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.client.KeiThemeTest'`
Expected: FAIL（`KeiTheme` 不存在/编译失败）。

- [ ] **Step 3: 实现 `KeiTheme` 与配置**

- `KeiConfig` 增加 `DEFAULT_UI_OPACITY = 100`、`UI_OPACITY` IntValue `defineInRange("uiOpacity", 100, 40, 100)`、`uiOpacity()`（clamp 40–100，读取失败回退 100）、`updateUiOpacity(int)`（clamp 后 set + save）。
- `KeiTheme` 按设计文档 3.1 定义色板与 `withUiOpacity`/`applyOpacity`（alpha 四舍五入缩放、RGB 不变）；`accent()` 安全读取 `KeiConfig.themeColor()`；`onAccentFor` 按感知亮度阈值选择 `0xFF1B1318` / `0xFFF8ECEE`。
- `KeiAppearance.accent()/brightAccent()/softAccent()/selectedBg()` 委托给 `KeiTheme`。

- [ ] **Step 4: 运行测试确认通过**

Run: `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.client.KeiThemeTest'`
Expected: PASS。

- [ ] **Step 5: 提交**

```bash
git add src/main/java/top/qwind/mykei/client/KeiTheme.java src/main/java/top/qwind/mykei/config/KeiConfig.java src/main/java/top/qwind/mykei/client/KeiAppearance.java src/test/java/top/qwind/mykei/client/KeiThemeTest.java
git commit -m "feat: add KEI UI theme tokens and opacity config"
```

---

### Task 2: 自绘控件层

**Files:**
- Create: `src/main/java/top/qwind/mykei/client/KeiButton.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiTextField.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiSwitch.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiSlider.java`
- Create: `src/main/java/top/qwind/mykei/client/KeiSliderMath.java`
- Test: `src/test/java/top/qwind/mykei/client/KeiSliderMathTest.java`

**Interfaces:**
- Consumes: Task 1 的 `KeiTheme`。
- Produces:
  - `KeiButton.Variant { PRIMARY, SECONDARY, DANGER, GHOST, TAB, OPTION }`
  - `KeiButton(int x, int y, int w, int h, Component label, Button.OnPress onPress, Variant variant)`、`setSelected(boolean)`、`isSelected()`、静态 `draw(GuiGraphics, Font, int x, int y, int w, int h, Component label, Variant variant, boolean selected, boolean hovered, boolean pressed, boolean enabled, boolean focused)`
  - `KeiTextField(Font, int x, int y, int w, int h, Component message)`（继承 `EditBox`）
  - `KeiSwitch(int x, int y, int w, int h, boolean initial, Consumer<Boolean> onChange)`（继承 `AbstractWidget`，`setValue(boolean)`/`value()`）
  - `KeiSlider(int x, int y, int w, int h, int min, int max, int step, int initial, IntConsumer onChange)`（继承 `AbstractWidget`）
  - `KeiSliderMath.snap(double mouseX, double trackX, double trackWidth, int min, int max, int step) -> int`

- [ ] **Step 1: 写失败测试**

`KeiSliderMathTest`：`snap(-100, 10, 80, 40, 100, 5) == 40`、`snap(1000, 10, 80, 40, 100, 5) == 100`、`snap(50, 10, 80, 40, 100, 5) == 70`、`snap(71.6, 10, 80, 40, 100, 5) == 85`；非法 trackWidth<=0 返回 `min`。

- [ ] **Step 2: 运行测试确认失败**

Run: `... ./gradlew --no-daemon test --tests 'top.qwind.mykei.client.KeiSliderMathTest'`
Expected: FAIL（类不存在）。

- [ ] **Step 3: 实现控件**

按设计文档第 4 节实现：
- `KeiSliderMath.snap`：ratio clamp 0..1，`round((raw-min)/step)` 后 `clamp(min, max)`；`max<=min`/`step<=0` 防御。
- `KeiButton`：继承 `Button`，重写 `renderWidget` 调共享 `draw`；text 居中/截断/`KeiAppearance` 字体；状态颜色按设计 token；按下态在 `mouseClicked`/`mouseReleased` 维护。
- `KeiTextField`：继承 `EditBox`，`setBordered(false)`、`setTextColor(KeiTheme.text())`，重写 `renderWidget` 画 `card` 底 + 1px `border`（聚焦/悬停 accent）后调 `super.renderWidget`。
- `KeiSwitch`：32×16 方角轨道 + 12×12 滑块，开=accent 轨道/深色滑块，关=`surface` 轨道/muted 滑块；重写 `onClick` 切换并回调。
- `KeiSlider`：绘制 4px 轨道、accent 已完成段、8×16 滑块；`onClick`/`onDrag`/`mouseReleased` 支持点击与拖动；值变化时回调 `onChange`；使用 `KeiSliderMath.snap`。

- [ ] **Step 4: 运行测试与编译**

Run: `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test --tests 'top.qwind.mykei.client.KeiSliderMathTest'`
Expected: PASS；`compileJava` 成功。

- [ ] **Step 5: 提交**

```bash
git add src/main/java/top/qwind/mykei/client/KeiButton.java src/main/java/top/qwind/mykei/client/KeiTextField.java src/main/java/top/qwind/mykei/client/KeiSwitch.java src/main/java/top/qwind/mykei/client/KeiSlider.java src/main/java/top/qwind/mykei/client/KeiSliderMath.java src/test/java/top/qwind/mykei/client/KeiSliderMathTest.java
git commit -m "feat: add KEI custom terminal widgets"
```

---

### Task 3: 主界面 `KeiScreen` 改造

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`

**Interfaces:**
- Consumes: Task 1 `KeiTheme`、Task 2 `KeiButton`/`KeiTextField`。
- Produces: 主界面全部控件改用自绘控件，颜色统一 token，保留现有布局与交互。

- [ ] **Step 1: 替换颜色与控件**

- 删除本地 `COLOR_*`/`INFO_*` 常量，改用 `KeiTheme`。
- `input` → `new KeiTextField(...)` 20px；按钮全部 `KeiButton`：
  - 发送 PRIMARY、停止 SECONDARY、设置/新对话 SECONDARY、删除对话 DANGER
  - 确认卡：仅本次允许 PRIMARY、本会话允许 SECONDARY、拒绝 GHOST（高 20px）
- 会话行/右栏卡片标题加 hover 底；`renderSidebar`/`renderRightSidebar` 传入 `mouseX/mouseY`。
- 右栏标签改 `textMuted`、数值默认 `text`，只保留状态语义色（success/warning/danger/info）；聊天区用户/助手/工具/空状态分别用 `accentSoft`/`assistantText`/`toolText`/`textMuted`；确认卡片与 operator 警告用 token。

- [ ] **Step 2: 编译并跑全部测试**

Run: `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`
Expected: 全绿（210 + 新增）。

- [ ] **Step 3: 提交**

```bash
git add src/main/java/top/qwind/mykei/client/KeiScreen.java
git commit -m "refactor: apply dark terminal theme and widgets to KEI OS main screen"
```

---

### Task 4: 设置页 `KeiSettingsScreen` 改造与文案

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiSettingsScreen.java`
- Modify: `src/main/resources/assets/mykei/lang/zh_cn.json`
- Modify: `src/main/resources/assets/mykei/lang/en_us.json`

**Interfaces:**
- Consumes: Task 1 `KeiTheme`/`KeiConfig.uiOpacity`、Task 2 全部控件。
- Produces: 设置页统一控件；主题与字体页含不透明度滑条；权限页含开关。

- [ ] **Step 1: 重写设置页布局与控件**

- 颜色全部使用 `KeiTheme`；移除本地颜色常量。
- 顶栏 4 个标签 → `KeiButton` TAB + `setSelected`，标签文案不带 `●/○`；返回 SECONDARY。
- API 页：Provider 两个 OPTION；输入框全部 `KeiTextField` 20px；Show/Hide SECONDARY；保存 PRIMARY。
- 主题与字体页：
  - 色块行保持 22×22，选中白框、hover accent 边框。
  - 自定义颜色（标签 y=100，输入/应用 y=114 h20）与不透明度（右列标签 y=100，滑条 y=114 h20 + 百分比）同一行；滑条 `KeiSlider(40,100,5, safeUiOpacity(), applyOpacity)` 即时 `KeiConfig.updateUiOpacity`。
  - 字体选择 OPTION；预览 y=184；字号 OPTION y=218 h20；说明 y=244。
- 权限页：三档 OPTION；说明/警告保留；“写操作需要确认”画标签 + `KeiSwitch`（y≈196）+ 开启/关闭文本，切换调 `KeiConfig.updateConfirmWrites`。
- 关于页按钮 SECONDARY；状态成功/失败用 success/danger。

- [ ] **Step 2: 添加 i18n（中英同步）**

- `kei.settings.opacity.title` = `界面不透明度` / `UI Opacity`
- `kei.settings.opacity.value` = `%s%%` / `%s%%`
- `kei.settings.permissions.confirm_label` = `写操作需要确认` / `Confirm write actions`
- `kei.settings.toggle.on` = `开启` / `On`
- `kei.settings.toggle.off` = `关闭` / `Off`

- [ ] **Step 3: 校验 JSON 与编译测试**

Run: `python3 -m json.tool src/main/resources/assets/mykei/lang/zh_cn.json >/dev/null && python3 -m json.tool src/main/resources/assets/mykei/lang/en_us.json >/dev/null && JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test`
Expected: JSON 合法、测试全绿。

- [ ] **Step 4: 提交**

```bash
git add src/main/java/top/qwind/mykei/client/KeiSettingsScreen.java src/main/resources/assets/mykei/lang/zh_cn.json src/main/resources/assets/mykei/lang/en_us.json
git commit -m "refactor: apply dark terminal widgets and opacity setting to settings screen"
```

---

### Task 5: 覆盖层、HUD、文档与最终验证

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiConfirmationOverlay.java`
- Modify: `src/main/java/top/qwind/mykei/client/KeiActionHud.java`
- Modify: `docs/DESIGN.md`（补充 `uiOpacity` 与自绘控件层说明）
- Modify: `README.md` 不改；如需只更新 `docs/HANDOFF.md` 配置默认值/测试数

**Interfaces:**
- Consumes: Task 1-4 全部成果。
- Produces: 覆盖层按钮与主界面统一；HUD 使用 token；最终可部署构建。

- [ ] **Step 1: 覆盖层与 HUD 改造**

- `KeiConfirmationOverlay`：颜色改用 `KeiTheme`（遮罩 `overlayScrim()`、面板 `card()`、文字/警告/标题 token）；移除本地 `drawButton` 样式，改为调用 `KeiButton.draw(...)`：允许一次 PRIMARY、本会话 SECONDARY、拒绝 GHOST；hover 传参一致；`ConfirmationOverlayLayout` 不变。
- `KeiActionHud`：背景 `KeiTheme.hudBg()`、边框 `KeiTheme.accent()`、文字 `KeiTheme.text()`。

- [ ] **Step 2: 更新现行文档**

- `docs/DESIGN.md`：配置列表补 `uiOpacity`；设置页说明补不透明度滑条与开关/控件层/统一 token；测试数更新。
- `docs/HANDOFF.md`：如提到测试数/配置默认值，同步更新。

- [ ] **Step 3: 全量测试、构建、jar 检查**

Run: `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test build`
Expected: BUILD SUCCESSFUL；统计测试数（210 + 新增）、0 failures/errors；`jar tf` 含新 lang 内容与 class 文件。

- [ ] **Step 4: 部署测试实例**

复制 `build/libs/mykei-1.0.0.jar` → `/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar`，等待用户在游戏中检查主界面/设置页/滑条/覆盖层。

- [ ] **Step 5: 提交**

```bash
git add src/main/java/top/qwind/mykei/client/KeiConfirmationOverlay.java src/main/java/top/qwind/mykei/client/KeiActionHud.java docs/DESIGN.md docs/HANDOFF.md
git commit -m "refactor: unify confirmation overlay and HUD with terminal theme"
```

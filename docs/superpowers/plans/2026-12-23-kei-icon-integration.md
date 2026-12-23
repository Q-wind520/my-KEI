# KEI 光环图标接入 Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** 以原创 SVG 光环图标同时作为 Forge 模组图标、README 顶部图标和 KEI OS 顶栏左上角图标。

**Architecture:** `docs/img/kei-halo.svg` 为唯一矢量源；由此导出透明 PNG：256×256 的 `src/main/resources/kei_icon.png`（Forge `logoFile`）与 `docs/img/kei-halo.png`（README），以及 20×20 的 `assets/mykei/textures/gui/kei_halo.png`（`KeiScreen` 顶栏绘制）。不引入任何新依赖或运行时 SVG 库。

**Tech Stack:** Forge 1.20.1 / Java 17 / `GuiGraphics.blit`；SVG 用无头 Chromium 栅格化导出 PNG。

**Spec:** [`docs/superpowers/specs/2026-12-23-kei-icon-integration-design.md`](../specs/2026-12-23-kei-icon-integration-design.md)

## Global Constraints

- 图标必须是原创矢量重画，不把 `/home/qwind/下载/kei.png` 的像素或文件放入仓库。
- 所有 PNG 必须透明背景、无黑底残留；UI 贴图为 20×20，模组/README 图标为 256×256。
- 不改其他 UI 布局、控件样式、不透明度或主题逻辑。
- README 只添加顶部图标，不改动用户已有文案。
- 构建/测试：`JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test` 与 `build`。

## Review Focus

- Forge `mods.toml` 的 `logoFile` 必须能从 mod 资源根目录解析到 `kei_icon.png`，否则 Mods 列表不显示图标。
- KEI OS 顶栏在任意 GUI 宽度下图标不得与标题或其他顶栏文字重叠。
- UI 贴图必须带透明通道且位于 `assets/mykei/textures/gui/`，否则会显示黑底或紫黑格。
- README 图片使用相对仓库路径，确保 GitHub 页面可直接显示。
- PNG 导出不得带浏览器背景色或多余边距。

---

### Task 1: 建立 SVG 源并导出 3 张透明 PNG

**Files:**
- Create: `docs/img/kei-halo.svg`
- Create: `docs/img/kei-halo.png` (256×256)
- Create: `src/main/resources/kei_icon.png` (256×256，与 `docs/img/kei-halo.png` 同源同尺寸)
- Create: `src/main/resources/assets/mykei/textures/gui/kei_halo.png` (20×20)

**Interfaces:**
- Consumes: 已由用户确认的 SVG 草稿 `/tmp/opencode/kei-halo.svg`（350×350 viewBox）。
- Produces: 上述 4 个资产文件，供 Task 2 / Task 3 使用。

- [ ] **Step 1: 保存 SVG 源文件**

将确认过的 SVG 写入 `docs/img/kei-halo.svg`，保持 `350×350` viewBox、粉色渐变 `#F59DC1 → #F9C0DA` 和双层高斯光晕。

- [ ] **Step 2: 用无头 Chromium 导出透明 PNG**

用 `html` 页面以指定宽高显示 SVG，配合 `--default-background-color=00000000`、`--force-device-scale-factor=1` 分别输出 256×256 与 20×20 截图，再复制为上面 3 个 PNG 路径。

- [ ] **Step 3: 验证尺寸与透明通道**

用 `identify`（或等效 PNG 解析）确认 3 个 PNG 尺寸正确且存在非 255 的 alpha 像素（透明背景）。

---

### Task 2: 接入 Forge 模组图标与 README 顶部图标

**Files:**
- Modify: `src/main/resources/META-INF/mods.toml`
- Modify: `README.md`（仅在 `# my-KEI` 上方插入图标）

**Interfaces:**
- Consumes: Task 1 生成的 `src/main/resources/kei_icon.png` 与 `docs/img/kei-halo.png`。
- Produces: Forge Mods 列表图标与 README 顶部图标。

- [ ] **Step 1: 添加 `logoFile`**

在 `mods.toml` 的 `[[mods]]` 段添加 `logoFile="kei_icon.png"`。

- [ ] **Step 2: 添加 README 顶部图标**

在 `README.md` 的 `# my-KEI` 上方加入居中的透明图标（宽约 128），不改动其它文案。

- [ ] **Step 3: 验证**

确认 `mods.toml` 语法可被任务构建读取，README 相对路径指向的文件存在。

---

### Task 3: 在 KEI OS 顶栏绘制图标并验证

**Files:**
- Modify: `src/main/java/top/qwind/mykei/client/KeiScreen.java`

**Interfaces:**
- Consumes: Task 1 生成的 `assets/mykei/textures/gui/kei_halo.png`。
- Produces: `KeiScreen` 顶栏左上角 20×20 图标，标题右移。

- [ ] **Step 1: 绘制图标并移动标题**

在 `KeiScreen` 中定义 `ResourceLocation("mykei", "textures/gui/kei_halo.png")`，在 `render` 绘制顶栏时于 `(10, 5)` 用 `graphics.blit` 绘制 20×20 图标，并将 `KEI OS` 标题绘制位置从 `x=10` 改为 `x=36`，其余布局不变。

- [ ] **Step 2: 运行测试与构建**

运行 `JAVA_HOME=/usr/lib/jvm/zulu-17.0.20.1-jdk ./gradlew --no-daemon test build`，预期全部测试通过、构建成功。

- [ ] **Step 3: 检查 jar 内容**

确认 `build/libs/mykei-1.0.0.jar` 包含 `kei_icon.png`、`assets/mykei/textures/gui/kei_halo.png` 和更新后的 `META-INF/mods.toml`。

- [ ] **Step 4: 部署到测试实例**

将新构建 jar 复制到 `/home/qwind/.minecraft/versions/my-KEI-Test/mods/mykei-0.1.0.jar`，等待用户重启游戏查看模组列表图标与 KEI OS 顶栏效果。

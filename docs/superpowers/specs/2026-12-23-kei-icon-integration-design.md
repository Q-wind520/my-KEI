# KEI 光环图标接入设计

- 日期：2026-12-23
- 类型：小型改动（图标资产 + 3 处接入）
- 状态：待确认

## 背景与目标

用户提供了 `/home/qwind/下载/kei.png`（350×350，黑底不透明）作为光环造型参考，希望它同时用于：

1. Forge 模组列表图标（`mods.toml` 的 `logoFile`）
2. README 顶部图标
3. KEI OS 界面顶栏最左上角（标题左侧）

目标是以参考图为造型依据，**重画原创 SVG**，不把参考图像素直接放入仓库，并生成各用途所需的透明 PNG。

非目标：本轮不改控件样式、窗口不透明度或其他主题设置，这些另开设计讨论。

## 方案选择

- 方案 A：直接使用去黑底后的参考图 PNG。快，但带光晕的 350px 图缩到顶栏小尺寸容易发糊，且参考图来源未确认，直接入库有版权顾虑。
- **方案 B（采用）**：按参考图几何重画矢量 SVG，再由 SVG 导出透明 PNG。小尺寸更干净，也有可维护的矢量源文件。

## 视觉设计（草稿已出）

- 画布 `350×350`，透明背景，无背景矩形、无文字。
- 5 个几何元素复现参考造型（坐标按原图 1:1 对齐）：
  - 左上小横框（外框约 58×27，线宽 8.5）
  - 左侧竖框（外框约 131×162，线宽 13）
  - 右上大方框（外框约 188×188，线宽 15）
  - 大方框顶边内侧的实心短条（约 47×35）
  - 右下小方框（外框约 95×107，线宽 13）
- 颜色：竖向线性渐变 `#F59DC1` → `#F9C0DA`（顶部略深、底部略浅）。
- 光晕：两层高斯模糊叠加（`stdDeviation=4` / `opacity≈0.41` 与 `stdDeviation=8` / `opacity≈0.16`），边缘衰减接近参考图。

## 资源与接入

| 用途 | 文件 | 规格 / 接入 |
| --- | --- | --- |
| 矢量源文件 | `docs/img/kei-halo.svg` | 手工维护的源；不作为游戏贴图加载 |
| 模组图标 | `src/main/resources/kei_icon.png` | 256×256 透明 PNG；`mods.toml` 的 `[[mods]]` 增加 `logoFile="kei_icon.png"` |
| README 图标 | `docs/img/kei-halo.png` | 256×256 透明 PNG；`README.md` 在 `# my-KEI` 上方居中显示（约 128px 宽） |
| KEI OS 顶栏 | `src/main/resources/assets/mykei/textures/gui/kei_halo.png` | 20×20 透明 PNG（直接按 20px 栅格化，保证小尺寸清晰）；在 `KeiScreen.render` 中绘制于 `(10, 5)`，`KEI OS` 标题起点从 `x=10` 移到 `x=36` |

所有 PNG 均由同一份 SVG 渲染导出；不引入运行时 SVG 库或第三方 UI 框架。

## 验证

- `./gradlew --no-daemon test` 全部通过（本次无逻辑改动，预计 210 个）。
- `./gradlew --no-daemon build` 后确认 jar 内包含 `kei_icon.png`、`assets/mykei/textures/gui/kei_halo.png`，且 `mods.toml` 已写入 `logoFile`。
- 检查 3 个 PNG 均为透明背景、无黑底残留。
- 游戏内（`my-KEI-Test`）：Mods 列表能看到模组图标；KEI OS 顶栏左上角显示光环图标，标题不被遮挡。
- README 在 GitHub 上渲染正常。

# OldPoint Project Map and Development Baseline

**Source snapshot:** 2026-12-08, `upstream/master` commit `0b3d4c0`, OldPoint `0.6.164`. This map was updated against that commit. See [`42/mod.info`](../42/mod.info) for the version and declared dependencies of the checked-out source.

## Project and Runtime

OldPoint is a client-side Project Zomboid Build 42 mod that adds a playable overhead view to Viewpoint and adapts camera movement, mouse and controller aiming, interaction, vision, and building occlusion. The game supplies the world, player, native input, and Lua runtime; Viewpoint owns view state and rendering; ZombieBuddy supplies Java hooks and Lua exposure. The target combination is game `42.22`, official Viewpoint `0.1.7`, its `PZVoxelStudioViewpoint` model mod, and ZombieBuddy `2.3.0` or later.

- [`42/`](../42/) is the mod distribution tree: metadata, Lua, translations, and the packaged `OldPoint.jar`.
- [`java/src/oldpoint/viewpoint/`](../java/src/oldpoint/viewpoint/) contains the Java product code in one package; [`java/tests/`](../java/tests/) contains offline tests and fixtures.
- [`scripts/`](../scripts/) contains PowerShell build and test entry points; [`tools/`](../tools/) contains native-reference and independent geometry tools. This is not a Gradle or Maven project.
- `.local/` contains ignored machine-specific configuration and diagnostics; `java/build/` contains ignored build outputs, fixtures, and reports. Neither is a shared source of project knowledge.

## Find a Change

These are starting points, not exhaustive call graphs. For external hooks, verify the target signature and execution timing first. See [architecture](architecture.md) for snapshot and rendering invariants.

| Task | Starting points | Validation |
| --- | --- | --- |
| Camera modes, orbit, zoom, vehicle camera | `Bridge`, `CameraController`, `ViewpointCameraAdapter`, `OrbitInput`, `Zoom`; vehicle pan: `AimCamera`, `DrivingCameraFrame` | Camera; add Hooks for hooks or projection; exercise normal, overhead, and vehicle transitions in game. |
| Projection, drawing, tilt-shift, flicker | `CameraCapture`, `CameraDrawing`, `ProjectionDepth`, `TiltShift` | Camera and Hooks; check picking, distant scenes, and active rendering paths in game. |
| Controller aiming, panel, item menu | `GamepadAim`, `GamepadCursorMotion`, `ControllerCameraControl`, `ControllerItemMenu`, `ControllerLootGroup`, and `OldPoint_Controller*.lua` | Hooks; check hold/release, focus, disconnect, and other camera modes in game. |
| Picking, context menu, containers | `Pointer`, `MouseInteraction`, `WorldContext`, `OldPoint_WorldContext.lua`, `PickTargets`, `LootHighlight` | Hooks covers some interfaces; test ground, floors, occluders, and same-square containers in game. |
| Walls, roofs, openings, furniture occlusion | `Interior` → selection and geometry → `OcclusionSnapshot` → `OcclusionRules`, `OcclusionRendering`, `CutawayData` | Occlusion; add Reference for geometry or dependency changes; inspect rendering passes in game. |
| Vision shading and character visibility | `VisionSystem`, `SightBits`, `VisionShade`, `VisionFade`, `ZombieVisibility` | Hooks includes `VisionHeadingTest`; inspect native vision, vehicle direction, terrain, openings, and models in game. |
| Settings, text, compatibility patches | `OldPoint_Options.lua`, `Bridge`, `SettingsMirror`; patches also live throughout the Java package | Check all four CN/EN TXT and JSON key sets; run Hooks for patches and test optional mods both present and absent. |
| Stair view, search mode, furniture interaction | `StairView`, `SearchShade`, `OverheadCompat`, `OldPoint_Forage.lua`, `OldPoint_Furniture.lua` | Stair lighting and visibility, search effects, and furniture actions need in-game checks. |
| Controller inventory, reload and backpack | `ControllerLootNavigation`, `BackpackPanel`, `OldPoint_ControllerBackpack.lua`, `OldPoint_ButtonPrompts.lua` | Hooks includes controller Lua fixtures; verify the relevant controller flows in game. |

## Documentation Map

| Question | Sources |
| --- | --- |
| Installation, version, dependencies | [README](../README.md), [mod metadata](../42/mod.info), [third-party dependencies](../THIRD_PARTY.md) |
| Project rules and contributions | [AGENTS.md](../AGENTS.md), [CONTRIBUTING.md](../CONTRIBUTING.md). Confirm remote names before syncing; on this checkout the official remote is `upstream`. Do not push directly to `master` or treat local test builds as releases. |
| Module responsibilities and state | [Architecture](architecture.md), [wall cutaway](continuous-cutaway-projection.md), [object fade](object-fade.md), [depth range](overhead-depth-range.md), [zoom](zoom-limits.md), and [Surface Fix](surface-fix-compatibility.md). |
| Running tests and interpreting coverage | [Development commands](../scripts/README.md), [test coverage](../java/tests/README.md), and [`scripts/test.ps1`](../scripts/test.ps1) for actual suite selection and order. |

The `0.6.164` upstream metadata declares `Viewpoint` and `PZVoxelStudioViewpoint` as required mods. [PR #18](https://github.com/lxf-sinksky/OldPoint/pull/18) has been merged; the current upstream also includes controller changes outside that PR. Installed and Workshop versions are not verified by this source snapshot.

## Local Test Baseline

The following results are historical: they were run on 2026-12-06 at `37758f5`, not on the newer `0b3d4c0` source. They used local dependencies configured in `.local/environment.psd1`, JDK `25.0.5.0.3`, and Python `3.12.3`. `test.ps1` builds a Java 17-targeted test JAR without overwriting the distribution JAR or deploying the mod. These are local results, not CI results.

| Check | Result at the snapshot |
| --- | --- |
| Product build | Passed; output is `java/build/OldPoint.jar`. |
| `test.ps1 -Suite All` | Stopped in the first Camera runner; other suites were run separately. |
| Camera | The `disable` scenario in `run_camera_tests.py` failed `Disable preserves third-person base`. Whether product behavior, the simulation, or the expected behavior is at fault remains unconfirmed. |
| Occlusion | `run_cutaway_tests.py` could not compile `RoomWallOcclusion` because its explicit source list omitted `SquareObjects`. The product JAR compiled; subsequent occlusion tests did not run. |
| Hooks | Passed separately, including ByteBuddy inlining, projection, Java/Lua controller tests, and seven vehicle vision scenarios. |
| Reference | Passed separately, including native bytecode, independent screen projection, and contour-model comparisons. |
| Surface Fix and in-game acceptance | Not run. Surface Fix is outside `All`; GPU uploads, the complete hook chain, visual output, input devices, and frame time require separate verification. |

Upstream `0b3d4c0` changes the Camera assertions and adds `SquareObjects` to the Occlusion fixture. These changes address the specific observations above, but the newer suites have not been run here; their current results are unknown.

## Suggested Next Steps

1. Rerun the relevant suites to establish a current baseline; do not treat the historical failures or upstream changes as a current test result.
2. Define each task's user-visible scenario, dependency versions, entry points, minimum commands, and manual acceptance. Report offline, in-game, and unverified results separately. Verify four translation files for UI changes and real inlining for hook changes.
3. Make repeatable translation and fixture checks routine; then assess what can run in CI without committing third-party binaries or personal paths.
4. Improve module seams incrementally around Lua → `OldPointBridge`, external hooks → public bridges, and capture snapshots → drawing. Protect caller-visible behavior before reorganizing; do not split classes or packages as an end in itself.

---

# OldPoint 项目地图与开发基线

**源码基准：**2026-12-08，`upstream/master` 提交 `0b3d4c0`，OldPoint `0.6.164`。本文已对照该提交更新。当前检出源码的版本及声明依赖见 [`42/mod.info`](../42/mod.info)。

## 项目和运行环境

OldPoint 是《Project Zomboid》Build 42 的客户端模组，在 Viewpoint 上增加可游玩的俯视视角，并适配镜头、鼠标和手柄瞄准、拾取交互、视野与建筑遮挡。它不是独立相机引擎：游戏提供世界、角色、原版输入和 Lua 环境；Viewpoint 持有实际视角状态和渲染流程；ZombieBuddy 提供 Java 方法挂接和 Lua 暴露。当前目标组合是游戏 `42.22`、Viewpoint 正式版 `0.1.7`、其 `PZVoxelStudioViewpoint` 模型模组，以及 ZombieBuddy `2.3.0` 或更新版本。

- [`42/`](../42/) 是模组分发树：元数据、Lua、翻译和构建后打包进去的 `OldPoint.jar`。
- [`java/src/oldpoint/viewpoint/`](../java/src/oldpoint/viewpoint/) 是 Java 产品源码，现为单包；[`java/tests/`](../java/tests/) 是离线测试和夹具。
- [`scripts/`](../scripts/) 提供 PowerShell 构建和测试入口；[`tools/`](../tools/) 放原版参考及独立几何对照工具。不是 Gradle 或 Maven 项目。
- `.local/` 放本机配置及诊断材料；`java/build/` 放编译产物、测试夹具和报告。两者都被 Git 忽略，不是项目共享知识的来源。

## 按任务找入口

下面是阅读起点。涉及外部 Hook 时，先核对目标方法的签名和调用时机，再追 OldPoint 内部实现。完整的快照和渲染约定见[架构](architecture.md)。

| 要改什么 | 从哪里读 | 先用什么验证 |
| --- | --- | --- |
| 相机模式、旋转、缩放或车辆镜头 | `Bridge` → `CameraController`、`ViewpointCameraAdapter`、`OrbitInput`、`Zoom`；车辆平移看 `AimCamera` / `DrivingCameraFrame` | Camera；修改 Hook 或投影时加 Hooks；进游戏试普通视角、俯视及车辆切换 |
| 投影、绘制、移轴或闪烁 | `CameraCapture` → `CameraDrawing`；深度看 `ProjectionDepth`，移轴看 `TiltShift` | Camera、Hooks；进游戏核对拾取、远景和实际启用的渲染路径 |
| 手柄瞄准、面板、物品菜单 | `GamepadAim` / `GamepadCursorMotion`、`ControllerCameraControl`、`ControllerItemMenu` / `ControllerLootGroup`；对应 `OldPoint_Controller*.lua` | Hooks；进游戏实测按住/松开、UI 焦点、断开手柄与其他视角回退 |
| 拾取、鼠标右键和容器 | `Pointer`、`MouseInteraction`、`WorldContext`、`OldPoint_WorldContext.lua`；容器行为看 `PickTargets` / `LootHighlight` | Hooks 覆盖部分接口；在地面、多楼层、遮挡物和同格容器实测目标 |
| 墙、屋顶、开口和家具遮挡 | `Interior` → 候选与几何模块 → `OcclusionSnapshot` → `OcclusionRules` / `OcclusionRendering` / `CutawayData` | Occlusion；几何或依赖变更加 Reference；进游戏检查多个渲染通道 |
| 视野外变暗、去色和角色可见性 | `VisionSystem`、`SightBits`、`VisionShade`、`VisionFade` / `ZombieVisibility` | Hooks 中 `VisionHeadingTest`；进游戏检查原版视野、车辆朝向以及地形、开口和模型的一致性 |
| 设置、文案与兼容补丁 | `OldPoint_Options.lua`、`Bridge`、`SettingsMirror`；补丁还分布在 Java 包内各模块 | 检查 CN/EN 的 TXT 与 JSON 四份键；补丁加 Hooks，选装模组另测有/无两种配置 |
| 楼梯视野、搜索模式、家具操作 | `StairView`、`SearchShade`、`OverheadCompat`、`OldPoint_Forage.lua`、`OldPoint_Furniture.lua` | 楼梯光照和可见性、搜索效果及家具操作需要游戏内检查 |
| 手柄物品栏、装填与背包 | `ControllerLootNavigation`、`BackpackPanel`、`OldPoint_ControllerBackpack.lua`、`OldPoint_ButtonPrompts.lua` | Hooks 包含手柄 Lua 夹具；相关手柄操作需游戏内检查 |

## 文档各管什么

| 要回答的问题 | 优先读哪里 |
| --- | --- |
| 怎么安装、版本是多少、依赖谁？ | [README](../README.md)、[模组元数据](../42/mod.info)、[第三方依赖](../THIRD_PARTY.md) |
| 代码按什么规则改，怎么提交？ | [AGENTS.md](../AGENTS.md) 和 [CONTRIBUTING.md](../CONTRIBUTING.md)。要更新上游时先确认远程所指仓库；此 fork 的官方远程叫 `upstream`。不要直接推送 `master` 或把本地测试包当作发布。 |
| 模块怎么调用，状态归谁？ | [架构](architecture.md)；[墙体遮挡](continuous-cutaway-projection.md)、[对象消隐](object-fade.md)、[深度范围](overhead-depth-range.md)、[缩放](zoom-limits.md)、[Surface Fix](surface-fix-compatibility.md) 各自记录专项逻辑。 |
| 怎么跑，测到了什么？ | [开发命令](../scripts/README.md) 记录配置和命令，[测试说明](../java/tests/README.md) 记录覆盖范围。具体分组、顺序和参数以 [`scripts/test.ps1`](../scripts/test.ps1) 为准。 |

上游 `0.6.164` 的模组元数据将 `Viewpoint` 和 `PZVoxelStudioViewpoint` 列为必需依赖。[PR #18](https://github.com/lxf-sinksky/OldPoint/pull/18) 已合并；当前上游还包含该 PR 之外的手柄改动。本次源码核对不代表已安装版本或创意工坊版本已同步。

## 自动化测试基线

以下是 **2026-12-06、提交 `37758f5` 的历史测试结果**，不是新版 `0b3d4c0` 的测试结果。当时使用 `.local/environment.psd1` 指定的本机游戏及模组依赖、JDK `25.0.5.0.3` 和 Python `3.12.3`。`test.ps1` 会先构建 Java 17 目标的测试用 JAR，不改分发 JAR，也不部署模组；以下是本机结果，不是 CI 状态。

| 检查 | 本轮结果 |
| --- | --- |
| 产品构建 | 通过；产物为 `java/build/OldPoint.jar`。 |
| `test.ps1 -Suite All` | 在 Camera 第一个运行器中止；其余分组需独立执行才能判断。 |
| Camera | `run_camera_tests.py` 的 `disable` 场景断言失败：`Disable preserves third-person base`。这是模拟运行时结果，尚未判定是产品行为退化、模拟与真实依赖有差异，还是预期已过时。 |
| Occlusion | 单独运行时，`run_cutaway_tests.py` 编译 `RoomWallOcclusion` 找不到 `SquareObjects`；运行器显式源码列表未包含它。产品 JAR 已成功编译，后续遮挡用例本轮未运行。 |
| Hooks | 单独运行通过，包括真实 ByteBuddy 内联、投影、手柄 Java/Lua 用例和七个车辆视野场景。 |
| Reference | 单独运行通过，包括原版字节码、独立屏幕投影和轮廓模型对照。 |
| Surface Fix、游戏内验收 | 本轮未运行。Surface Fix 不属于 `All`；GPU 上传、完整注入链、实际画面、输入设备和帧时间需要另外验证。 |

上游 `0b3d4c0` 已调整 Camera 断言，并将 `SquareObjects` 加入 Occlusion 夹具，针对了上面记录的具体问题；但我们尚未运行新版测试，当前结果未知。

## 下一步：先把验证做可靠，再整理结构

1. **更新测试基线。** 重跑相关测试；不要将历史失败或上游的代码修改直接视为新版测试结果。
2. **固定每项任务的输入和验收。** 开工写清用户可见场景、依赖版本、从项目地图定位的代码入口、最小验证命令和需手动确认的场景。交付区分离线验证、游戏实测和未验证项。有 UI 变更时核对四份翻译，有 Hook 变更时运行真实内联验证。
3. **把可重复检查变成常规入口。** 优先考虑翻译一致性和测试夹具检查；再评估哪些不依赖本机第三方 JAR 和游戏素材的检查能进入 CI。不要为 CI 把第三方二进制或个人路径提交进仓库。
4. **用实际改动验证模块职责。** 优先观察 Lua → `OldPointBridge`、外部 Hook → 公开桥接方法、捕获快照 → 绘制三个接缝。先用回归测试保护调用方依赖的行为，再逐处收拢跨模块细节；不以重命名包或拆大类本身作为目标。

本轮只整理文档并采集测试现状，不更改产品行为、测试实现、发布配置或仓库分支。

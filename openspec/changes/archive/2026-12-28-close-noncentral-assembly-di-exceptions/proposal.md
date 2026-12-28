# Proposal

## Why

里程碑 B / M2-5 第三个子批：实测剩余 96 条基线中非 central 的 `assembly` 共 20 条。
其中 11 条可沿用已验证的「编译期子图 + `@Inject` 构造 + provision 转发」形态，
或按 A9 清理零引用空壳，本批一次性销项。

另 9 条经实测属于 M2-3 归档说明明确「留后续独立论证」的有参 / 动态构造边
（`GateServerConnector` 1 条与 scene 8 条）：依赖角色专属 `ServerConnectionManager`、
`SceneProcessConfig` 等运行期值，或按 owner 创建每单位 / 每地图动态实例，
需 `@BindsInstance` 运行期值子图与 `RUNTIME_OWNER` 具名承载者形态，
SHALL NOT 在本批靠扩有限具名例外或改字段形态绕过，留后续子 change。
central 21 条按里程碑 D2 属 M2-3d，不在本批范围。

## What Changes

- 4 个 `XxxRuntimeBootstrap` 改 `@Singleton` + `@Inject` 无参构造，Nacos 客户端移到
  启动期 `configureClients(config)` 注入（测试构造器已提供的实例 SHALL NOT 覆盖）；
  `AllInOneRuntimeComponent` 加 4 个 provision，`constructRuntime` 只做转发，销 4 条。
- `NacosServiceWatcher` / `RobotClientManager` 去掉字段级 `@Inject`，改 `@Inject` 无参构造 +
  `@Singleton`，`RobotRuntimeComponent` / `AllInOneRuntimeComponent` provision 转发，销 3 条。
- `InMemoryGateTokenService` 改 `@Inject` 无参构造 + `configureTtl` 装配期具名入口，
  balance / gate 子图 provision 转发，销 2 条。
- `ServerManager` 改 `@Inject` 构造注入 `ServiceDiscovery`，退场
  `BalanceSingletonModule.provideServerManager` 的 `@Provides` 手写 new，销 1 条。
- 按 A9 删除生产零引用的空壳 `AIManager` 与 `SceneMiscConfiguration.aiManager()`，
  同步销 `thread_ownership_contract_scope_allowlist.txt` 1 条，销 1 条。
- 基线 96 → 85（55 runtime-owner + 30 assembly）。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「非 central 装配期构造边 SHALL 由编译期子图收口」Requirement。

## Impact

- 代码：18 个 Java 文件（含 1 个删除）、2 个基线文件、主 spec 与子 change 产物。
- 门禁：第 18 步只减不增基线 96 → 85；第 3 步交叉校验基线再销 1 条；其余 17 步保持绿。
- **BREAKING**：新增 / 删除构造器、字段与图组件属 P1 / P6 结构变更，
  发布 SHALL 走停服更新、不作 hotfix patch。
- 文档：纯 Java 架构收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第三个子批，销 11 条（96 → 85）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 里程碑 tasks 1.5 留待 M2-5 剩余 55 条 runtime-owner 与 30 条有参 assembly 收口后勾选。

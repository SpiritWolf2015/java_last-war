# Proposal

## Why

里程碑 B / M2-5 第十四个子批：剩 28 条时，第九批 design 归出的 C 类
「无状态服务 / 算法对象的一次性 new」有 2 条可按已确立的两种形态收口：
一处只读算法对象的委托 `new` 改构造器注入，一处测试专用静态工厂按 A9
迁到单测夹具。另 2 条注入尝试被第 14 步 J10 只减不增基线阻断，实证结论留档
并回退，SHALL NOT 靠新增跨族字段 / 构造参数或扩有限具名例外绕过。

## What Changes

- `AStarPathFinder` 补 `@Inject` 无参构造；`NavigationService` 删掉 5 参委托构造、
  6 参构造升为唯一 `@Inject` 并直接接收 `AStarPathFinder`，测试夹具按新签名适配。
- 删除 `SceneFunctionSwitchManager.allEnabled()`，新增单测夹具
  `SceneFunctionSwitchTestSupport.allEnabled()` 经 `update(...)` 下发六字段全 1
  的 `SSGameFuncSwitch`；5 个测试调用点按新夹具改名。
- 基线销 2 条（28 → 26），`RUNTIME_OWNER_CREATIONS`（21）/
  `NAMED_ASSEMBLY_FACTORIES`（4）/ 计数锁不变；主 spec 新增 S28 Requirement。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「只读寻路器 SHALL 走图注入、测试专用静态工厂 SHALL 按 A9 迁出，且 SHALL NOT 新增跨族字段绕过 J10」Requirement 与 S28 Scenario。

## Impact

- 代码：3 个 scene 生产类 + 1 个新增测试夹具 + 6 个测试文件调用点适配 + 基线；
  5 个 `.proto` 与只读外部源码零改动。
- 门禁：第 4 步新增 `inject@` 构造点合规；第 14 步 refs=155 保持绿；
  第 18 步 hits 与 allowlist 同降 2 条；第 3 步 16 条 / 第 13 步 8 条 /
  第 15、16、17 步保持绿。
- **BREAKING**：`NavigationService` 构造签名变化属 P1 结构变更，
  发布 SHALL 走停服更新，不作 hotfix patch。
- 文档：纯 Java 架构门禁收尾，无 C++ 语义变更，
  按 `.codebuddy/rules/移植文档沉淀规则.md` §4 不适用知识库回写。

## 归档说明（2026-12-30）

- M2-5 第十四个子批，销 2 条（28 → 26）；全 18 步 exit=0（hits=26 / allowlist=26）、
  全库测试通过、`openspec validate --changes --strict` / `--specs` 通过，
  5 个 `.proto` 零改动。
- 沿用临时免安装 Python 3.13.1（系统临时目录、不落仓库）复现全 18 步与
  依赖 Python 的语义锁测试。

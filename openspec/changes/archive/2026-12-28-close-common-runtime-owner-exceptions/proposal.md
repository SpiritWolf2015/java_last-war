# Proposal

## Why

里程碑 B / M2-5 第四个子批：实测 common 侧 15 条 `runtime-owner` 存量，
其中 13 条不是待改装配期的违规，而是设计 D1 明确允许的运行期动态实例——
框架自身线程模型骨架（`ProcessGlobalInbox` / `ThreadRouteValidator`）、
每 TCP 连接会话按 `sessionId` 由具名承载者创建（`SessionTable` → `ServerSession`、
`VirtualThreadPerClientHandler` → `ClientSession`）、每模块独立 owner 通道
（5 处具名 `ProcessGlobalActorRuntime`）与会话级框架对象。
按 D1，它们 SHALL 以 `RUNTIME_OWNER_CREATION` 具名例外登记（有限集合），
而非继续挂在只减不增的存量基线上；该机制同时是后续 40 条 runtime-owner 的目标形态。

另 2 条 `ExplicitCollectionConfig` 的 `MessageHandlerRegistry` /
`MessageDeserializerScanner` 属「唯一显式装配点」按运行期不可变集合构造，
类注释明确 SHALL NOT 出现第二装配点、后续只替换元素来源；
需 `@BindsInstance` 绑定集合的子图改造（7 个启动壳调用链），留后续子 change，
SHALL NOT 在本批混入具名承载者例外集合。central 21 条与 scene 8 条有参构造边同样不在本批。

## What Changes

- `check_di_single_track.py` 新增 `RUNTIME_OWNER_CREATIONS` frozenset，
  精确登记 13 条 `(文件, 被构造类型)`；`measure()` 同时排除
  `NAMED_ASSEMBLY_FACTORIES` 与本集合。
- `--self-test` 新增 `RUNTIME_OWNER_EXCLUDED_GREEN` / `RUNTIME_OWNER_UNDECLARED_TRUE_RED` /
  `RUNTIME_OWNER_LIMITED_GREEN` 三组具名真红（8 → 11 组）。
- `DiSingleTrackContractTest` 新增 S19 计数锁（恰好 13 条、frozenset 形态、追加即 FAIL），
  S12 真红用例清单同步补齐 3 个用例名。
- `.codebuddy/rules/禁止手写进程级单例.md` 6.1 把例外名对齐 `RUNTIME_OWNER_CREATIONS`
  并写明只减不增与执行点。
- 基线 85 → 72（42 runtime-owner + 30 assembly）。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「运行期动态实例 SHALL 由具名承载者按主键创建并走有限具名例外」Requirement 与 S19 Scenario。

## Impact

- 代码：仅门禁脚本、语义锁测试、2 个基线 / 规则 / spec 文档；Java 生产代码零改动。
- 门禁：第 18 步具名例外集合 13 条、基线 72 条；其余 17 步保持绿。
- **BREAKING**：无 Java 类结构变更，发布形态不受本批影响。
- 文档：纯 Java 架构门禁收口，无 C++ 语义变更，按 `.codebuddy/rules/移植文档沉淀规则.md` §4
  不适用知识库回写。

## 归档说明（2026-12-28）

- M2-5 第四个子批，销 13 条（85 → 72）；全 18 步 exit=0、全库测试通过、
  `openspec validate --changes --strict` / `--specs` 通过，5 个 `.proto` 零改动。
- 里程碑 tasks 1.5 留待 M2-5 剩余 42 条 runtime-owner 与 30 条有参 assembly 收口后勾选。

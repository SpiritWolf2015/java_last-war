# Proposal

## Why

里程碑 B / M2-2 处理 common 模块 30 条 DI 单轨基线中的 6 条 `assembly` 构造边：
`DeploymentModeFactory` 4 条、`DevAllInOneAutoConfiguration` 2 条。实证：
- `DevAllInOneAutoConfiguration` 全库零引用（去 Spring Boot 后的遗留配置类），按 A9 删除。
- `DeploymentModeFactory` 的 4 个 `new` 是**按运行期 `--mode` 显式分支选择实现**的装配工厂，
  common 模块无编译期 Dagger 组件，编译期图无法表达运行期分支；
  该形态与规则 6.1「手写启动壳显式装配」同源，属词法判据误报，
  按「误报补例外并同步脚本」处理为**有限具名例外**，SHALL NOT 扩成可扩充豁免清单。

其余 24 条 `runtime-owner` 留 M2-5。

## What Changes

- 删除零引用 `DevAllInOneAutoConfiguration`。
- `check_di_single_track.py` 增加有限具名例外集合 `NAMED_ASSEMBLY_FACTORIES`
  （精确登记 `DeploymentModeFactory` 文件 + 4 个被构造类型），`measure()` 排除这些边；
  补具名真红与语义锁断言，锁定例外集合有限、不可扩充。
- 基线销 6 条（201 → 195），分类与只减不增形态不变。

## Capabilities

### Modified Capabilities

- `single-track-di-gate`：新增「按运行期形态选择的显式装配工厂 SHALL 走有限具名例外」Requirement。

## Impact

- 代码：删除 1 个遗留配置类；判据脚本、语义锁、基线、规则 6.1。
- 门禁：第 18 步存量 201 → 195；其余步骤不变。
- 文档：纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。

## 归档说明（2026-12-27）

- 里程碑 B / M2-2，纯 Java 架构收口，无 C++ 语义变更，不适用知识库回写。
- 删除零引用遗留 `DevAllInOneAutoConfiguration`；`DeploymentModeFactory` 的 4 条运行期形态
  显式工厂构造边按「误报补例外」登记为有限具名例外 `NAMED_ASSEMBLY_FACTORIES`（frozenset，
  只减不增），脚本与 `DiSingleTrackContractTest` 补具名真红。
- 基线 201 → 195 条；验证全 18 步 exit=0、全库测试通过、`openspec validate --changes --strict`
  与 `--specs` 通过；5 个 `.proto` 零改动。

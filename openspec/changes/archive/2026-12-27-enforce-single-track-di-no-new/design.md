# Design

## Context

`check_di_contract_coverage.py` 的 `no_new_layer_violations()` 是**无基线**的纯全量硬门禁，
`NO_NEW_LAYER_CONTRACTS` 只含 `InBattleController/Service/Dao`，由第 4 步
`--enforce-no-new` 阻断。直接把 6 个新契约塞进该集合会立刻报 201 条违规且无法逐批销项，
还会波及 `DiContractCoverageContractTest` 锁定的 InBattle 目标态语义。

## Decisions

### D1 独立判据脚本（对里程碑 design D1 的实施订正）

裁定新增 `check_di_single_track.py` 与第 18 步，与既有第 4 步 InBattle 纯全量硬门禁并存：
新脚本带只减不增基线支持逐批销项，销项至零后 SHALL 删除基线并转纯全量硬门禁；
既有第 4 步 `--enforce-no-new` 与 `NO_NEW_LAYER_CONTRACTS` 一字不改。

### D2 判据口径

- 按 `implements` 直接声明识别 6 类契约（含 extends 继承链由 `declared_layer_families`
  同源逻辑处理）；pojo / 值对象 / JDK / 第三方类型不在判定面。
- 全库 `src/main/java` 词法扫描 `new <Type>(`，按（源文件, 被构造类型）去重；
  装配期与运行期构造边**均登记基线**（reason 标 `assembly` / `runtime-owner`），
  由后续子 change 按分类收敛。
- 未登记构造边报 `VIOLATION UNDECLARED_DI_NEW`；基线中已无构造边报 `STALE`；
  SHALL NOT 追加新违规放行。

### D3 收敛形态（后续子 change）

装配期 / 进程级单例语义 SHALL 由 Dagger 图构造（`@Inject` 构造器或 `@Provides @Singleton`）；
每 TCP 会话 / 每战斗动态实例 SHALL 由具名 owner 承载者按主键创建并登记为
`RUNTIME_OWNER` 有限具名例外（有限集合，SHALL NOT 扩成可扩充豁免清单），
与 `BattleInbox` / `ProcessGlobalInbox` 框架自身线程模型同源。

### D4 分批

M2-2 common、M2-3 central/scene、M2-4 其余 5 模块、M2-5 运行期例外收口、
M2-6 基线清零与归档里程碑；每批独立跑第 18 步与定向测试、单独本地 commit。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足；检查项一至二十四走查不适用；
执行点六处满足「规范必须有强制执行点」。

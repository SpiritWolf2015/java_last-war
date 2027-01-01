# Design

## Context

`check_static_layer_methods.py` 的判定面：按 `implements` 识别
`InBattleController/Service/Dao`、`ProcessController/Service/Dao`、
`TcpSessionController/Service/Dao` 九类契约，词法检出
`^\s*(public|protected|private)\s+static\s+...(\w+)\s*\(` 的方法声明
（不含 `static` 字段、`static final` 常量、`static` 嵌套类型与 `main`）。
`static` 字段 / 常量由 J1、`static` 嵌套类型由 H1 管，不在本判据范围。

存量分布与改造难点实证：
1. `Process*QueryDao` / `*WriteDao` 家族（38 类 / 313 方法）是
   「dao 具名入口」改造的主体，调用点已由 J10-3 等批次统一为
   `ProcessXxxDao.method(pojo)` 静态形式；
2. `InBattle*Service` 家族（26 类 / 228 方法）含大量静态纯函数
   （`CampRelationService.isEnemyCamp`、`AttributeService.calculateDamageReduction` 等），
   部分被 POJO / 值对象在无 session 上下文里调用；
3. `BattleValueFactoryDao`（`@BattleScope InBattleDao`）等工厂被
   `ProcessService` 与 `InBattleService` 同时调用，把调用方改为注入
   `@BattleScope` 实例会触发 Dagger 跨 scope 依赖与第 14 步跨族引用
   （基线只减不增，SHALL NOT 新增跨族字段 / 构造参数）。

因此每批 SHALL 先按「同族 / 跨族只读豁免 / 工厂所属契约族」实证，再改代码；
SHALL NOT 靠扩基线、抬计数或改判据放行。

## Goals / Non-Goals

**Goals**：795 处 static 方法逐批改实例方法 + DI 注入，基线清零后转纯全量硬门禁；
全 19 步与全库测试保持绿。

**Non-Goals**：不改消息 ID / 线格式 / 5 个 `.proto`；不改三族契约声明与包路径；
不改 pojo 层（用户要求的是 ctrl-service-dao）；不改线程归属 16 条框架合法边界；
不新增 Spring 容器注解；不暂停处理 `milestone-j10-cross-scope-closure`（仅不推进）。

## Decisions

### D1 判据与基线形态

`static_layer_methods_allowlist.txt` 按 `<rel_key>|<static 方法数>|<reason>` 登记
88 条存量（795 方法）。四类违规：`UNDECLARED_STATIC_METHODS`（未登记新文件）、
`STATIC_METHODS_INCREASE`（计数增加）、`STALE_COUNTS`（计数下降需同步下调）、
`STALE`（已清零需销项）。新写代码即合规，存量逐批销项。

### D2 分批顺序（里程碑 → 子 change）

| 序 | 子 change | 内容 |
|---|---|---|
| S-0 | `enforce-no-static-layer-methods` | 判据脚本、第 19 步、只减不增基线、语义锁、六处执行点 |
| S-1+ | 按类分批 | static 方法改实例方法 + `@Inject` 注入，逐批销项 |

每批 SHALL 独立跑第 19 步、第 4 / 14 / 18 步与全库测试，单独本地 commit（不 push）。

### D3 验收口径

- 第 19 步 `violations=0`，基线只减不增；销项至零后 SHALL 删除基线并转
  纯全量硬门禁，由 `StaticLayerMethodContractTest` 与 `--self-test` 锁定形态。
- 全 19 步 exit=0、全库测试通过、`openspec validate --changes --strict` / `--specs` 通过。
- 归档引用按「只增不改留档」SHALL NOT 改写；归档前 SHALL 同步
  `no-static-layer-methods` 主 spec 与本里程碑 tasks。

## Architecture Principles Compliance

A2 / A4 / A5 / A10 满足：依赖沿 DI 图单向、判据单点收口、
语义锁与执行点同步、无新文件主体之外的结构。


## 归档说明（2027-01-02）

D1 / D3 的只减不增基线形态已按计划退场：基线删除、脚本改为纯全量 `VIOLATION`、
`--self-test` 保留 `EVALUATE_HAS_NO_BASELINE_PARAM` / `GATE_HAS_NO_BASELINE_LOAD` /
`ALLOWLIST_FILE_GONE` 等形态锁。实施过程形成六类可复用范式：
零调用点整类去 static、只读窄接口 + `@Provides`、@Singleton 经共享 module 的
provision 链、unscoped 纯函数通道、显式工厂/bind 委托链、dao 调用方方法参数传递。

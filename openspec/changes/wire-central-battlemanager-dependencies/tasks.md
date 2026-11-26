# Tasks：wire-central-battlemanager-dependencies（登记态，待实施）

本 change 由 `enforce-di-contract-coverage` 的实证盘点派生，按用户 2026-11-26 裁定
「另开 change 登记，不静默放过」建立。以下为待实施清单，全部未勾选。

## 0. 缺口复核（实施前重做实证）

- [ ] 0.1 复核四个持有方 `battleManager` 字段仍为零注入点（防止其它 change 已顺手接线）。
- [ ] 0.2 复核 `CentralRuntimeBootstrap` 装配段仍未给两个 battle handler 调 `configure(...)`。
- [ ] 0.3 复核运行日志里 `BATTLE_FLOW` / `BATTLE_FINISH` / `CreateBattleResponse` 仍 0 命中。

## 1. 先收口，再接线

- [ ] 1.1 把两个 `@MessageHandler` 对 `BattleManager` 的写入封装为具名顶层
  `ProcessGlobalCommand` 实现类，经 `ActorCommandSink` 投递到全局 actor 串行执行；
  下行响应（如 `FinishBattleResponse`）SHALL 在 command 内发送，保持协议时序。
- [ ] 1.2 确认 `CentralRuntimeBootstrap.close()` 的 `shutdownGraph()` 仍先于
  `battleManager.destroy()`，收口后不引入新的跨线程写。
- [ ] 1.3 SHALL NOT 恢复 `ConcurrentHashMap` / `AtomicLong`；若确有跨线程边界，
  走 command 通道收口而非并发容器兜底。

## 2. 补齐依赖注入

- [ ] 2.1 `MatchmakingService` 补 `BattleManager` 注入（构造器或显式 `configure`）。
- [ ] 2.2 `FinishBattleHandler` / `CreateBattleResponseHandler` 补注入，
  与 1.1 的 command 封装一并落地。
- [ ] 2.3 `BattleReconciliationService` 补生产注入（当前仅测试 mock）。
- [ ] 2.4 `CentralHandlerConfiguration` / `CentralRuntimeBootstrap` 装配段显式注入，
  SHALL NOT 用容器反查 / `getInstance()` / 反射字段注入。

## 3. 验证

- [ ] 3.1 补 `MatchmakingService` / 两个 handler / 对账服务的定向测试，覆盖激活后的
  建战成功 / 建战失败回滚 / FinishBattle 结算 / SS 对账差集清理。
- [ ] 3.2 真机 robot-client 全流程联调：登录 → 匹配 → 建战 → 选英雄 → 加载 →
  移动 / 技能 → 结算，抓取 `BATTLE_FLOW` / `BATTLE_FINISH` 运行日志作为实证。
- [ ] 3.3 全量 `mvn clean test` + `python scripts/ci/check_all.py` +
  `openspec validate --changes` / `--specs` + `git diff --check`。
- [ ] 3.4 本地 commit（不 push），按既有节奏待用户手动 push 后归档。

## 约束

- 本 change SHALL NOT 修改 `scripts/ci/check_di_contract_coverage.py` 的判据、
  `di_contract_allowlist.txt` 的销项结果，或 `BattleManager` 的契约声明与集合类型。
- 激活流程属重大行为变更，SHALL 单独真机验证，SHALL NOT 与契约治理混批。

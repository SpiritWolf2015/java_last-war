# Tasks（真正瘦身 / 单位对象图彻底拆分）

> 用户 2026-12-04 裁定：连续做完 B1~B4、彻底拆分、接受行为等价性风险；中途不打断询问，
> 可拆多个本地 commit，逐批验证，最后统一归档；仅本地 commit，**SHALL NOT `git push`**。
> 每批 SOP：实测 → 改代码 → 源码锁真红 → 定向测试 → 全量 `mvn test` →
> `python scripts/ci/check_all.py`（12 步）→ 本地 commit。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线（已完成）

- [x] 0.1 全库实测：`BattleSession` 289 public（179 纯委托 + 110 复杂体 / 33 gateHelper /
      28 guardVoid）；`BattleUnitCapabilitySource` 213 方法全委托回 session；`GameUnit` 等 5 类
      14 处 `BattleUnitContext` 引用；`GameUnitUtils` 1410 调用点 / 195 文件；生产 251 个
      `BattleSession` 具体类型方法名；`GuideBattleSession` 4 覆写。
- [x] 0.2 用户裁定：连续做完 B1~B4 / 彻底拆分对象图 / 接受行为等价性风险去掉门禁。
- [x] 0.3 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 2 个 spec delta / `tasks.md`；
      `openspec validate --changes` 通过。
- [x] 0.4 A 的 change 已归档并推送，本 change 独立立项，工作区干净。

## 1. B1 · 能力域承载者（早构造 + 装配 getter 延迟解引用）

- [x] 1.1 新建 5 个 GAP 承载者（`battle/world/`，各 `implements <单一窄接口>, InBattleService`）：
      `BattleEffectChainAccessImpl` / `BattleUnitSpaceLookupImpl` / `BattleGuideAccessImpl` /
      `BattleLifecycleAccessImpl` / `BattlePlayerIntentLookupImpl`（共 51 方法）；18 个纯委托方法
      复用 `BattlePartialCapabilityGatewayImpl`，余 33 个受限方法按 design「实施前实证订正」逐个改写
      （去门禁 / `addEffectsFromCfg` 反射覆写检测改 guide 标志 / 传 `this` 改 bundle / 写字段改
      service），经 `session.getXxx()` 装配 getter 延迟解引用，SHALL NOT 逐字生成。
- [x] 1.2 新建 3 个 Handle：`BattleNotifyGatewayHandle`（`BattleNotifyGateway`）、
      `BattleOutboundGatewayHandle`（`BattleOutboundGateway` 20 方法，实测无现成 `*Impl`）、
      `BattleMessageGatewayHandle`（`BattleMessageGateway`）；早构造、延迟解引用晚构造承载者/service。
- [x] 1.3 新建 `BattleCapabilityBundle`（POJO，按能力域的窄接口字段 + getter）。
- [x] 1.4 `BattleAssembler` 按 design「换源映射」把 17 个 service 构造调用点的窄接口实参从
      `unitCapabilitySource` 换成具名承载者/Handle，早构造 5 个 GAP 承载者 + 2 个 Handle + bundle
      （`BattleOutboundGateway` 并入 `BattleNotifyGatewayHandle`）；本批保留 `BattleSession` 契约方法
      保证可编译。据 B1 复核：承载者委托回根对象契约方法，装配 getter 推迟到 B3 补齐。
- [x] 1.5 源码锁真红、编译 + 定向回归 + 全量 `mvn test` + `check_all.py` 12 步；本地 commit。

## 2. B2 · 单位对象图拆分

- [x] 2.1 `GameUnit` 新增 14 个按能力域的 `private final` 窄接口字段（全部指向原
      `battleSession` 句柄）；保留 `getBattleSession()` 返回类型与全部构造签名，单位构造链零改动。
- [x] 2.2 `GameUnitUtils` 14 个 typed getter 改为「能力域字段优先 + `getBattleSession()` 兜底」
      （1410 调用点签名不变，mock 单位行为逐字不变，见 design B2 复核）。
- [x] 2.3 据 B2 复核**推迟到 B3**：删除 `BattleUnitContext.java` / `BattleUnitCapabilitySource.java`
      与重写 689 处测试桩、演进 10 个源码锁、删 `BattleSession` 契约委托壳强耦合，SHALL 同批收口。
- [x] 2.4 源码锁真红 + 全量回归 + 12 步门禁；本地 commit。

## 3. B3 · 根对象真正瘦身

- [x] 3.1 实测删除 `BattleSession` 的 198 个契约委托方法（每删一组先全库 grep 生产 + 测试调用点实证），
      收敛为 DI 根 + 生命周期 + 线程边界 + 装配 getter + 少量多态；33 处 `gateHelper.` /
      28 处 `guardVoid(` 经实证属 A1 白名单职责，据实保留（见 design「B3 实施复核」）。
- [x] 3.2 生产代码 251 个 `BattleSession` 具体类型调用点改由承载者 / 装配 getter 提供；
      `BattleAssembler` / `BattleSessionRuntimeFactory` / `BattleCombatAppService` 等逐批换源。
- [x] 3.3 `GuideBattleSession` 的 `supportsGuideBattleSpecialization` 由
      `BattleGuideAccessImpl` 的 guide 标志承接，3 个生命周期钩子保留。
- [x] 3.4 源码锁真红 + 全量回归 + 12 步门禁；`BattleSession` 有效行显著下降；本地 commit。

## 4. B4 · 多态、测试收尾与归档

- [x] 4.1 演进锁定旧写法的源码锁（回添 `BattleUnitContext` / 万能转发类 / 契约委托壳即 FAIL），
      测试桩与断言按新对象图收敛，SHALL NOT 降低断言强度。
- [x] 4.2 全量 `mvn test`（8 模块）+ `python scripts/ci/check_all.py` 12 步 +
      `openspec validate --changes` 全部通过；记录命令 / exit code / 用例数 / commit hash。
- [x] 4.3 逐条勾齐本 tasks.md，核对 scenario → 测试 → 验收项可追溯、无孤儿测试。
- [x] 4.4 纯 Java 结构重构、不涉及 C++ 语义变更，按 `移植文档沉淀规则.md` 第 4 节
      **不同步**对应服务器知识库，归档说明中注明理由与已接受的行为等价性风险。
- [x] 4.5 `openspec` 归档：同步 delta spec 到主 spec（`battle-session-real-slimming` 新建、
      `battle-session-capability-chain-decoupling` 演进）、归档 change 目录、本地 commit（不 push）。

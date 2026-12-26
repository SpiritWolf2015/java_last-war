# Design

## Context

`introduce-thread-dispatch-route-enum` 归档时保留双轨 API 以降低单批 diff：5 处命令通道骨架新增 `submit(route, cmd)` / `offerCommand(route, cmd)` 重载、旧重载留作委托目标；24 个投递点因 7 个源码语义锁锁定字符串形态（如 `commandSink.accept(new XxxCommand(`、`commandSink.submit(new XxxCommand(`）而只加 `@ThreadDispatch` 声明注释。第 13 步门禁按原始文本识别 `ThreadDispatchRoute.X` 标记，注释与实参两种形态均合规。

## Goals / Non-Goals

**Goals**：24 处投递点改走带方向实参；可删的旧重载全部删除；框架接口方法保留为注明「兼容桥接」的单行委托；12 个测试文件同步；`check_all.py` 全 14 步与全库测试保持绿。

**Non-Goals**：不改方向枚举取值、不改 `@MessageHandler.dispatch()` 桥接、不改基线 8 条与 `<calls>` 计数、不启动 common 9 / robot-client 7 的框架线程模型收敛改写（按归档说明另开 change）。

## Decisions

### D1 单轨目标态按「自造重载」与「框架契约」二分

自造旧重载（5 个骨架 + `ActorCommandSink.accept(route,...)` / `CentralActorExecutor.execute(route,...)` 的旧签名）SHALL 删除或改为唯一签名；`Consumer<Runnable>.accept(Runnable)` 与 `Executor.execute(Runnable)` 是 JDK 接口契约，删除会破坏 `CentralActorExecutor` 构造与 8 处异步任务执行器用法，SHALL 保留并注明「兼容桥接」，业务代码 SHALL NOT 直接调用。

### D2 方向声明从注释升级为实参

`commandSink.submit(ThreadDispatchRoute.X, new XxxCommand(...))` 形态可编译校验，优于注释标记；`ThreadDispatchRoute` 已在 `common/actor/`，各模块可见。central 侧 handler 的 `commandSink` 字段为 `Consumer<Runnable>`，SHALL 收敛为方向感知的窄接口 / 具体类后再传实参，测试桩同步构造。

### D3 语义锁只换形态、不换语义

7 个语义锁断言的字符串换成新形态（含枚举值），`assertFalse(..., "ConcurrentHashMap")` 等判据不变；5 个行为测试桩改为对新重载打桩 / 捕获，保留「命令在 owner 线程执行」的原始断言。

### D4 遵守 H2/H3 与规模限制

不改任何命令实现类；不引入 lambda / 方法引用 / 匿名类 / switch；`src/test` 保持豁免但本轮不新增违规形态。`BattleSession` 只保留门禁与单行委托（A1）。

### D5 分批顺序与发布方式

balance → central → common/scene 骨架 → 语义锁真红 / 最终回归 → 同步主 spec → 归档。每批独立跑门禁与定向测试、单独本地 commit（不 push）。删除重载属 P1 结构变更，`HOTSWAP_PATCH_MODE=1` 下 SHALL 被 `check_hotswap_structural_diff.py` 阻断，本次发布走停服更新。

## Architecture Principles Compliance

1. SRP / OCP / LSP / DIP / ISP：投递 API 单轨后职责更单一；命令实现类零改动，替换性不变；handler 依赖方向感知窄接口而非具体 actor 运行时。
2. LoD / CARP：方向是实参元数据，不新增类层次；业务 service 不读 handler 注解。
3. A1：`BattleSession` 仍只做门禁与单行委托，不承载新业务逻辑。
4. A2 / A3 / A4：不新增 Spring 容器注解 / getInstance()；不起新虚拟线程；不加静态兜底。
5. A5：方向仍参与 `(方向, 命名空间, msgId)` 唯一归属，不用首个认领者责任链。
6. A6 / A7 / A8 / A9：不涉及 C++ 语义、战斗内 ID、线格式与只读外部源码。
7. A10：新增 / 修改代码一文件一主体，无 lambda / 方法引用 / 匿名类 / switch 语法；改动文件均在 2000 / 200 有效行内。
8. 检查项 20 / J1~J10：方向枚举不属 J1 常量判据；不新增跨族依赖，`refs=155` 不变。

# no-static-layer-methods Specification

## Purpose

把「四层作用域内的实例由编译期 DI 图构造并注入」固化为可判定契约：
`InBattle*` / `Process*` / `TcpSession*` 的 controller / service / dao 类
SHALL NOT 用 `static` 方法跳过 DI，由全库纯全量硬门禁强制，防止
C++ 移植过程中「贫血化 / dao 具名入口」改造回潮为静态入口。

## Requirements

### Requirement: 四层类 SHALL NOT 声明 static 方法

`InBattle*` / `Process*` / `TcpSession*` 的 controller / service / dao 类
SHALL NOT 声明 `static` 方法（`static` 字段 / `static final` 常量由 J1 管，
`static` 嵌套类型由 H1 管，不在判定面）；作用域内实例 SHALL 由编译期 DI 图
构造并经构造器注入，调用方 SHALL 持有注入的实例，SHALL NOT 把调用点改成
`ClassName.method(...)` 静态形式。

#### Scenario: S1 全库四层 static 方法 SHALL 归零

- **WHEN** 运行 `check_static_layer_methods.py`（`check_all.py` 第 19 步）扫描 8 个模块 `src/main/java`
- **THEN** 九类契约的 `static` 方法命中数 SHALL 为 0，`mode=full` 且 `violations=0`；
  判据按 `implements` 识别契约、`STATIC_METHOD_RE` 检出方法声明，注释与字符串字面量 SHALL NOT 误计入

### Requirement: 第 19 步 SHALL 为无基线的纯全量硬门禁

`check_static_layer_methods.py` SHALL 对任何命中直接报 `VIOLATION STATIC_LAYER_METHODS`
并以非零码阻断；SHALL NOT 读取基线文件、SHALL NOT 保留 `STALE` / 计数比对等销项分支、
SHALL NOT 提供可扩充豁免清单。`--self-test` 与 `StaticLayerMethodContractTest`
SHALL 锁定判据、无基线形态、具名真红与第 19 步执行点。

#### Scenario: S2 纯全量形态 SHALL 可回归

- **WHEN** 回添任一已销项的 `static` 方法、新增四层类的 `static` 方法、
  回添基线文件 / `load_allowlist` / 销项分支，或删除 `--self-test` 具名真红
- **THEN** 第 19 步 / `StaticLayerMethodContractTest` / `--self-test` SHALL FAIL，
  实例方法 + DI 注入与无基线形态恢复后 GREEN
- **AND THEN** 其余 18 步门禁与全库测试 SHALL 保持绿

### Requirement: 执行点 SHALL 挂到产物注入与评审维度

判据规则 SHALL 注入 `openspec/config.yaml`，`change-review.js` SHALL 有
`no-static-layer-methods` 评审维度，四个 agent 检查表与
`.codebuddy/rules/BattleSession拆分开发规则.md` 第 11 节 SHALL 记载该约束，
`check_all.py` 第 19 步 SHALL 唯一。

#### Scenario: S3 执行点缺失 SHALL 被检出

- **WHEN** 移除任一执行点或把第 19 步改成空实现
- **THEN** `StaticLayerMethodContractTest` 的源码语义锁 SHALL FAIL，恢复后 GREEN

# startup-cli-options Specification

## Purpose
定义服务器进程启动参数的可观察解析契约：部署形态由命令行选项显式选择并兼容既有的 `--mode=ALL_IN_ONE` 等号形式，无参数时用明确默认值，非法值显式失败；进程入口提供自描述的 help / version；解析工作由成熟声明式解析器承担而非手写字符串扫描。

## Requirements

### Requirement: 启动参数 SHALL 由声明式 CLI 解析器解析并保持既有部署形态契约

`common` 模块 SHALL 通过依赖管理引入 Picocli 4.7.7；`DeploymentModeFactory.resolveMode(String[])` SHALL 使用声明式 `@Command` / `@Option` 解析启动参数，SHALL NOT 再手写 `--mode=` 前缀扫描。`--mode=ALL_IN_ONE` 等号形式 SHALL 解析为 ALL_IN_ONE；`--mode ALL_IN_ONE` 空格形式与 `-m ALL_IN_ONE` 短选项 SHALL 同样解析为 ALL_IN_ONE；`--mode=CLUSTER` 与 `--mode CLUSTER` SHALL 解析为 CLUSTER；无参数 SHALL 默认 ALL_IN_ONE；非法形态值 SHALL 显式抛 `IllegalArgumentException`，SHALL NOT 静默降级到默认形态。

#### Scenario: S1 等号形式与无参默认值保持不变

- **WHEN** 分别以 `--mode=ALL_IN_ONE`、`--mode=CLUSTER`、空参数数组调用 `resolveMode`
- **THEN** 依次返回 ALL_IN_ONE、CLUSTER、ALL_IN_ONE
- **AND** 不抛异常

#### Scenario: S2 空格形式与短选项可用

- **WHEN** 分别以 `--mode ALL_IN_ONE`、`--mode CLUSTER`、`-m CLUSTER` 调用 `resolveMode`
- **THEN** 依次返回 ALL_IN_ONE、CLUSTER、CLUSTER

#### Scenario: S3 非法形态值显式失败

- **WHEN** 以 `--mode=BOGUS` 调用 `resolveMode`
- **THEN** SHALL 抛 `IllegalArgumentException`
- **AND** SHALL NOT 返回 ALL_IN_ONE 或 CLUSTER

### Requirement: 进程入口 SHALL 提供自描述的 help 与 version

每个带手写 `main()` 的服务器模块 SHALL 在启动服务之前处理 `--help` / `-h` 与 `--version` / `-V`：命中时 SHALL 向标准输出打印 usage 或版本信息并直接返回，SHALL NOT 启动 Netty 监听、SHALL NOT 注册 Nacos、SHALL NOT 创建数据目录；未命中时正常继续启动链路。help 与 version 文本 SHALL 为英文运行时输出。

#### Scenario: S4 help 与 version 短路且不启动服务

- **WHEN** 分别以 `--help`、`-h`、`--version`、`-V` 调用入口门面的处理方法
- **THEN** SHALL 返回 true 并向标准输出打印非空的 usage 或版本文本
- **AND** 以常规形态参数调用时 SHALL 返回 false

#### Scenario: S5 七个手写 main 统一接入

- **WHEN** 检查 login-server / gate-server / scene-server / central-server / balance-server / robot-client / all-in-one 的 `main()`
- **THEN** 每个 SHALL 在解析部署形态之前调用同一个入口门面处理 help / version
- **AND** 启动链路其余部分保持不变

### Requirement: 新增进程级类 SHALL 恰好声明一个层次契约且保持热更友好形态

新增的启动参数载体 SHALL 声明 `ProcessPojo`，新增的入口门面 SHALL 声明 `ProcessController`；二者 SHALL 各自为单个顶层类型，SHALL NOT 混用 `InBattle*` / `TcpSession*` 契约，SHALL NOT 引入嵌套类型、匿名内部类、lambda、方法引用或 enum-switch。

#### Scenario: S6 四层契约门禁与热更形态门禁通过

- **WHEN** 运行 `CommonLayerContractTest` 与 `python scripts/ci/check_hotswap_shape.py`
- **THEN** 新增类恰好一个契约、作用域不混用、依赖单向，且热更形态零违规

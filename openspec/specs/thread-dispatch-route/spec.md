# thread-dispatch-route Specification

## Purpose

把「跨线程命令投递显式声明通信方向、方向按作用域对命名、方向与作用域判定交叉校验且唯一归属」固化为可判定的行为契约，使投递入口的线程来源与目标不再依赖自然语言说明。

## Requirements

### Requirement: 跨线程投递 SHALL 显式声明通信方向

每一个跨线程命令投递点 SHALL 声明一个通信方向，方向 SHALL 表达「发起方作用域 → 接收方作用域」，SHALL NOT 以具体线程实现名命名；未声明方向的投递点 SHALL 被静态门禁拦截。

#### Scenario: S1 方向声明与作用域交叉校验 SHALL 可判定

- **WHEN** 扫描 8 个模块 `src/main/java` 的投递调用点，并复核方向声明与按模块/包路径判定的发起方作用域
- **THEN** 每个投递点 SHALL 有且仅有一个方向声明，方向取值 SHALL 属于按三作用域契约族定义的「作用域对」集合，声明的发起方作用域 SHALL 与 `scope_of()` 判定一致
- **AND THEN** 新增一处未声明方向的投递点或把方向改成与作用域不符的取值 SHALL 报违规并以非零码退出，字节级恢复后 GREEN

### Requirement: 方向 SHALL 按唯一归属判定且 SHALL NOT 由首个认领者接管

同一「方向 + 命令类型」的投递 SHALL 有唯一归属入口；出现两个及以上投递点声明同一方向且携带同一命令类型时 SHALL 报歧义并拒绝投递，SHALL NOT 静默挑一个或按注册顺序让首个认领者生效。

#### Scenario: S2 重复方向与歧义 SHALL 被拦截

- **WHEN** 在两处投递点声明同一方向并投递同一命令类型，或删除一处已登记的方向声明
- **THEN** 前者 SHALL 报方向重复违规，后者 SHALL 报未声明方向违规；两者均 SHALL 以非零码退出且 SHALL NOT 通过追加基线条目放行

### Requirement: 消息处理器 SHALL 桥接方向元数据而非仅靠注解存在

消息处理器的方向注解 SHALL 由注册表解析桥接成可判定的元数据并参与归属判定，SHALL NOT 出现「注解已声明但注册表仍回退默认值」的脱节；方向枚举 SHALL NOT 与网络对端命名空间混用。

#### Scenario: S3 注解桥接 SHALL 可回归

- **WHEN** 复核消息处理器注解元素、注册表的解析桥接与方向元数据的使用点
- **THEN** 声明的方向 SHALL 与注册表解析结果一致，未声明时 SHALL 回退到显式的默认方向且 SHALL 被冲突检测发现
- **AND THEN** 移除桥接逻辑或把方向枚举与网络对端枚举合并 SHALL 令语义锁测试 FAIL，字节级恢复后 GREEN

### Requirement: 规则 SHALL 有强制执行点而非只留在文档

本契约 SHALL 至少挂到 `check_all.py`、`openspec/config.yaml` 的 context / rules、`.codebuddy/workflows/change-review.js` 评审维度、四个只读评审 agent 检查表与新增源码语义锁，SHALL NOT 只留在规范文档里。

#### Scenario: S4 注入点缺失 SHALL 被检出

- **WHEN** 移除 `config.yaml` 的规则注入、删掉 `check_all.py` 的投递判据步骤或删掉新增语义锁
- **THEN** SHALL 分别报注入点缺失 / 步骤缺失 / 语义锁失败并 FAIL；`openspec validate --changes` 与 `openspec validate --specs` SHALL 通过

### Requirement: 投递 API SHALL 单轨且旧重载 SHALL 退场

每一个跨线程投递 API SHALL 只保留一个带方向实参的签名，旧的无方向重载 SHALL 删除；JDK 框架接口强制的方法 SHALL 保留为注明兼容桥接的单行委托，业务代码 SHALL NOT 直接调用。删除重载 SHALL 不改变命令实现类、消息 ID 与协议线格式。

#### Scenario: S5 双轨退场 SHALL 可回归

- **WHEN** 全库复核投递 API 的签名集合与投递点实参，并删除任一仍被业务代码直接调用的旧重载
- **THEN** 每个自造投递 API SHALL 只有带方向签名，24 处存量投递点 SHALL 携方向实参；删除仍被调用的重载 SHALL 令编译或源码语义锁 FAIL，恢复后 GREEN
- **AND THEN** 第 13 步门禁与 8 条投递基线计数 SHALL 保持不变，`check_all.py` 全 14 步 SHALL 通过

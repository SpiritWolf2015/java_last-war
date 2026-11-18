# duplicate-class-name-governance Specification

## Purpose
TBD - created by archiving change resolve-duplicate-class-names. Update Purpose after archive.
## Requirements
### Requirement: 冗余同名类的判定与删除流程

判定某个同名类为「可删除的冗余实现」SHALL 同时满足：外部 import 引用数为 0、
无 @Component / @Service / @Repository / @Configuration 等 Spring 注解、
且全库字符串级核查未发现反射或配置引用。删除前 SHALL 完成上述核查，
任一维度不通过 SHALL NOT 删除。

#### Scenario: 四维核查通过后才删除

- **WHEN** 拟删除某同名类
- **THEN** SHALL 依次核查 import 引用、Spring 注解、反射调用（Class.forName 等）、
  字符串形式的类名引用，四维全部为 0 才允许删除

#### Scenario: 带 Spring 注解的同名类不得删除

- **WHEN** 某同名类带有 @Component 等 Spring 注解
- **THEN** SHALL 视为运行时活跃组件，SHALL NOT 仅因 import 引用数为 0 而删除

#### Scenario: 删除后验证

- **WHEN** 一批冗余同名类被删除
- **THEN** SHALL 执行全模块编译与全模块测试，两者均通过才算完成

### Requirement: 同名类不得用简单名 import

同一文件需要混用同名类时 SHALL 保留全限定名；自动清理工具
SHALL 检测到同名类冲突时放弃「内联全限定类名改 import」并回退为折行。

#### Scenario: 清理工具遇同名类冲突

- **WHEN** format-utils-shorten-fqn.py 处理的行涉及与文件中已有 import 同名的类
- **THEN** SHALL 跳过该类、保持全限定名，并在输出中报告，SHALL NOT 生成会导致类型歧义的 import

#### Scenario: 混用同名类的文件

- **WHEN** 某文件同时引用 annotation.MessageHandler 与 serializer 包的同名类
- **THEN** 至少一侧 SHALL 保留全限定名，行宽超标时 SHALL 用折行而非 import 缩短

### Requirement: 权威实现清单必须可查

对保留的同名类，SHALL 在规范文档中记录「权威实现」清单（哪个包是框架实际使用的），
SHALL NOT 让使用者靠猜。

#### Scenario: 新增同名类时

- **WHEN** 新增一个与既有类同名的类
- **THEN** SHALL 在规范文档的权威实现清单中登记，并说明与既有类的语义区别

### Requirement: JPA 实体与 Spring bean 的同名消歧

同名类在**运行时注册层面**也会冲突，治理 SHALL 覆盖这一层而不仅判定「类是否冗余」：同一持久化单元内的 `@Entity` SHALL 显式指定 `name`；同名 Spring bean SHALL 显式指定 bean 名；语义不等价不等于无限期保留，经四维核查确认零生产调用且 C++ 侧无对应原件的一侧 SHALL 按死代码删除流程处理。

#### Scenario: JPA 实体名唯一

- **WHEN** 同一持久化单元内出现两个短名相同的 `@Entity`
- **THEN** SHALL 为保留侧显式指定 `@Entity(name = ...)`，SHALL NOT 依赖默认实体名；
  若另一侧零引用，SHALL 删除另一侧而不是让两份共存

#### Scenario: 同名 entity 映射同一张表

- **WHEN** 两份 `@Entity` 的 `@Table` 指向同一张表且字段结构不同
- **THEN** SHALL 收敛为一份，SHALL NOT 让两份同时注册（否则任一处持久化操作都可能选错实体，行为静默不一致）

#### Scenario: 同名 Spring bean 显式命名

- **WHEN** 两个同名类都被 `@Component` / `@Service` 等注册为 Spring bean，且可能被同一上下文扫描
- **THEN** 两侧 SHALL 显式指定不同的 bean 名（项目惯例为模块前缀，如 `central-` / `balance-` / `scene`），
  SHALL NOT 依赖默认 bean 名

#### Scenario: 语义不等价的同名类不得互相替换

- **WHEN** 两个同名类的能力不同
- **THEN** SHALL 判定为语义不等价、SHALL NOT 互相替换；两侧均有活跃生产调用时 SHALL 都保留并在权威实现清单中标注差异
- **AND** 若其中一侧经四维核查（import / Spring 注解 / 全限定名与反射 / 同包与跨模块同包）确认零生产调用、且 C++ 侧无对应原件，SHALL 连同仅服务于它的测试一并删除，SHALL NOT 以「语义不等价」为由无限期保留

### Requirement: 聚合场景下同类型多实例依赖必须按名限定

注入方 SHALL 用 `@Qualifier` 指定目标 bean 名：当多个模块的配置类定义了**同类型的多个 bean**
（如各服务角色专属的 `ServerConnectionManager`）时，SHALL NOT 依赖按类型自动解析；
新增加入聚合容器（all-in-one）的模块 SHALL 检查其注入点是否已按名限定。

#### Scenario: 按类型注入遇到多个同类型 bean

- **WHEN** 同一 Spring 容器内存在多个同类型 bean（如 scene / gate / central 三个连接管理器）
- **THEN** 注入方 SHALL 用 `@Qualifier` 指向本角色的 bean 名，
  SHALL NOT 使用 `@Primary` 掩盖歧义（会让其它注入点静默取到错误角色的实例）

#### Scenario: 独立部署与聚合部署行为一致

- **WHEN** 某注入点加了 `@Qualifier`
- **THEN** 独立部署（该 bean 唯一）与 all-in-one 聚合部署（多个同类型 bean）SHALL 都能正确解析，
  且解析到的实例角色与模块归属一致

#### Scenario: bean 歧义的验收方式

- **WHEN** 修复 bean 歧义类缺陷
- **THEN** SHALL 以真实启动聚合应用作为验收，SHALL NOT 仅以全模块单测通过作为完成依据
  （单测无法覆盖容器启动期的按类型解析歧义）


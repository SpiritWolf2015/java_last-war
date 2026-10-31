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


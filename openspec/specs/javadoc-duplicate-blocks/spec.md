# javadoc-duplicate-blocks Specification

## Purpose
TBD - created by archiving change merge-duplicated-javadoc-blocks. Update Purpose after archive.
## Requirements
### Requirement: 同一声明前 SHALL 只保留一个 Javadoc 块

类、接口、枚举、方法与字段的声明前 SHALL 至多存在一个紧邻的 Javadoc 块；
历史遗留的多个紧邻块 SHALL 合并为一个，SHALL NOT 保留不生效的前置块。

#### Scenario: 新增 Javadoc 时已存在旧块

- **WHEN** 给已有 Javadoc 的声明补充更详细的说明
- **THEN** SHALL 修改/扩充原有块
- **AND** SHALL NOT 在旧块之前或之后新增第二个块

### Requirement: 合并重复 Javadoc SHALL 保留有效信息且冲突以新版本为准

合并相邻 Javadoc 块时 SHALL 以较新的详细版为主体，SHALL 把旧版中独有且仍有效的信息并入；
旧版与新版冲突的描述 SHALL 以新版为准，并在变更记录中注明判断依据；
SHALL NOT 因合并而删除 `@Deprecated` 等语义标签的说明。

#### Scenario: 合并类注释

- **WHEN** 类声明前存在「简要旧版 + 详细新版」两个块
- **THEN** SHALL 合并为一个块，保留类职责与新增的约束说明
- **AND** 过期描述（如已改变的生命周期语义）SHALL NOT 保留

#### Scenario: 合并弃用方法的注释

- **WHEN** 被合并的声明带 `@Deprecated`
- **THEN** 合并后的块 SHALL 仍说明弃用原因与替代方案

#### Scenario: 验收

- **WHEN** 全部重复块合并完成
- **THEN** 复扫 SHALL 得到紧邻重复 Javadoc 块 = 0
- **AND** 全量 `mvn test` SHALL 通过
- **AND** SHALL NOT 改动代码、注解与字符串字面量


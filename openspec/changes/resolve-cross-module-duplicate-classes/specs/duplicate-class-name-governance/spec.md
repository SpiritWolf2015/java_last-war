## ADDED Requirements

### Requirement: JPA 实体与 Spring bean 的同名消歧

同名类在**运行时注册层面**也会冲突，治理 SHALL 覆盖这一层而不仅判定「类是否冗余」：
同一持久化单元内的 `@Entity` SHALL 显式指定 `name`；同名 Spring bean SHALL 显式指定 bean 名。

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

- **WHEN** 两个同名类的能力不同（如一个带 `distanceTo`/`getDirection` 行为、另一个是 lombok 纯 DTO）
- **THEN** SHALL 判定为语义不等价、两侧都保留，SHALL NOT 以「重复」为由删除或互相替换，
  并 SHALL 在权威实现清单中标注差异

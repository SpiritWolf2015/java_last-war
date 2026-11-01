## ADDED Requirements

### Requirement: 配置下发的编解码 SHALL 以字段名为契约，SHALL NOT 依赖 C++ struct 的字节 offset
配置在 CS 与 SS 之间的编解码 SHALL 基于字段名（共享 POJO / msgpack），SHALL NOT 通过手工计算结构体偏移读写字段。

#### Scenario: 使用共享 POJO 编解码
- **WHEN** 一条表配置从 CentralServer 下发到 SceneServer
- **THEN** 两侧 SHALL 使用同一份共享 POJO 编解码
- **AND** SHALL NOT 依赖 `sizeof` 或字段偏移量

#### Scenario: 偏移错位必须可被测试发现
- **WHEN** 配置的字段布局发生变化或有新增字段
- **THEN** 解码侧 SHALL NOT 静默读成错误字段
- **AND** 字段语义 SHALL 由单测锁定（构造样例字节并断言关键字段取值）

#### Scenario: 不得因为「C++ 是这么排的」回到手工偏移
- **WHEN** 需要新增或修正一个配置字段
- **THEN** SHALL 通过字段名扩展共享 POJO
- **AND** SHALL NOT 重新引入按字节偏移读写配置的实现

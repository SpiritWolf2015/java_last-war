# comment-encoding Specification

## Purpose
TBD - created by archiving change fix-gbk-mojibake-comments. Update Purpose after archive.
## Requirements
### Requirement: 源码注释 SHALL NOT 存在编码损坏导致的乱码

Java 源码注释 SHALL 为可读的简体中文（或按规则保留的英文技术标识），SHALL NOT 出现
因编码损坏产生的乱码串（如 UTF-8 中文被按 GBK 解码后存回的「浣跨敤铏氭嫙绾跨▼」之类）。

#### Scenario: 提交前自检

- **WHEN** 新增或修改注释并保存文件
- **THEN** 文件 SHALL 以 UTF-8 保存
- **AND** 注释 SHALL NOT 出现双重编码乱码字符

### Requirement: 双重编码乱码 SHALL 按可逆方式还原，不可逆部分 SHALL 人工补齐并记录

修复历史遗留的乱码注释时 SHALL 先做可逆还原（按 GBK 编码回字节再以 UTF-8 解码），
SHALL 先产出 OLD / NEW 预览并逐行核对；还原结果 SHALL NOT 引入 Latin 扩展字符等非法产出。
对因字节丢失而不可逆的残留 SHALL 按上下文人工补齐，SHALL NOT 猜测性改写语义。

#### Scenario: 可逆还原

- **WHEN** 一行注释按 GBK 编码回字节后能以 UTF-8 解码出可读中文
- **THEN** SHALL 用还原结果替换原文
- **AND** SHALL 只改注释文本，SHALL NOT 改动代码与字符串字面量

#### Scenario: 不可逆残留

- **WHEN** 还原后仍残留无法反向映射的乱码字符
- **THEN** SHALL 依据该行代码的上下文补齐为正确中文
- **AND** 语义无法确认的部分 SHALL 保留原文并登记为【待确认】

#### Scenario: 修复后的验收

- **WHEN** 一批文件完成乱码修复
- **THEN** 复扫 SHALL 得到命中乱码模式的注释行 = 0
- **AND** 全量 `mvn test` SHALL 通过
- **AND** SHALL NOT 改变文件编码与行尾


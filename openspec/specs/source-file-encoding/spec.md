# source-file-encoding Specification

## Purpose
TBD - created by archiving change normalize-source-file-encoding. Update Purpose after archive.
## Requirements
### Requirement: 源码与配置文件 SHALL 为 UTF-8 无 BOM

工程内源码与配置文件 SHALL 以 UTF-8 无 BOM 保存，SHALL NOT 出现 UTF-8 BOM、UTF-16 / UTF-32 或 GBK 编码。

覆盖范围：`.java`、`.sh`、`.bash`、`.ps1`、`.psm1`、`.psd1`、`.xml`、`.yml`、`.yaml`、`.properties`、
`.json`、`.proto`、`.sql`、`.md`、`.bat`、`.cmd`、`Dockerfile` 等文本文件。

“UTF-16 / UTF-32” 包含其 BOM 形态与无 BOM 但含 NUL 字节的形态。

#### Scenario: 新增文件

- **WHEN** 新增一个上述类型的文件
- **THEN** 文件 SHALL 以 UTF-8 无 BOM 保存
- **AND** SHALL NOT 用会静默加 BOM 的编辑器（如记事本另存）保存

#### Scenario: 修改已有文件

- **WHEN** 修改一个已有文本文件
- **THEN** 保存后 SHALL 仍是 UTF-8 无 BOM
- **AND** SHALL NOT 因编辑器设置把文件改成 GBK 或加上 BOM

### Requirement: 编码转换 SHALL 只改编码并保持行尾与内容等价

把不合规文件转为 UTF-8 无 BOM 时 SHALL 只改变编码，SHALL NOT 改动任何内容字节，
SHALL 保持原行尾（CRLF 仍 CRLF、LF 仍 LF），转换后 SHALL 用 `git diff` 确认无内容增删。

#### Scenario: 去掉 UTF-8 BOM

- **WHEN** 文件以 `EF BB BF` 开头
- **THEN** SHALL 删除这三个字节后原样写回
- **AND** 行尾与内容 SHALL 完全不变

#### Scenario: GBK 转 UTF-8

- **WHEN** 文件无法按 UTF-8 解码但可按 GBK 解码
- **THEN** SHALL 按 GBK 解码后以 UTF-8 无 BOM 写回
- **AND** `git diff` SHALL NOT 显示与编码无关的内容改动

### Requirement: 普查 SHALL 覆盖约定的文件类型并排除生成产物

编码普查 SHALL 覆盖 `.java` 与 shell / PowerShell 脚本及 xml / yml 等配置文件，
SHALL 排除 `target/`、`generated-sources/`、`.git/` 与二进制资源；
普查结果 SHALL 记录基线（文件数与违规数）并写入 change 供后续比对。

#### Scenario: 执行普查

- **WHEN** 按规则第 5 节的脚本扫描工程
- **THEN** SHALL 输出每个不合规文件及其类型（BOM / UTF-16 / GBK）
- **AND** SHALL 记录本次基线的文件总数与违规数

#### Scenario: PowerShell 脚本的编码与内容

- **WHEN** 新增或修改 `.ps1` / `.psm1` / `.psd1`
- **THEN** SHALL 为 UTF-8 无 BOM，SHALL NOT 用带 BOM 绕过
- **AND** 脚本内容 SHALL 保持 ASCII（注释与输出用英文）
- **AND** 确有中文需求时 SHALL 改用 PowerShell 7+（`pwsh`）执行并在脚本头注明（5.1 按 ANSI 解码会乱码）


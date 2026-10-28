## Why

新规则 `.codebuddy/rules/源码与配置文件编码规则.md` 要求：Java、Linux shell、Windows PowerShell 源码，
以及 xml / yml 等配置文件一律为 **UTF-8 无 BOM**。规则落地前必须先摸清现状——否则「合规」只是口号。

编码不一致在本工程已有实际代价：
1. **UTF-16 / NUL 让 git 把文件判为二进制**：`scene-server/.../attribute/AttributeCalculator.java` 曾因一个 NUL 字节，
   `git diff` 只显示 `Bin 12061 -> 12068`，评审时看不到任何内容，直到本轮注释清理才发现并清掉。
2. **GBK / 双重编码让注释不可读**：`fix-gbk-mojibake-comments` 修掉的 62 个文件 277 行乱码，
   根因就是 UTF-8 中文被按 GBK 解码后存回——一旦文件编码不统一，这种损坏会在跨机器协作中再次发生。
3. **BOM 破坏解析**：UTF-8 BOM 会让 shell 的 shebang 失效、让 YAML / properties 首字段变成 `\uFEFFxxx`、
   让 Java 源文件首字符异常。

## What Changes

- **全库普查**：扫描工程内 1606 个受规则约束的文本文件，判定编码形态（UTF-8 无 BOM / UTF-8 带 BOM /
  UTF-16 / GBK / 其它）。扫描范围含 `src/main`、`src/test`、`scripts/`、`docs/`、各模块 `pom.xml` 与 `application*.yml`；
  排除 `target/`、`generated-sources/`、`.git/` 与二进制资源。
- **修复**：把不合规文件转为 UTF-8 无 BOM（保持行尾与内容字节级等价）。
  **本次实测结果为 0 处违规，无需转换**，本 change 的产出是「规则 + 基线数据 + 防回归检查方法」。
- **固化防回归**：把检查脚本与 MR 门禁项写入规则文件，后续按同一口径复扫。

扫描基线（2026-10-28）：

| 类型 | 文件数 | 不合规 |
|---|---|---|
| `.java` | 855 | 0 |
| `.md` | 554 | 0 |
| `.xml` | 68 | 0 |
| `.yaml` + `.yml` | 66 | 0 |
| `.proto` | 26 | 0 |
| `.bat` | 21 | 0 |
| `.sh` | 5 | 0 |
| `.ps1` | 2 | 0 |
| `.sql` / `.json` / `.js` / `.html` / `.txt` / `Dockerfile` | 9 | 0 |
| **合计** | **1606** | **0** |

其中含非 ASCII（中文）的脚本/配置共 8 个（`all-in-one/test-startup.ps1`、`scripts/**/*.bat`、
`docs/thread/sceneVirtualThread/test_virtual_threads.sh`、`scripts/docker/Dockerfile`），已逐个确认是 UTF-8 无 BOM。

## Capabilities

### New Capabilities

- `source-file-encoding`：工程内源码与配置文件（`.java` / `.sh` / `.ps1` / `.xml` / `.yml` 等）
  SHALL 为 UTF-8 无 BOM；普查口径、不合规时的转换方式与防回归检查项。

### Modified Capabilities

（无。）

## Impact

- 规则文件：新增 `.codebuddy/rules/源码与配置文件编码规则.md`。
- 代码与配置：**本次 0 处改动**（扫描结果全部合规），因此无编译/测试风险，也无需回归。
- 后续若扫描出违规，转换 SHALL 只改编码、不改内容，并按「保持行尾」要求逐文件 `git diff` 复核；
  涉及 `.java` 的批次 SHALL 跑 `mvn -pl <模块> -am test`，收尾全量 `mvn test`。
- **PowerShell 口径（已确认本机环境）**：本机为 Windows PowerShell **5.1**（`5.1.26100.9711`），未安装 pwsh 7+；
  且 `.ps1` 扩展名两代通用，并非 7+ 专用。按「一律 UTF-8 无 BOM」执行，**不再允许用 BOM 绕过**：
  改为要求 `.ps1` 脚本内容保持 ASCII（注释与输出用英文），确有中文需求时改用 PowerShell 7+ 执行。
- 据此修复 `all-in-one/test-startup.ps1` 的 4 行中文注释为英文（该文件输出原本就是英文），
  使其在 5.1 下也不会乱码；`all-in-one/start-dev.ps1` 本就无中文，不动。

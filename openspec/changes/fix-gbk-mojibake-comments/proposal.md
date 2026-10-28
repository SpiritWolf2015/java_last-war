## Why

源码注释里有一批**双重编码乱码**：UTF-8 的中文被按 GBK 解码后再以 UTF-8 存回，字符变成
「浣跨敤铏氭嫙绾跨▼澶勭悊妗嗘灦」这类不可读串（原意：使用虚拟线程处理框架）。
实测 **62 个文件、277 行注释**命中该模式（`*.encode('gbk').decode('utf-8')` 可逆还原），
集中在 `scene-server/.../ai/robot/`（行为树条件/动作类，约 50 个文件）与
`balance-server` / `central-server` / `common` 的少量 handler。

影响不只是难看：
1. **不可检索**：按中文关键字 grep 注释时命中不到这些行，移植考古会漏掉行为树条件的语义说明。
2. **不可读**：新接手的人只能看代码猜，`RobotAiConfigManager`（14 行乱码）这类配置语义注释全废。
3. **与本次规则冲突**：`.codebuddy/rules/Java注释与日志语言规则.md` 要求注释是可读的简体中文，乱码不算。

成因判定：文件曾被以错误编码读写一次（UTF-8 字节当 GBK 解码），属**编码损坏**，
与 `normalize-java-comments-to-chinese` 的翻译工作不同源，故单开本 change。

## What Changes

- 对命中行做**可逆还原**：把注释文本按 GBK 编码回字节、再以 UTF-8 解码（逐非 ASCII 块贪心最长匹配，
  避免误伤同行的正常中文）。
- 还原后**逐行人工复核**：约 108 行仍残留个别乱码字（原字节在双重编码时丢失/被替换，不可逆），
  按上下文补齐为正确中文（例如「妫查」→「检查」、「鑷韬」→「自身」）。
- **只改注释**：不碰代码、字符串字面量、日志消息；不改文件编码（保持 UTF-8）与行尾。
- 无法确认语义的残留字符 SHALL 在注释里保留原样并列入【待确认】，SHALL NOT 猜测性改写语义。

## Capabilities

### New Capabilities

- `comment-encoding`：源码注释不得存在编码损坏导致的乱码；双重编码（UTF-8 字节被按 GBK 解码）
  SHALL 按可逆方式还原，不可逆部分 SHALL 按上下文人工补齐并记录，不得猜测性改写。

### Modified Capabilities

（无。）

## Impact

- 触及 62 个 `.java` 文件、约 277 行注释（`scene-server` 约 50、`balance-server` 6、
  `central-server` 2、`common` 3，另有个别文件）。
- 风险与规避：
  - **误转正常中文**：自动还原 SHALL 先产出 OLD/NEW 预览并逐行核对后才落盘；
    还原结果不得出现 Latin 扩展字符等非法产出（转换判据）。
  - **字节不可逆导致残留**：还原后复扫，残留行交给人工按上下文补齐；无法确认语义的保留原文并登记。
  - **行尾/编码**：只用精确字符串替换，SHALL NOT 整文件重写。
- 功能影响：无（仅注释文本）。
- 回归：`mvn -pl scene-server -am test`、`mvn -pl common -am test`、`mvn -pl balance-server -am test`、
  `mvn -pl central-server -am test`，收尾全量 `mvn test`；复扫乱码行归零。

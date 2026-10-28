## 1. 规则落地（先立规矩再动手）

- [x] 1.1 `.codebuddy/rules/Java注释与日志语言规则.md` 已新增，例外清单与本节保持一致

## 2. 小模块批次（行数少，先验证流程）

- [x] 2.1 `all-in-one`（2 行 / 2 文件）、`gate-server`（7 / 2）、`balance-server`（12 / 3）、
      `login-server`（13 / 6）逐个翻译
- [x] 2.2 `mvn -pl all-in-one,gate-server,balance-server,login-server -am test`
      （后三个模块无测试，主要验证编译）

## 3. robot-client / central-server

- [x] 3.1 `robot-client`（102 行 / 17 文件）
- [x] 3.2 `central-server`（130 行 / 41 文件）
- [x] 3.3 `mvn -pl robot-client -am test`、`mvn -pl central-server -am test`

## 4. common（676 行 / 53 文件，量大，按包拆）

- [x] 4.1 `common/.../connection`、`annotation`、`message`、`serializer`、`thread`
- [x] 4.2 `common/.../share`（cache / data / config / util / service）
- [x] 4.3 `mvn -pl common test`

## 5. scene-server（880 行 / 228 文件，按包拆）

- [x] 5.1 `battle/`（manager / system / service / phase / handler / entry）
- [x] 5.2 `gameobject/`、`unit/`、`skill/`、`buff/`、`effect/`
- [x] 5.3 `config/`、`handler/`、`sight/`、`move/`、`ai/`、`goods/`、`attribute/` 及其余包
- [x] 5.4 `mvn -pl scene-server test`

## 6. 收尾与验收

- [x] 6.1 复查例外项：C++ 代码片段引用、URL、标识符、`@version` / `@author`、`TODO` / `FIXME` 标记词均未被误翻
- [x] 6.2 复查无“假改动”：`git diff --stat` 中不应出现整文件重写（行尾/编码被改）的文件
- [x] 6.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [x] 6.4 全量 `mvn test` BUILD SUCCESS
- [x] 6.5 复扫脚本确认：英文说明性注释 1822 → 0；例外清单内保留 723 行（见第 7 节），中文注释行数未减少

## 7. 实际结果与遗留（复核记录）

- [x] 7.1 例外清单内保留英文共 723 行，构成为：`@author` / `@version` / `@since` 等无说明文字的标签行、
      Javadoc HTML 标签（`<p>` / `<ul>` / `<li>` / `<pre>{@code}`）、C++ / proto 引用原文与其行号、
      内存布局与偏移量表、分隔符注释、公式与符号行、纯标识符行、`@return` 后仅类型的行、
      约定标记（`// ignore` / `// no-op`）、被注释掉的代码与命令行原文
- [x] 7.2 允许英文多行合并为等义中文少行（如 `GateTokenService` 类 Javadoc 4 行 → 3 行），信息未丢失
- [x] 7.3 顺带清掉 `scene-server/.../attribute/AttributeCalculator.java` 的历史 NUL 字节（该字节在 HEAD 版本即存在，
      使 git 把文件判为二进制；非本次改动引入）
- [x] 7.4 全量 `mvn test` BUILD SUCCESS
- [ ] 7.5 【遗留】`scene-server/.../ai/robot/` 下约 22 个文件的 Javadoc 存在 GBK 双重编码乱码
      （如“瀵归綈 C++ SSBTreeCon_Attacking(80009)”），属编码损坏修复，**不在本 change 范围**，
      建议另开 change：按 GBK 编码回字节再以 UTF-8 解码即可还原
- [ ] 7.6 【遗留】`common/.../connection/ServerConnectionManager.java` 类注释存在英文段与中文段语义重复，
      建议后续单独合并

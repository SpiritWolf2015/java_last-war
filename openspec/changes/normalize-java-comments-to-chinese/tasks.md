## 1. 规则落地（先立规矩再动手）

- [ ] 1.1 `.codebuddy/rules/Java注释与日志语言规则.md` 已新增，例外清单与本节保持一致

## 2. 小模块批次（行数少，先验证流程）

- [ ] 2.1 `all-in-one`（2 行 / 2 文件）、`gate-server`（7 / 2）、`balance-server`（12 / 3）、
      `login-server`（13 / 6）逐个翻译
- [ ] 2.2 `mvn -pl all-in-one,gate-server,balance-server,login-server -am test`
      （后三个模块无测试，主要验证编译）

## 3. robot-client / central-server

- [ ] 3.1 `robot-client`（102 行 / 17 文件）
- [ ] 3.2 `central-server`（130 行 / 41 文件）
- [ ] 3.3 `mvn -pl robot-client -am test`、`mvn -pl central-server -am test`

## 4. common（676 行 / 53 文件，量大，按包拆）

- [ ] 4.1 `common/.../connection`、`annotation`、`message`、`serializer`、`thread`
- [ ] 4.2 `common/.../share`（cache / data / config / util / service）
- [ ] 4.3 `mvn -pl common test`

## 5. scene-server（880 行 / 228 文件，按包拆）

- [ ] 5.1 `battle/`（manager / system / service / phase / handler / entry）
- [ ] 5.2 `gameobject/`、`unit/`、`skill/`、`buff/`、`effect/`
- [ ] 5.3 `config/`、`handler/`、`sight/`、`move/`、`ai/`、`goods/`、`attribute/` 及其余包
- [ ] 5.4 `mvn -pl scene-server test`

## 6. 收尾与验收

- [ ] 6.1 复查例外项：C++ 代码片段引用、URL、标识符、`@version` / `@author`、`TODO` / `FIXME` 标记词均未被误翻
- [ ] 6.2 复查无“假改动”：`git diff --stat` 中不应出现整文件重写（行尾/编码被改）的文件
- [ ] 6.3 `mvn clean install -DskipTests` BUILD SUCCESS
- [ ] 6.4 全量 `mvn test` BUILD SUCCESS
- [ ] 6.5 复扫脚本确认：英文注释行 = 0（例外清单内的行不计），中文注释行数未减少

## 1. 定位与预览

- [x] 1.1 全库扫描双重编码注释行，产出 OLD/NEW 预览（62 文件 / 277 行）
- [x] 1.2 逐行核对预览：确认 NEW 为可读中文、无 Latin 扩展字符等非法产出

## 2. 可逆还原（脚本 + 精确替换）

- [x] 2.1 `scene-server/.../ai/robot/`（约 50 个文件）
- [x] 2.2 `balance-server`（6）+ `central-server`（2）+ `common`（3）+ 其余
- [x] 2.3 只替换注释文本，保持 UTF-8 与行尾不变

## 3. 不可逆残留的人工资补

- [x] 3.1 复扫残留乱码行（约 108 行），按上下文补齐正确中文
- [x] 3.2 语义无法确认的行保留原文并登记【待确认】
- [x] 3.3 核对每处补齐结果与该行代码语义一致（不得改代码）

## 4. 验证与收尾

- [x] 4.1 复扫：命中乱码模式的注释行 = 0
- [x] 4.2 `git diff` 只有注释行，文件编码与行尾未变
- [x] 4.3 `mvn -pl scene-server -am test`、`mvn -pl common -am test` 等相关模块测试通过
- [x] 4.4 全量 `mvn test` BUILD SUCCESS
- [x] 4.5 抽查 `RobotAiConfigManager`、`BalanceServerApplication`、`HealthCheckHandler` 的注释可读性

## 5. 实际结果与经验（复核记录）

- [x] 5.1 规模修正：实际命中 **62 个文件 / 277 行**（不止 ai/robot）：`scene-server/.../ai/robot/` 54、
      `balance-server` 4、`central-server` 2、`common` 1，另有个别启动类
- [x] 5.2 干净基线：乱码由提交 `b14ade2f` 引入（把 UTF-8 按 GBK 解码后存回），其父提交 `2aa54570` 注释是干净的，
      用作 ai/robot 这批的 ground truth；balance / central / common 的干净版本在更早的 `d3fa9405` / `fee3f451`，
      `BaseRepository` 无干净基线，只能靠反解 + 上下文
- [x] 5.3 反解坑（后续同问题必看）：损坏时 `0x80` 变成 `€`（U+20AC），而 Python 把 `€` 按 gb18030 编码得到
      `A2 E3` 而非 `0x80`——不显式映射回就会静默产出形似但错误的汉字（技→抢、最→朢、一→丢、血→衢、开→弢、需→霢）；
      且必须用 **gb18030** 而非 gbk（PUA 字符 gbk 编不回）
- [x] 5.4 字节法还原不了被 gb18030 四字节序列吞掉的 ASCII 斜杠与空格（「技能普攻」实为「技能/普攻」、「发送MoveTar」实为
      「发送 MoveTar」），这部分靠干净基线补齐
- [x] 5.5 `b14ade2f` 同时是功能提交：极少数注释在其中被合法改写，基线更短、当前更长的行 SHALL 保留当前内容，不回退基线
- [x] 5.6 终检：可逆乱码行 = 0、PUA 字符 = 0、`€` = 0、疑似乱码汉字 = 0；全量 `mvn test` BUILD SUCCESS

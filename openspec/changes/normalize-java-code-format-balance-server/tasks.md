## 1. 自动项（commit A：行尾空格 / import 排序 / 末尾换行）

- [ ] 1.1 临时注释 root pom 的 ratchetFrom，对 balance-server 全量执行 spotless:apply，随后立即恢复配置
- [ ] 1.2 用 git diff --stat 核对改动量，确认无整文件重写
- [ ] 1.3 编译验证：mvn -pl balance-server -am clean compile -DskipTests
- [ ] 1.4 提交为独立 commit，message 标注 format-only

## 2. 人工项（commit B：通配符 import + LOGGER 重命名）

- [ ] 2.1 用 format-utils-expand-star-imports.py balance-server/src 展开 1 处通配符 import
- [ ] 2.2 用 format-utils-rename-logger.py balance-server/src 将 8 处 log/logger 字段重命名为 LOGGER
- [ ] 2.3 编译验证并提交为独立 commit，message 标注 format-only

## 3. 半自动项（commit C：Eclipse formatter 重排）

- [ ] 3.1 对 balance-server 全量执行 spotless:apply@format-full（连续空行、续行缩进、120 行宽折行）
- [ ] 3.2 中文字符数守恒校验
- [ ] 3.3 编译验证并提交为独立 commit，message 标注 format-only

## 4. 收尾（commit D：剩余行宽）

- [ ] 4.1 复跑 checkstyle:check，导出剩余违规清单
- [ ] 4.2 逐条处理超 120 字符的行（可折行则折，无法折行的长字面量按例外保留）
- [ ] 4.3 编译验证并提交为独立 commit，message 标注 format-only

## 5. 批次验收

- [ ] 5.1 mvn -pl balance-server spotless:check 全量通过
- [ ] 5.2 mvn -pl balance-server checkstyle:check 的 warning 级违规数为 0
- [ ] 5.3 mvn -pl balance-server -am clean compile -DskipTests 通过
- [ ] 5.4 **全模块 mvn test 通过**（Nacos 服务发现与列表下发路径行为等价）
- [ ] 5.5 增量门禁仍生效（ratchetFrom 已恢复为 origin/main）

## 6. 后续批次（本 change 不实施）

- [ ] 6.1 后续批次按 robot-client → all-in-one 各开一个同构 change；
      all-in-one 实施前需先确认 @ComponentScan 覆盖 8 个包是否会与其它模块重复处理同一批文件

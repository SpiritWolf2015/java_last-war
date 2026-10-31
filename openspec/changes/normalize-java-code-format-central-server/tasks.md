## 1. 自动项（commit A：行尾空格 / import 排序 / 未使用 import / 末尾换行）

- [x] 1.1 临时注释 root pom 的 ratchetFrom，对 central-server 全量执行 spotless:apply，随后立即恢复配置
- [x] 1.2 用 git diff --stat 核对改动量，确认无整文件重写
- [x] 1.3 编译验证：mvn -pl central-server -am clean compile -DskipTests
- [x] 1.4 提交为独立 commit，message 标注 format-only

## 2. 人工项（commit B：通配符 import + LOGGER 重命名）

- [x] 2.1 用 format-utils-expand-star-imports.py central-server/src 展开 27 个文件的 28 处通配符 import
- [x] 2.2 用 format-utils-rename-logger.py central-server/src 将 41 处 log/logger 字段重命名为 LOGGER
- [x] 2.3 编译验证并提交为独立 commit，message 标注 format-only

## 3. 半自动项（commit C：Eclipse formatter 重排）

- [x] 3.1 对 central-server 全量执行 spotless:apply@format-full
- [x] 3.2 中文字符数守恒校验（删除 324 / 新增 324，差为 0）
- [x] 3.3 编译验证并提交为独立 commit，message 标注 format-only

## 4. 收尾（commit D：结构项与剩余行宽）

- [x] 4.1 复跑 checkstyle:check，导出剩余违规清单（NeedBraces 8、LineLength 5、NoWhitespaceBefore 1、MissingSwitchDefault 1）
- [x] 4.2 补单句大括号（4 个文件）、switch default（Character）、标签空格（outer: for）
- [x] 4.3 处理剩余超 120 字符的行：JdbcStatusRepository 的 SQL text block 折行，占位符数量与 SQL 语义不变
- [x] 4.4 编译验证并提交为独立 commit，message 标注 format-only

## 5. 批次验收

- [x] 5.1 mvn -pl central-server spotless:check 全量通过
- [x] 5.2 mvn -pl central-server checkstyle:check 的 warning 级违规数为 0
- [x] 5.3 mvn -pl central-server -am clean compile -DskipTests 通过
- [x] 5.4 **全模块 mvn test 通过**（scene-server 1012 + common 67 + 其余模块，BUILD SUCCESS）
- [x] 5.5 增量门禁仍生效（ratchetFrom 已恢复为 origin/main）

## 6. 后续批次（本 change 不实施）

- [x] 6.1 后续批次按 balance-server → robot-client → all-in-one 各开一个同构 change

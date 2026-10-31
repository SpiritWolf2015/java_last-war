## 1. 自动项（commit A：行尾空格 / import 排序 / 末尾换行）

- [ ] 1.1 临时注释 root pom 的 ratchetFrom，对 all-in-one 全量执行 spotless:apply，随后立即恢复配置
- [ ] 1.2 用 git diff --stat 核对改动量，确认无整文件重写
- [ ] 1.3 编译验证：mvn -pl all-in-one -am clean compile -DskipTests
- [ ] 1.4 提交为独立 commit，message 标注 format-only

## 2. 人工项（commit B：通配符 import + LOGGER 重命名）

- [ ] 2.1 用 format-utils-expand-star-imports.py all-in-one/src 展开 1 处 java.util.*
- [ ] 2.2 用 format-utils-rename-logger.py all-in-one/src 将 6 处 log/logger 字段重命名为 LOGGER
- [ ] 2.3 编译验证并提交为独立 commit，message 标注 format-only

## 3. 半自动项（commit C：Eclipse formatter 重排）

- [ ] 3.1 对 all-in-one 全量执行 spotless:apply@format-full（连续空行、续行缩进、120 行宽折行、大括号位置）
- [ ] 3.2 中文字符数守恒校验
- [ ] 3.3 编译验证并提交为独立 commit，message 标注 format-only

## 4. 收尾（commit D：剩余行宽）

- [ ] 4.1 复跑 checkstyle:check，导出剩余违规清单
- [ ] 4.2 处理剩余 1 条超 120 字符的行（可折行则折，无法折行的长字面量按例外保留）
- [ ] 4.3 编译验证并提交为独立 commit，message 标注 format-only（若已归零则跳过）

## 5. 收口：规范文档进度表

- [ ] 5.1 更新 .codebuddy/rules/Java代码格式规范.md 的「存量清理进度」表为八个模块全部完成
- [ ] 5.2 说明此后只依赖增量门禁（ratchetFrom=origin/main），不再有存量批次

## 6. 批次验收

- [ ] 6.1 mvn -pl all-in-one spotless:check 全量通过
- [ ] 6.2 mvn -pl all-in-one checkstyle:check 的 warning 级违规数为 0
- [ ] 6.3 mvn -pl all-in-one -am clean compile -DskipTests 通过
- [ ] 6.4 **全模块 mvn test 通过**（本模块无测试类，以编译 + 全模块测试验收）
- [ ] 6.5 **八个模块 Checkstyle 全部复检为 0**
- [ ] 6.6 增量门禁仍生效（ratchetFrom 已恢复为 origin/main）

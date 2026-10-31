## 1. 泛型类型参数收敛为单字母（前置 commit）

- [x] 1.1 5 个文件的 12 处 `ID` 泛型参数改为 `I`：`CacheableRepositoryImpl`、`DataAccessService`、`SQLiteDataAccessService`、`RepositoryFactory`、`BaseRepositoryImpl`
- [x] 1.2 同步 Javadoc 中对该泛型参数的引用，补 `@param <I>` 说明「主键类型」；区分「泛型参数名」与「主键 ID 概念描述」，后者不改
- [x] 1.3 编译验证（`mvn -pl common -am clean compile -DskipTests`）并提交为独立 commit

## 2. 自动项（commit A：行尾空格 / import 排序 / 未使用与重复 import / 末尾换行）

- [x] 2.1 临时注释 root pom 的 `ratchetFrom`，对 `common` 全量执行 `spotless:apply`，随后立即恢复配置
- [x] 2.2 用 `git diff --stat` 核对改动量，确认无整文件重写（排除 CRLF/LF 归一化噪音）
- [x] 2.3 编译验证：`mvn -pl common -am clean compile -DskipTests`
- [x] 2.4 提交为独立 commit，message 标注 `format-only`

## 3. 人工项（commit B：通配符 import + LOGGER 重命名）

- [x] 3.1 展开 `common` 下 9 处通配符 import（io.netty.channel.*、jakarta.persistence.*、java.util.*、java.util.concurrent.*、static Assertions.*），展开后由 removeUnusedImports 删除未使用项
- [x] 3.2 将 `common` 下 51 个文件的 `static final Logger` 字段重命名为 `LOGGER`；加固脚本只处理含 static final Logger 的文件，跳过非 static 实例字段（SimpleMessageHandler/MessageHandler 的 logger 按规范保持 lowerCamelCase）
- [x] 3.3 编译验证并提交为独立 commit，message 标注 `format-only`

## 4. 半自动项（commit C：Eclipse formatter 重排）

- [x] 4.1 对 `common` 全量执行 `spotless:apply@format-full`（大括号位置、连续空行、续行缩进、120 行宽折行）
- [x] 4.2 中文字符数守恒校验（删除 163 / 新增 163，差为 0）
- [x] 4.3 编译验证并提交为独立 commit，message 标注 `format-only`

## 5. 收尾（commit D：剩余行宽与结构项）

- [x] 5.1 复跑 `checkstyle:check`，导出剩余违规清单（NeedBraces 10、LineLength 7、ConstantName 7）
- [x] 5.2 超长行处理：泛型声明折行；内联全限定类名改 import。MessageHandlerScanner / MessageDeserializerRegistry 存在同名类歧义，改用折行而非 import
- [x] 5.3 补 `if` 单句大括号（10 处）；`static final` 容器字段改 UPPER_SNAKE（7 处）
- [x] 5.4 编译验证并提交为独立 commit，message 标注 `format-only`

## 6. 批次验收（本批比 scene-server 多一层：全模块）

- [x] 6.1 `mvn -pl common spotless:check` 全量通过
- [x] 6.2 `mvn -pl common checkstyle:check` 的 `warning` 级违规数为 0
- [x] 6.3 `mvn -pl common test` 通过（67 个）
- [x] 6.4 **全模块 `mvn test` 编译通过**（common 被全部模块依赖）
- [x] 6.5 **全模块 `mvn test` 通过**（scene-server 1012 + common 67 + 其它模块，BUILD SUCCESS）
- [x] 6.6 增量门禁仍生效（ratchetFrom 已恢复为 origin/main）

## 7. 后续批次（本 change 不实施，已在 proposal / design 中登记）

- [x] 7.1 后续批次按 `gate-server` → `login-server` → `central-server` → `balance-server` → `robot-client` → `all-in-one` 各开一个同构 change，复用 `java-code-format` spec

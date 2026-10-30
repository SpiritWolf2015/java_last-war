## 1. 基线记录与门禁绕行方案

- [x] 1.1 记录 `scene-server` 基线：跑 `mvn -pl scene-server checkstyle:check`，按规则分类统计违规数并写入本文件末尾的验收表
- [x] 1.2 确认清理存量时绕开 `ratchetFrom` 的方式（命令行属性无效，最终采用临时注释 pom 配置并在批内恢复），验证其对该模块全量文件生效

## 2. 自动项（commit A：行尾空格 / 未使用 import / import 排序 / 末尾换行）

- [x] 2.1 对 `scene-server` 全量执行 Spotless 自动修复
- [x] 2.2 用 `git diff --stat` 核对改动量，确认无整文件重写（排除 CRLF/LF 归一化噪音）
- [x] 2.3 编译验证：`mvn -pl scene-server -am clean compile -DskipTests`
- [x] 2.4 提交为独立 commit，message 标注 `format-only`

## 3. 人工项（commit B：通配符 import + LOGGER 重命名）

- [x] 3.1 展开 `scene-server` 下通配符 import（86 个文件，含 Assertions.*/Mockito.*/java.util.*/jmh.*），由 removeUnusedImports 删除未使用项后编译验证
- [x] 3.2 将 `scene-server` 下 115 个文件的 `static final Logger` 字段重命名为 `LOGGER`，先排除非 Logger 语义的同名变量再改
- [x] 3.3 编译验证并提交为独立 commit，message 标注 `format-only`

## 4. 半自动项（commit C：Eclipse formatter 重排）

- [x] 4.1 对 `scene-server` 全量执行 `spotless:apply@format-full`（压连续空行、统一续行缩进、120 行宽折行）
- [x] 4.2 抽样核对 diff，确认中文注释文本未被折行破坏（中文字符数守恒校验：删除 2341 / 新增 2341）
- [x] 4.3 编译验证并提交为独立 commit，message 标注 `format-only`

## 5. 收尾（commit D：剩余行宽与结构项）

- [x] 5.1 复跑 `checkstyle:check`，导出剩余违规清单
- [x] 5.2 逐条处理：内联全限定类名改为 import、注解与长注释折行、测试方法行尾注释上移；
      无法折行的长字符串字面量按规范例外保留
- [x] 5.3 补 `if` 单句大括号（20 处）、`switch` `default` 分支（10 处）、
      `static final` 常量命名与 `final transient` 修饰符顺序
- [x] 5.4 编译验证并提交为独立 commit，message 标注 `format-only`

## 6. 批次验收

- [x] 6.1 `mvn -pl scene-server spotless:check` 全量通过
- [x] 6.2 `mvn -pl scene-server checkstyle:check` 的 `warning` 级违规数为 0
- [x] 6.3 `mvn -pl scene-server test` 全量测试通过（1012 个）
- [x] 6.4 `mvn -pl scene-server -am clean compile -DskipTests` 通过
- [x] 6.5 复跑 `mvn validate`（全模块）确认新改动文件仍满足增量门禁

## 7. 后续批次（本 change 不实施，已在 proposal / design 中登记）

- [x] 7.1 后续批次按 `common` → `gate-server` → `login-server` → `central-server` → `balance-server` → `robot-client` → `all-in-one` 各开一个同构 change，复用 `java-code-format` spec

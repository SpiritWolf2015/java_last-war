## 1. 定位与修复

- [x] 1.1 全库扫描定位 Javadoc 与元素之间有空行的位置
      （首次扫描 37 处因正则在脚本传递时被转义破坏而失真；改用正确判据后合计 60 处：
      多行 Javadoc 37 处 + 单行 Javadoc 23 处）
- [x] 1.2 脚本删除这些空行，注释文本一字不改（共 32 个文件 60 处）
- [x] 1.3 重跑 mvn spotless:apply，确认 formatter 不会把空行加回（0 changed）
- [x] 1.4 提交为独立 commit

## 2. 防回归规则

- [x] 2.1 config/checkstyle.xml 新增 RegexpMultiline 规则：Javadoc 块后紧跟空行再跟非空行即报错
- [x] 2.2 反向验证：临时构造含空行的文件，确认规则能捕获（含 void 开头的声明）
- [x] 2.3 跑八个模块 checkstyle 确认 0 处且无误报
- [x] 2.4 更新规范文档规则 25（补执行点）与规则 28（分节/分组标题例外）

## 3. 验收

- [x] 3.1 八个模块 checkstyle:check 全部为 0
- [x] 3.2 全模块 mvn test 通过（scene-server 1012 + common 67 + 其余模块）
- [x] 3.3 复扫确认 Javadoc 空行问题归零

## 4. 后续（本 change 不处理）

- [ ] 4.1 单行注释与元素之间的 163 处空行另开 change 人工判断：
      约 105 处为分节标题应保留，其余需区分字段分组标题与方法内变量说明

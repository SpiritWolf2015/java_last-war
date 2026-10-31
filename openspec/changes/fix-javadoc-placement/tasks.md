## 1. 定位与修复

- [ ] 1.1 全库扫描确认 37 处 Javadoc 与元素之间有空行（已扫描，清单见 design）
- [ ] 1.2 脚本删除这 37 处空行，注释文本一字不改
- [ ] 1.3 重跑 mvn spotless:apply，确认 formatter 不会把空行加回来
- [ ] 1.4 提交为独立 commit，message 注明 fix-javadoc-placement

## 2. 防回归规则

- [ ] 2.1 config/checkstyle.xml 新增 RegexpMultiline 规则：*/ 后紧跟空行且下一行为声明时报错
- [ ] 2.2 跑全库 checkstyle 确认 37 处已消失、且无新增误报
- [ ] 2.3 更新 .codebuddy/rules/Java代码格式规范.md 规则 25：补充执行点说明

## 3. 验收

- [ ] 3.1 八个模块 checkstyle:check 仍全部为 0
- [ ] 3.2 编译通过
- [ ] 3.3 全模块 mvn test 通过
- [ ] 3.4 复扫确认 Javadoc 空行问题归零

## 4. 后续（本 change 不处理）

- [ ] 4.1 单行注释与元素之间的 163 处空行另开 change 人工判断：
      约 105 处为分节标题应保留，其余需区分字段分组标题与方法内变量说明

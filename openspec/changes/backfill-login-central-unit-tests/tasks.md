# Tasks（分批补齐 login / central 单测并启用 check）

> 连续执行模式：分多批、每批单独本地 commit，中途不再打断。
> 仅本地 commit，SHALL NOT `git push`；所有 `./mvnw` / `python scripts/ci/*` 前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/25 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 1. 批 1：login 核心

- [ ] 1.1 【C1.1】新增 `AuthServiceTest` 覆盖认证 / 注册 / 登出 / 令牌 / 密码重置全分支与计数查询。
- [ ] 1.2 【C1.1】新增 login 的 POJO / SDK connector / handler / 具名任务定向测试，覆盖 0-covered 类与占位 handler 形态。
- [ ] 1.3 【C1.1】【C3.1】跑定向测试并读取 login 的 `jacoco.csv`，记录覆盖率增量；`check_all.py` 12 步通过后本地 commit。

## 2. 批 2~4：central 分批

- [ ] 2.1 【C1.1】批 2：central 的 0-covered POJO / model / 值对象定向测试。
- [ ] 2.2 【C1.1】批 3：central 的 Manager / Service 中等复杂类定向测试。
- [ ] 2.3 【C1.1】批 4：central 的 JDBC / 大业务类与剩余缺口定向测试，直到 ratio ≥ 0.80；每批记录覆盖率并 commit。

## 3. 批 5：启用 check 与全量回归

- [ ] 3.1 【C2.1】解除三份模块 pom 的 check 留白注释（规则与 0.80 阈值不变），`./mvnw verify` 确认三处 check 执行且无 `Rule violated`。
- [ ] 3.2 【C3.1】`check_all.py` 12 步、`openspec validate --changes --specs`、重建 `-exec.jar` 后容器 smoke（6 端口 / 6 容器 / 日志禁用错误 0 命中 / down 清理）。
- [ ] 3.3 确认无 C++ 语义变更，不适用 `.codebuddy/rules/移植文档沉淀规则.md`；本地 `git commit`（不 push），报告 commit hash。

## 场景 → 验收项映射

| 场景编号 | 场景名 | 验收任务 | 验收载体 |
|---|---|---|---|
| C1.1 | 分批达标 | 1.1~1.3、2.1~2.3 | 每批 `jacoco.csv` 增量记录 `[C1.1]` |
| C2.1 | check 启用 | 3.1 | `verify` 的 jacoco check 输出 `[C2.1]` |
| C3.1 | 回归 | 1.3、3.2 | 定向测试 / `check_all.py` / 容器 smoke `[C3.1]` |

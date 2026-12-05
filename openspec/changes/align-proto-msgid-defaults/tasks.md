# Tasks（全量对齐协议消息 ID 默认值）

> 用户 2026-12-05 裁定：单独开一个 change 做「全量对齐 408 处 default +
> 12 个构造点补显式 setMsgid + 源码锁」，按模块分批验证。
> 仅本地 commit，**SHALL NOT `git push`**。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测 26 个 proto 的字段 / default / 枚举首值 / 构造点与客户端分派（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / 两个 spec delta / `tasks.md`。

## 1. 批 1：26 个 proto 全量补齐 408 处 default

- [x] 1.1 按 `(message, field, tag)` 精确映射，从 C++ 只读原件逐字补齐 `[default = ...]`，
      保持 `= N[default = X]` 写法、CRLF 行尾、字段顺序与注释不变。
- [x] 1.2 `mvn install -pl common -DskipTests` 重新生成并抽查生成类初值；
      `mvn -pl common test` 通过。
- [x] 1.3 逐字段复比对：26 个文件、1619 个字段、410 处 default 完全一致。

## 2. 批 2：12 个构造点补显式 setMsgid

- [x] 2.1 `gate-server/SimpleLoginHandler` 的 `GSToGC.AskRet` 显式设
      `eMsgToGCFromGS_GCAskRet`；按模块跑定向测试。
- [x] 2.2 `scene-server/ai/robot/*Action.java` 的 11 处 `GCToSS.*` 按各自 default
      显式设置；跑 scene-server 定向测试。

## 3. 批 3：源码锁与全量回归

- [x] 3.1 新增源码锁测试：全量比对两侧 proto 的 default、锁定 12 个构造点显式设置，
      回退即 FAIL。
- [x] 3.2 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 4. 收尾与归档

- [x] 4.1 按 `proto` token 派 `doc-syncer` 回写知识库，主 agent 复核后提交；
      据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 4.2 `openspec archive align-proto-msgid-defaults -y` 同步主 spec（含
      `match-matcher-count` 的 MODIFIED 与 `proto-msgid-defaults` 新建），
      归档产物本地 commit（不 push）。

# Tasks（补齐 Gate 侧改名/改头像反序列化登记）

> 用户 2026-12-05 要求：另开一个 change 补这两个反序列化登记。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测 8286 / 8500 的枚举名、消息类型、CS 侧解析与启动自检机制（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `GateServerDeserializerConfig` 追加 8286 → `GCToCS.ChangeNickName`、
      8500 → `GCToCS.AskChangeheaderId` 两条 `@MessageDeserializer`。
- [x] 1.2 新增定向测试/源码锁，锁定注解的 `messageId` / `messageType` / `module`
      与 `@GcForward` 白名单一致，删除任一登记即真红。

## 2. 验证

- [x] 2.1 `python scripts/lastwar.py build` 重新生成 exec jar，跑定向测试。
- [x] 2.2 带超时启动 `all-in-one`：无 8286 / 8500 的缺登记报错，GateServer
      bind 40001 并继续编排；按精确 pid 停止、无残留端口。后续阶段暴露的
      范围外自检缺口只登记不改（见 design 越界发现）。
- [x] 2.3 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-gate-change-profile-deserializers -y` 同步主 spec，
      归档产物本地 commit（不 push）。

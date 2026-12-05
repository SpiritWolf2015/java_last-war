# Tasks（补齐 SceneServer 心跳与选英雄反序列化登记）

> 用户 2026-12-05 要求：再开一个 change 把这 3 个补上。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实测注释块根因、3 个 handler 的消息类型与 scanner 装配（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施

- [x] 1.1 `SceneServerDeserializerConfig` 追加 16385 → `GSToSS.AskPing`、
      16505 → `GCToSS.TrySeleceHero`、16506 → `GCToSS.SelectHero` 三条
      `@MessageDeserializer`，订正文件头注释并删除被注释掉的注解区。
- [x] 1.2 新增定向测试/源码锁，锁定三条注解与 scanner 按模块可查，删除任一登记即真红。

## 2. 验证

- [x] 2.1 `python scripts/lastwar.py build` 重新生成 exec jar，跑定向测试与真红验证。
- [x] 2.2 带超时启动 `all-in-one` 并轮询：无 `Missing deserializers at startup` /
      `[CONFIG ERROR]`，5 个业务端口全 OPEN；按精确 pid 停止、无残留端口。
- [x] 2.3 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-scene-heartbeat-and-hero-deserializers -y` 同步主 spec，
      归档产物本地 commit（不 push）。

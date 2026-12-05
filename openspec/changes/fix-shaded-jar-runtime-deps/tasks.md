# Tasks（修复可执行 fat jar 两项构建缺陷）

> 用户 2026-12-05 要求：按 openspec 流程把 Guava 缺类与 Log4j2 插件缓存覆盖两项构建缺陷落地修掉。
> 仅本地 commit，**SHALL NOT `git push`**；无 C++ 语义变更，不同步对应服务器知识库。
> 所有命令前置 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="$JAVA_HOME/bin:$PATH"`。

## 0. 立项与基线

- [x] 0.1 全库实证两项缺陷的成因与修复手段（见 design 立项实测表）。
- [x] 0.2 生成 `.openspec.yaml` / `proposal.md` / `design.md` / spec delta / `tasks.md`。

## 1. 实施（只改构建配置）

- [x] 1.1 root `pom.xml` 的 `dependencyManagement` 登记 guava 版本、`<dependencies>`
      增加 `com.google.guava:guava` compile 依赖。
- [x] 1.2 `maven-shade-plugin` 增加 `PluginsCacheFileTransformer` 的 plugin 依赖并
      登记到 `<transformers>`，按需排除其传递依赖。
- [x] 1.3 `python scripts/lastwar.py build` 重新生成 7 个 `-exec.jar`（`common` 无 main 不生成）。

## 2. 验证

- [x] 2.1 逐包断言每个 exec jar 含 `ImmutableSet.class` 与合并后的
      `Log4j2Plugins.dat`（非 129 字节单份）。
- [x] 2.2 带超时启动 `all-in-one` 实测：无 `Unrecognized format specifier`、
      无 `NoClassDefFoundError`，有正常启动与编排日志；按精确 pid 停止、无残留端口。
      范围外的 8286 / 8500 反序列化器缺口只登记不改（见 design 越界发现）。
- [x] 2.3 `mvn test`（8 模块）、`python scripts/ci/check_all.py` 12 步、
      `openspec validate --changes` / `--specs` 全绿。

## 3. 收尾与归档

- [x] 3.1 据实补记 design 实施复核、勾齐 tasks、本地 commit（不 push）。
- [x] 3.2 `openspec archive fix-shaded-jar-runtime-deps -y` 同步主 spec，
      归档产物本地 commit（不 push）。

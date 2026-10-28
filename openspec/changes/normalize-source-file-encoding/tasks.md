## 1. 规则落地

- [x] 1.1 新增 `.codebuddy/rules/源码与配置文件编码规则.md`：UTF-8 无 BOM 强制、例外清单、
      检查脚本与 MR 门禁项、PowerShell 5.1 已知限制

## 2. 全库普查

- [x] 2.1 扫描 1606 个受约束文件（855 `.java`、554 `.md`、68 `.xml`、66 `.yaml`/`.yml`、26 `.proto`、
      21 `.bat`、5 `.sh`、2 `.ps1`、9 个其它），判定 BOM / UTF-16 / GBK
- [x] 2.2 排除范围确认：`target/`、`generated-sources/`、`.git/`、二进制资源不参与
- [x] 2.3 结论：**0 处不合规**（无 BOM、无 UTF-16、无 GBK）

## 3. 抽样复核（针对含中文的文件）

- [x] 3.1 `all-in-one/test-startup.ps1`、`scripts/cmd/*.bat`、`scripts/docker/Dockerfile`、
      `docs/thread/sceneVirtualThread/test_virtual_threads.sh` 逐个按 UTF-8 解码验证，中文可正常读出
- [x] 3.2 确认这些文件无 BOM 头（`xxd`/Python 检查前 3 字节）

## 4. 修复（本次为空）

- [x] 4.1 无文件需要转换，工作区无编码相关改动
- [x] 4.2 因无 `.java` 改动，本次无需跑 `mvn`（若后续批次有转换，SHALL 跑对应模块测试 + 全量 `mvn test`）
- [x] 4.3 PowerShell 口径收口：本机为 5.1（`.ps1` 两代通用），一律 UTF-8 无 BOM、不允许 BOM 例外；
      把 `all-in-one/test-startup.ps1` 的 4 行中文注释改为英文，5.1 下不再乱码

## 5. 防回归

- [x] 5.1 检查脚本（Python 片段）写入规则第 5 节，可在工程根目录一键复扫
- [x] 5.2 MR 门禁项写入规则：不引入 BOM、不出现整文件重写的假改动、含中文文件 UTF-8 解码正常
- [x] 5.3 基线数字（1606 文件 / 0 违规）记录在本 change 的 proposal 中，供后续比对

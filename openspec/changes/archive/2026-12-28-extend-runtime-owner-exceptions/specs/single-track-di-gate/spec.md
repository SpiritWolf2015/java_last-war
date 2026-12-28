# Spec Delta

## MODIFIED Requirements

### Requirement: 运行期动态实例 SHALL 由具名承载者按主键创建并走有限具名例外

`check_di_single_track.py` SHALL 提供有限具名的 `RUNTIME_OWNER_CREATIONS` 例外集合，精确登记「框架自身线程模型骨架 / 每 TCP 连接会话 / 每模块独立 owner 通道」的具名承载者文件与被构造类型；集合 SHALL 按子批实证论证逐批增补，每次增补 SHALL 同步 `DiSingleTrackContractTest` 计数锁与 `--self-test` 具名真红，封版后 SHALL 只减不增、SHALL NOT 扩成可扩充豁免清单，未经论证的追加 SHALL 触发语义锁与第 18 步 FAIL。装配期显式集合入口与 S14 要求 `@BindsInstance` 的角色专属连接管理器 SHALL NOT 混入本集合。

#### Scenario: S19 有限具名例外 SHALL 可回归

- **WHEN** 人为向例外集合追加新文件或新类型而未同步计数锁
- **THEN** 语义锁与第 18 步 SHALL 同时 FAIL

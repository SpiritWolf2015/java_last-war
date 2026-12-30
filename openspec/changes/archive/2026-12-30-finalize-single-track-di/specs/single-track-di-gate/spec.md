# Spec Delta

## ADDED Requirements

### Requirement: 单轨门禁 SHALL 为无基线的纯全量硬门禁

`check_di_single_track.py` SHALL 不读取 `di_single_track_allowlist.txt`、
SHALL NOT 保留 `STALE` 销项分支；`evaluate(hits)` SHALL 对
`measure()` 检出的每条构造边直接报 `VIOLATION UNDECLARED_DI_NEW`。
`DiSingleTrackContractTest` 与 `--self-test` SHALL 以源码形态锁和具名真红
锁定该形态，SHALL NOT 回添可扩充豁免清单。

#### Scenario: S40 纯全量硬门禁 SHALL 可回归

- **WHEN** 回添基线读取或 `STALE` 销项分支、恢复基线文件，或人为制造
  未被有限具名例外放行的构造边
- **THEN** `DiSingleTrackContractTest` 的形态锁或第 18 步 SHALL FAIL，
  纯全量硬门禁形态恢复后 GREEN
- **AND THEN** 其余 17 步门禁与全库测试 SHALL 保持绿

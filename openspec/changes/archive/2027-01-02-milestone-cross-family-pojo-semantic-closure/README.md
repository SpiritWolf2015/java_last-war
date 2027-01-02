# milestone-cross-family-pojo-semantic-closure（里程碑）

修复第 17 步 `check_cross_family_pojo_access.py` 的两处词法漏报（同名变量跨方法污染、
Lombok 泛型 / boolean 访问器推导缺失），让 `ProcessService` 直接读写 `InBattlePojo`
（典型为 `BattleService#joinBattle` 老玩家分支）的真实违规显形，再按只减不增基线逐批收口到
dao 具名入口，收官后回到纯全量硬门禁。`Process*QueryDao` 透传首参的语义化改造列为后续子 change。
本 change 是里程碑纲要，实施由后续子 change 逐个新建并归档。

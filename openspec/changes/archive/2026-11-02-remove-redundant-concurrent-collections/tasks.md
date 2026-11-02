## 1. 审计 battle 域并发集合并分类

- [x] 1.1 全量列出 `scene-server/src/main` 的并发结构使用：47 个文件、193 处
      （ConcurrentHashMap / ConcurrentHashMap.newKeySet / CopyOnWriteArrayList / ConcurrentLinkedQueue / Atomic*）
- [x] 1.2 按“实例作用域 + 是否跨 battle 线程”逐类判定：22 个文件为 per-battle / per-unit 运行态容器（冗余待删），
      15 类为全局跨线程共享结构（保留）
- [x] 1.3 判定 ID 序列（BattleRuntimeContext / SightSystem 的 AtomicLong）：越界写入缺口 2 未收口前保留原子性，
      登记为后续收口项

## 2. 删除 per-battle 运行态容器的并发实现

- [x] 2.1 world 层：UnitRegistry / PlayerRegistry / BattlePlayerRuntimeService / BattlePlayerMembershipService
- [x] 2.2 system 层：SightSystem / BattleSpawnSystem / MovementSyncSystem / SkillStateSyncSystem /
      ActionStateSyncSystem / RobotAiSystem / GuideBattleEventRule（含 newKeySet → HashSet）
- [x] 2.3 manager / model 层：BattleMapNpcManager / BattleInfo
- [x] 2.4 单位与效果层：BuffManager / SkillManager / StatusEffectManager / GameUnit / HeroAttribute /
      GoodsUseSystem / MoveManager / NPCBehavior（CopyOnWriteArrayList → ArrayList）
- [x] 2.5 视野注册表：sight/registry/DefaultSightRegistryCenter
- [x] 2.6 方法形参 / getter 返回类型由 ConcurrentHashMap 收敛为 Map，import 同步（HashMap / Map / HashSet）
- [x] 2.7 同步 31 个测试文件的构造实参与反射强转

## 3. 验证

- [x] 3.1 `mvn -pl scene-server -am test-compile` 通过
- [x] 3.2 `mvn -pl scene-server spotless:apply` → `spotless:check` 通过
- [x] 3.3 `mvn -pl scene-server test` 全量 1033 个测试通过（0 失败 0 错误）
- [x] 3.4 复核保留清单：全局注册表 / 单例服务 / 配置表 / 命令队列 / ID 序列仍使用并发或原子实现

## 4. 规范与文档

- [x] 4.1 在 `specs/battle-thread-ownership/spec.md` 增加两条需求：运行态容器 SHALL NOT 使用并发集合；
      全局共享结构 SHALL 保留并注明共享范围
- [x] 4.2 在 `docs/thread/BATTLE_THREAD_OWNERSHIP_AUDIT.md` 追加“并发集合分类清单”章节
- [x] 4.3 `openspec validate --changes` 通过

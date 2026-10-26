export const meta = {
  name: 'porting-implement',
  description: '按文件所有权分组并行实施一个 openspec change，合并后跑定向测试',
  whenToUse: '实施 openspec change 且能画出交集为空的文件所有权表时。首个试点固定 battle-hero-variety。',
  phases: [
    { title: 'Implement', detail: '按所有权分组并行实施' },
    { title: 'Verify', detail: '合并后跑定向测试' },
  ],
}

// 本会话 workflow 不提供 StructuredOutput，agent() 的 schema 选项不可用，一律用文本返回。
// 角色约束已固化在 .codebuddy/agents/*.md，通过 agentType 自动携带，这里只补充协作边界。
const COLLAB = `【协作边界 · 铁律】
0. **外部源码只读**：cpp_lastwar 与 unity_lastwar 只允许 Read/Grep/Glob，禁止 Write/Edit/MultiEdit，也不得用 Bash 或任何其它间接方式写入。
1. **文件所有权**：你只被分配了一组文件。只碰这组文件，越界文件一律不动。
   需要改别人的文件 -> 停下来报告，不要自己动手。
2. **接口契约**：契约已锁在 design.md §8，双方都不得擅自改动。
   发现契约需要改 -> 停下来报告。
3. **不要 git add / commit / push**（提交由主 agent 单点执行）。
4. **不要跑全量 mvn test**（并发 mvn 会撞本地仓库与端口，全量由主 agent 单点执行）。
   只跑分配给你的定向测试。
5. 报告时说清：改了哪些文件、实现了什么、测试结果、哪些该做但因越界没做。`

const raw = typeof args === 'string' ? args : String(args ?? '')
const change = raw.trim() || 'battle-hero-variety'
const CHANGE_DIR = 'openspec/changes/' + change

// 首个试点：battle-hero-variety 的所有权表（交集为空）
//   group-A  battle/entry/BattleHeroTypeAssigner.java + 其单测
//   group-B  battle/service/BattleService.java（仅 bootstrap 内 heroTypeId 计算处）
//   shared   全量构建/回归、Unity 联调（串行，不在本 workflow 内）
const GROUPS = [
  {
    key: 'A-impl',
    label: 'impl:assigner',
    task:
      '实施 openspec change「' + change + '」的 group-A。\n\n' +
      '先读 ' + CHANGE_DIR + '/design.md 的 §8 接口契约，再读 ' + CHANGE_DIR + '/tasks.md 的 1.1-1.5 与 3.1-3.5。\n\n' +
      '你要做的：\n' +
      '1. 新建 scene-server/src/main/java/.../battle/entry/BattleHeroTypeAssigner.java，\n' +
      '   严格按契约实现：构造器注入 UnitConfigManager，方法 int[] assign(long seed, List<BattleUserInfo> users)。\n' +
      '2. 分配规则：真人 characterTypeId > 0 -> 沿用并占坑；其余从英雄池随机取未占用的；\n' +
      '   池为空 -> 全部回退 10001 并 warn；池不足 -> 先不重复取完，剩余允许重复并 warn；\n' +
      '   全程不得因为池的原因抛异常。\n' +
      '3. 随机源只用传入的 seed：seed <= 0 时内部回退成一个稳定值，不得用 Math.random()/new Random() 无参构造。\n' +
      '4. 英雄池取注入的 UnitConfigManager#getRobotChooseHeroList()，**不得**调用 getInstance()。\n' +
      '5. 新建单测 scene-server/src/test/java/.../battle/entry/BattleHeroTypeAssignerTest.java，\n' +
      '   覆盖 tasks 3.2-3.5：固定 seed 下两两不同、真人自选被保留、同 seed 两次一致、池空/池不足降级不抛异常。\n' +
      '6. 跑定向测试：export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="\$JAVA_HOME/bin:\$PATH" &&\n' +
      '   mvn -pl scene-server -Dtest=BattleHeroTypeAssignerTest test\n\n' +
      '**不要碰 battle/service/BattleService.java**（那是 group-B 的文件）。',
  },
  {
    key: 'B-wire',
    label: 'impl:wire',
    task:
      '实施 openspec change「' + change + '」的 group-B（接入）。\n\n' +
      '先读 ' + CHANGE_DIR + '/design.md 的 §8 接口契约，再读 ' + CHANGE_DIR + '/tasks.md 的 2.1-2.3。\n\n' +
      '你要做的（**只改 scene-server/src/main/java/.../battle/service/BattleService.java**）：\n' +
      '1. 注入 BattleHeroTypeAssigner（用 @Autowired，与该文件现有字段注入风格一致）。\n' +
      '2. 在 bootstrapBattleWorldIfNeeded 里，把 826 行附近的\n' +
      '   (u.getCharacterTypeId() != null && u.getCharacterTypeId() > 0) ? u.getCharacterTypeId() : 10001\n' +
      '   换成调用 assigner.assign(seed, sortedUsers) 的结果，按下标取当前座位的 heroTypeId。\n' +
      '   seed 取：session != null ? session.getRandomSeed() : battle.getBattleId()。\n' +
      '3. **不要动 661 行**——那是 SSToCS.FinishBattle.BattleUserData.setHeroid 的结算报文，另一条语义。\n' +
      '4. 日志里带上 heroTypeId（便于一眼看出 6 个不同），不改其它日志语义。\n\n' +
      '**边界（重要）**：\n' +
      '- 不要新建或修改 BattleHeroTypeAssigner.java（group-A 正在并行写它）。\n' +
      '- 编译暂时失败是**预期的**，不要为了"让编译通过"而自己造一个 assigner、改契约或加兜底默认值。\n' +
      '- 只按契约写调用代码，写完即可，不要跑 mvn 编译/测试。',
  },
]

log('change: ' + change + ' | 分组：' + GROUPS.map(g => g.key).join(' , '))

phase('Implement')
const implResults = await parallel(
  GROUPS.map(g => () =>
    agent(COLLAB + '\n\n' + g.task, { label: g.label, phase: 'Implement', agentType: 'java-implementer' })
      .then(r => ({ key: g.key, report: r }))
  )
)

const done = implResults.filter(Boolean)
const dropped = GROUPS.filter((g, i) => !implResults[i]).map(g => g.key)
if (dropped.length > 0) {
  log('未完成分组：' + dropped.join(' / ') + ' —— 后续验证结果不可信')
}

phase('Verify')
const verifyTask =
  COLLAB + '\n\n' +
  '【你的任务：合并后定向验证】\n' +
  '两组实施已完成，现在验证 openspec change「' + change + '」的代码是否成立。\n\n' +
  '执行（务必前置 JDK21）：\n' +
  'export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && export PATH="\$JAVA_HOME/bin:\$PATH" &&\n' +
  'mvn -pl scene-server -Dtest=BattleHeroTypeAssignerTest,BattleServiceHeroAppearNotifyTest test\n\n' +
  '判定：\n' +
  '- 两个测试类都通过 -> 报告通过，并说明覆盖了哪些语义。\n' +
  '- 失败 -> **先判断是测试写错还是生产代码写错**，不要为了让测试通过而改生产代码的语义；\n' +
  '  报告：失败用例、失败原因、你判断该由哪一组来修。\n' +
  '- 不要跑全量 mvn test。'

const verifyReport = await agent(verifyTask, { label: 'verify:tests', phase: 'Verify', agentType: 'test-backfiller' })

log('实施阶段完成 ' + done.length + '/' + GROUPS.length)

return {
  change: change,
  groups: done.map(d => ({ key: d.key, report: String(d.report || '').slice(0, 1200) })),
  dropped_groups: dropped,
  verify: String(verifyReport || ''),
}

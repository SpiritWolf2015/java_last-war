export const meta = {
  name: 'change-review',
  description: '对一个 openspec change（或工作区改动）做多维并行评审，每个 finding 过对抗验证后汇总',
  whenToUse: '提交前或移植收尾的质量门禁。args 传 change 目录名；留空则评审工作区未提交改动。',
  phases: [
    { title: 'Scout', detail: '锁定评审范围' },
    { title: 'Review', detail: '多维度并行评审' },
    { title: 'Verify', detail: '对抗验证每个 finding' },
  ],
}

// 本会话 workflow 不提供 StructuredOutput，agent() 的 schema 选项不可用，一律文本返回 + 解析。
// 鲁棒解析：agent 常输出「说明文字 + 代码块 JSON + 补充文字」，简单地取首个 { 到末个 } 会
// 把说明文字包进去导致 JSON.parse 失败。改为扫描所有 (起始{, 结束}) 组合收集候选，
// 再按 wantKey 精准挑选（verify 要 refuted、review 要 findings），最后退回字段最多的候选。
function parseJSON(text, wantKey) {
  if (!text) return null
  const s = String(text).trim()
  const cands = []
  try { cands.push(JSON.parse(s)) } catch (e) {}
  const blocks = s.match(/```(?:json)?[\s\S]*?```/g)
  if (blocks) {
    for (const blk of blocks) {
      const inner = blk.replace(/^```(?:json)?/, '').replace(/```$/, '').trim()
      try { cands.push(JSON.parse(inner)) } catch (e) {}
    }
  }
  for (let a = 0; a < s.length; a++) {
    if (s[a] !== '{') continue
    for (let b = s.length - 1; b > a + 1; b--) {
      if (s[b] !== '}') continue
      try { cands.push(JSON.parse(s.slice(a, b + 1))) } catch (e) {}
    }
  }
  const objs = cands.filter(o => o && typeof o === 'object')
  if (!objs.length) return null
  if (wantKey) {
    const hit = objs.find(o => o[wantKey] !== undefined)
    if (hit) return hit
  }
  return objs.sort((x, y) => Object.keys(y).length - Object.keys(x).length)[0]
}

const NO_TOOL_NOTE = `【输出方式 · 必读】
本环境没有 StructuredOutput 工具，不要调用它，也不要用 searchTools / REPL 去找它。
把结果作为最终回复文本直接输出，只能是一个 JSON（可以放在 json 代码块里，但块外不要写其它文字）。
字段名必须严格照抄模板，不得改名、不得增删字段。`

const COLLAB = `【协作边界 · 铁律】
1. 只读评审：不改任何代码文件，不跑测试，不 git add / commit / push。产出只有 JSON 结论。
2. 外部源码（cpp_lastwar / unity_lastwar）只读，禁止 Write/Edit，也不得用 Bash 间接写入。
3. 只评你那个维度的事；别类问题写进 findings 并标明类别，不要越界深挖。
4. findings 里每条都必须带真实文件:行号证据；没证据的"疑似问题"不要写进去。`

const FINDINGS_TEMPLATE = `{
  "findings": [
    {
      "file": "相对路径",
      "line": "行号或范围",
      "evidence": "真实代码片段或事实，必须是你读到的",
      "why": "为什么算问题",
      "fix_hint": "怎么改",
      "severity": "high 或 medium 或 low"
    }
  ],
  "checked_and_clean": ["本维度已核对且无问题的方面"],
  "uncertain": ["需要人工判断的点"]
}`

const VERDICT_TEMPLATE = `{
  "refuted": true,
  "reason": "推翻或支持的依据",
  "corrections": "若认定不成立，指出错在哪"
}`

const rawChange = typeof args === 'string' ? args : String(args ?? '')
const change = rawChange.trim()

phase('Scout')
const scope = await agent(
  COLLAB + '\n\n' + NO_TOOL_NOTE + '\n\n' +
  '【你的任务：锁定评审范围】\n' +
  (change
    ? '目标 openspec change：' + change + '（目录 openspec/changes/' + change + '/）\n'
    : '未指定 change，请评审工作区未提交的改动。\n') +
  '只执行只读命令（不要改动任何东西）：\n' +
  '- 若指定了 change：读它的 proposal.md / design.md / tasks.md；\n' +
  '  并用 git log --oneline -20 找出该 change 对应的提交（不要只看 HEAD，HEAD 可能是别的改动），\n' +
  '  再用 git show --stat <该提交> 列出改动文件\n' +
  '- 若未指定：用 git status --porcelain 与 git diff --stat 看工作区改动\n\n' +
  '输出 JSON（字段名一字不改）：\n' +
  '{\n' +
  '  "change": "change 名或 workspace",\n' +
  '  "theme": "本次改动的一句话主题",\n' +
  '  "files": ["相对路径", "..."],\n' +
  '  "summary": "改动内容摘要，供后续四个维度评审参考"\n' +
  '}',
  { label: 'scout', phase: 'Scout', agentType: 'gap-analyst' }
)

const scopeObj = parseJSON(scope, 'files')
if (!scopeObj || !Array.isArray(scopeObj.files) || scopeObj.files.length === 0) {
  log('Scout 未锁定到任何文件，评审中止（不要基于空范围假装评审过）')
  return { error: 'empty-scope', change: change, scout_raw: String(scope || '').slice(0, 800) }
}
log('评审范围：' + scopeObj.files.length + ' 个文件 | 主题：' + scopeObj.theme)

const SCOPE_TEXT =
  '本次评审范围（只对这批文件下结论，不要扩大）：\n' +
  '主题：' + scopeObj.theme + '\n' +
  '改动摘要：' + scopeObj.summary + '\n' +
  '文件清单：\n' + (scopeObj.files || []).map(f => '  - ' + f).join('\n')

const DIMENSIONS = [
  {
    key: 'rule-compliance',
    title: '项目红线与已知陷阱',
    agentType: 'rule-compliance-reviewer',
    task: '逐条核对 .codebuddy/rules/ 下五条长期规则（BattleSession 拆分 / Git 边界 / 禁手写单例 / 虚拟线程 / 外部源码只读），\n' +
      '以及 CODEBUDDY.md 列出的已知陷阱（同名类导错包、照抄 C++ 死代码、批量 sed 改坏 CRLF 等）。\n' +
      '另需核对配置管理器是否走注入而不是 static getInstance()。',
  },
  {
    key: 'cpp-fidelity',
    title: '与 C++ 原件语义一致性',
    agentType: 'cpp-archaeologist',
    task: '这批改动若是 C++ 逻辑的移植，核对它与 C++ 原件是否一致：入口、时序、边界条件、常量含义、失败路径。\n' +
      '用 python .codebuddy/scripts/search_cpp_server.py <关键字> --server <token> 定位原件\n' +
      '（服务器不确定的先试 all 或 proto），再 Read 原文逐行比对。\n' +
      '重点：有没有把 C++ 侧没有调用点的死代码也照抄过来。',
  },
  {
    key: 'client-consistency',
    title: '与 Unity 客户端解析/表现的一致性',
    agentType: 'unity-client-archaeologist',
    task: '若改动涉及协议下发（消息字段、msgId、时机），核对客户端是否按此解析：\n' +
      '协议真相用 --server proto 查；客户端处理位置在 unity_lastwar/Assets/Scripts（战斗逻辑在 GameCtrl/GamePlay/）。\n' +
      '找出：字段缺失、量纲/单位不一致、枚举取值不同、下发时机不对。\n' +
      '若本批改动不涉及协议下行，直接返回空 findings 并在 checked_and_clean 里说明。',
  },
  {
    key: 'test-coverage',
    title: '测试覆盖充分性',
    agentType: 'test-backfiller',
    task: '（只读评审，不要执行测试）判断这批改动有没有对应的定向测试：\n' +
      '新增/修改的语义是否被某个 *Test 覆盖；边界与降级路径（空值/池不足/超时）有没有断言；\n' +
      '测试是否依赖执行顺序或真实外部资源。\n' +
      '指出"改了什么但没测到什么"，并给出建议补的用例名。',
  },
  {
    key: 'architecture-principles',
    title: '架构原则与项目级约束',
    agentType: 'architecture-reviewer',
    task: '先全文读 openspec/architecture-principles.md，再按它的「代码评审检查清单」逐条核对本批改动：\n' +
      '通用 SOLID（检查项 1-7）与项目级约束 A1-A10（检查项 8-19）。\n' +
      '重点核对：是否出现上帝类或 BattleSession 混入业务实现（SRP / A1）；\n' +
      '是否依赖抽象而非 new 具体实现、业务单例是否由编译期 DI 图单一入口持有、\n' +
      '战斗内 InBattleController/Service/Dao 是否由 @BattleScope 图构造并注入、未出现 new 这三类契约实例或手写装配器\n' +
      '（check_di_contract_coverage.py 第 4 步纯全量硬门禁按被构造类型契约族判定，值对象/POJO/JDK 创建不受约束）；\n' +
      '是否新增 getInstance() / 容器反查桥接，或残留 Spring 容器注解 / Spring Boot 启动壳 / SpringApplication.run；配置是否只在构造期从 XML 读取（DIP / A2）；\n' +
      '异步是否走 VirtualExecutors（A3）；是否为服务发现加了静态兜底或静默降级（A4）；\n' +
      '共享连接的路由是否按 (namespace, msgId) 判唯一归属、歧义是否报错（A5）；\n' +
      '移植是否完整复刻 C++ 语义且未照抄无调用点死代码（A6）；\n' +
      '对外下发 GUID 是否已剥离 battleId 高位（A7）；序列化/线格式是否与既有契约一致（A8）。\n' +
      '战斗内类是否实现且只实现一个四层契约（InBattleController/Service/Dao/Pojo）、层间依赖是否单向、\n' +
      '契约是否提供跨战斗全局反查入口（BattleSession拆分开发规则.md 4.1）；\n' +
      '进程级 / TCP 会话类是否按 Process* / TcpSession* 四层契约声明且三套作用域不混用（同规则 4.2）；\n' +
      '每条 finding 必须带真实 文件:行号 证据，并在 why 里写明违反的条目号（如 A2 / SRP / 检查项 8）；\n' +
      'A10：新增/修改的 Java 文件是否一文件一主体、未引入嵌套类型/匿名内部类/lambda/方法引用/switch 语法；\n' +
      '检查项 19 四层架构卫生 J1~J8（J8：*Utils 只承载与游戏业务逻辑无关的通用工具、业务 Utils SHALL 归位四层，service 只传主键、状态写走 dao 具名入口）：声明契约的类是否仍混排 static final 常量（应迁到各模块 XxxConsts）、\n' +
      '带 Controller/Service/Dao/Pojo/Facade/Registry/Manager/Repository 后缀的业务类是否声明恰好一个契约、\n' +
      '类名后缀是否与契约层次一致（状态载体不得叫 XxxController）、无 Serializable 语义是否仍写 transient；\n' +
      '核对 scripts/ci/check_layer_hygiene.py（check_all.py 第 11 步）纯全量硬门禁（无基线）是否受影响（规则 4.1.2）；；J5: pojo/dao 层类 SHALL NOT 以字段引用「无契约窄接口且实现类声明 Service/Controller 契约」的隐性反向依赖，按实现类层次判定，无豁免可扩；\n' +
      'J6/J7（change consolidate-battle-state-datasource）：声明 InBattleEntity 的类是否只以基本类型主键做跨实体引用、controller/service 源码是否未出现实体 setter 调用（状态变更走 dao 以主键定位的具名更新入口）；\n' +
      'J9（change decouple-battle-services-from-root）：声明 InBattle* 契约的类是否仍以字段持有 BattleSession 根对象并经 accessor 转发，新增违规是否被 check_layer_hygiene.py 第 11 步纯全量硬门禁直接拦下（无基线文件、无销项分支）；\n' +
      '是否引入 P1/P5/P6 结构变更且本次要走 patch 发布（详见 .codebuddy/rules/JVM热更友好编码规范.md）。\n' +
      '本批不涉及但已核对的条目写进 checked_and_clean，不要留白。',
  },
  {
    key: 'thread-ownership',
    title: '三作用域线程归属与零额外加锁',
    agentType: 'architecture-reviewer',
    task: '先全文读 .codebuddy/rules/线程归属与零额外加锁规则.md，再核对本批改动：\n' +
      '每个业务运行态类 SHALL 声明其作用域（进程级 / TCP 会话级 / 战斗内）与唯一 owner 线程；\n' +
      'SHALL NOT 新增锁 / volatile / 原子类 / 并发容器到业务运行态；\n' +
      '跨线程写 SHALL 经 commandSink 投递具名 Runnable 命令到 owner 线程，SHALL NOT 共享可变对象；\n' +
      'ProcessService / TcpSessionService / InBattleService 空标记接口 SHALL NOT 被当作跨线程许可；\n' +
      '核对 scripts/ci/check_thread_ownership_no_lock.py（check_all.py 第 3 步）与两份基线 STALE 销项是否受影响；\n' +
      '直接 implements InBattle*/Process*/TcpSession* 的类，其契约族作用域 SHALL 与包路径判定一致（contract-scope 交叉校验），\n' +
      '新错位 SHALL NOT 追加进 thread_ownership_contract_scope_allowlist.txt，多契约族 SHALL NOT 声明。\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的规则条目；已核对项写进 checked_and_clean。',
  },
  {
    key: 'process-layer-access',
    title: '进程级四层调用级单向与类 DB 访问模式',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/BattleSession拆分开发规则.md 4.2.1，再核对本批改动：\n' +
      'controller SHALL NOT 在运行期调用 dao 业务方法（装配期 new / configure 注入按 D1 合法）；\n' +
      'service SHALL NOT 反向依赖 controller、dao SHALL NOT 依赖上层；\n' +
      'pojo SHALL 只允许由 dao 以按主键定位的具名增删改查入口访问，\n' +
      'controller/service 源码 SHALL NOT 出现 pojo 类型接收者的状态变更调用；\n' +
      'ProcessPojo SHALL 用 Lombok 且源码只保留字段/构造器/注解（record 由编译器生成不可变访问器，\n' +
      '     属合规例外但仍 SHALL NOT 声明手写方法）；dao 方法签名 SHALL NOT 出现函数式参数；\n' +
      '核对 scripts/ci/check_process_layer_access.py（check_all.py 第 15 步）P1~P4 纯全量硬门禁（无基线文件、无销项分支）是否受影响；\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean。',
  },
  {
    key: 'tcpsession-layer-access',
    title: 'TCP 会话级调用级单向与 dao 完全拥有 pojo 所有权',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/BattleSession拆分开发规则.md 4.2.2，再核对本批改动：\n' +
      'TcpSessionController SHALL NOT 在运行期调用 dao 业务方法（装配期 new / configure 注入合法）；\n' +
      'service 调 dao SHALL 只经 insert/update/delete/query 语句式入口，dao SHALL NOT 依赖上层；\n' +
      'pojo SHALL 完全由 dao 拥有，controller/service 源码 SHALL NOT new / 持有 / 调用 pojo；\n' +
      'TcpSessionPojo SHALL 用 Lombok 且源码只保留字段/构造器/注解；dao 方法签名 SHALL NOT 出现函数式参数；\n' +
      '核对 scripts/ci/check_tcpsession_layer_access.py（check_all.py 第 16 步）T1~T4 纯全量硬门禁（无基线文件、无销项分支）是否受影响；\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean。',
  },
  {
    key: 'cross-family-pojo-access',
    title: '三族交叉 pojo 所有权',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/BattleSession拆分开发规则.md 4.2.3，再核对本批改动：\n' +
      'dao 方法签名 SHALL NOT 返回 pojo 类型；controller/service SHALL NOT new / 持有 / 写本族 pojo，\n' +
      'SHALL NOT 对异族 pojo 调用任何方法或 new 异族 pojo；状态读写 SHALL 走 dao 具名 CRUD 入口，\n' +
      'dao 需要给上层数据 SHALL 返回基本类型或不可变快照；\n' +
      '核对 scripts/ci/check_cross_family_pojo_access.py（check_all.py 第 17 步）X1~X3 与\n' +
      'cross_family_pojo_access_allowlist.txt 只减不增基线的 STALE 销项是否受影响；\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean。',
  },
  {
    key: 'dao-statement-naming',
    title: '进程级 dao 语句式入口命名',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/BattleSession拆分开发规则.md 4.2.1，再核对本批改动：
' +
      'scene-server/.../process/dao/ 下声明 ProcessDao 的具名入口承载类，其 public 方法名
' +
      'SHALL 以 query/update/insert/delete/create 开头；判据 SHALL NOT 检查方法体与 InBattleDao 工厂入口；
' +
      '核对 scripts/ci/check_dao_statement_naming.py（check_all.py 第 20 步）纯全量硬门禁与 MIGRATED_QUERY_DAOS 有限具名集合是否受影响；
' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean.',
  },
  {
    key: 'di-single-track',
    title: '三族 DI 单轨构造',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/禁止手写进程级单例.md 第 6 节，再核对本批改动：\n' +
      'Process*/TcpSession* 的 controller/service/dao SHALL 由编译期图构造（@Inject 或 @Provides），\n' +
      'SHALL NOT 手写 new；每会话/每战斗动态实例 SHALL 由具名 owner 承载者按主键创建；\n' +
      '核对 scripts/ci/check_di_single_track.py（check_all.py 第 18 步）与\n' +
      '第 18 步已转无基线、无销项分支的纯全量硬门禁，核对有无新增构造边；\n' +
      '第 4 步 --enforce-no-new 的 InBattle 纯全量硬门禁 SHALL NOT 被改动；\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean。',
  },
  {
    key: 'no-static-layer-methods',
    title: '四层类禁 static 方法',
    agentType: 'architecture-reviewer',
    task: '先读 .codebuddy/rules/BattleSession拆分开发规则.md 的「四层类禁 static 方法」节，再核对本批改动：
' +
      'InBattle*/Process*/TcpSession* 的 controller/service/dao 类 SHALL NOT 声明 static 方法；
' +
      '作用域内实例 SHALL 由编译期 DI 图构造并经构造器注入，SHALL NOT 用 static 跳过 DI；
' +
      '核对 scripts/ci/check_static_layer_methods.py（check_all.py 第 19 步）与
' +
      '纯全量硬门禁（基线已清零删除），任何 static 方法 SHALL 直接阻断；
' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的判据编号；已核对项写进 checked_and_clean。',
  },
  {
    key: 'hotswap',
    title: 'JVM 热更友好结构',
    agentType: 'hotswap-reviewer',
    task: '先全文读 .codebuddy/rules/JVM热更友好编码规范.md，再逐文件核对本批改动：\n' +
      'H1 一文件一主体（无嵌套类型/匿名内部类）、H2 无 lambda/方法引用、H3 无 switch 语法；\n' +
      '用 git diff origin/main 与 git show origin/main:<file> 对比基线，检查 P1 方法/字段增删、\n' +
      'P5 枚举值增删、P6 extends/implements 变更。\n' +
      '结构变更日常允许（走停服更新），但必须在 why 里写明「若本次走 patch 发布则为阻断项」，\n' +
      '并在 fix_hint 给出拆分两次发布或改走停服更新的建议。\n' +
      '每条 finding 必须带真实 文件:行号 证据；src/test 暂豁免第一层，不要报测试里的 Mockito lambda。\n' +
      '四层架构卫生 J1~J8 由 check_all.py 第 11 步的 check_layer_hygiene.py 独立强制，本维度不重复报。',
  },
  {
    key: 'java-size',
    title: 'Java 源文件规模',
    agentType: 'architecture-reviewer',
    task: '先全文读 .codebuddy/rules/Java源文件规模规范.md，再核对本批改动的手写业务 Java 文件：\n' +
      '单个类 SHALL NOT 超过 2000 有效行、单个方法 SHALL NOT 超过 200 有效行；\n' +
      '有效行只剔除注释与空行（import / package / 字符串 / 文本块都计入）；\n' +
      '只评 src/main/java，src/test 与 target/generated-sources 生成代码不在范围内；\n' +
      '可跑 python scripts/ci/check_java_size.py --all 取全量门禁结论交叉验证；\n' +
      '发现超标 SHALL 报 finding 并在 fix_hint 给出拆分方向，SHALL NOT 建议加进基线放行。\n' +
      '每条 finding 必须带真实 文件:行号 证据；已核对项写进 checked_and_clean。',
  },
  {
    key: 'cross-thread-dispatch',
    title: '跨线程投递仅边界',
    agentType: 'architecture-reviewer',
    task: '先全文读 openspec/specs/cross-thread-dispatch-only/spec.md（未归档时读对应 change 的 delta spec），再核对本批改动：\n' +
      '命令 / 消息投递 SHALL 只发生在跨线程边界；已在 owner 线程内的调用 SHALL 直接调用业务方法，SHALL NOT 构造命令对象再投递；\n' +
      'SHALL NOT 以 userId 反查本场战斗根对象作为同线程调用的参数获取手段；\n' +
      '新增投递调用点 SHALL 注明线程归属，SHALL NOT 追加进 cross_thread_dispatch_allowlist.txt 放行同线程调用；\n' +
      '核对 scripts/ci/check_cross_thread_dispatch.py（check_all.py 第 13 步）的基线 STALE 销项、CALLS_INCREASE 与 MAX_KNOWN_IN_BATTLE_ENTRIES 上限是否受影响；\n' +
      '每个投递点 SHALL 声明 ThreadDispatchRoute 作用域对，方向 SHALL 与 scope_of() 交叉校验、SHALL NOT 与 MessagePeer 混用；\n' +
      '核对 ROUTE_UNDECLARED / ROUTE_MISMATCH / ROUTE_DUPLICATE 判据、基线第 4 字段枚举值，以及 @MessageHandler.dispatch() 经 MessageHandlerManager.resolveDispatch() 桥接成 (方向, 命名空间, msgId) 唯一归属且歧义 fail-fast；\n' +
      '收口五服务时 SHALL 按 @BattleScope 子域 service + 编译期 DI 注入实际依赖，SHALL NOT 注入或传递 BattleSession 根对象。\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的规则条目；已核对项写进 checked_and_clean。',
  },
  {
    key: 'cross-scope-di',
    title: '跨契约族 DI 依赖只读性',
    agentType: 'architecture-reviewer',
    task: '先全文读 .codebuddy/rules/BattleSession拆分开发规则.md 4.1.3 与 openspec/specs/cross-scope-di-immutability/spec.md（未归档时读对应 change 的 delta spec），再核对本批改动：\n' +
      '跨契约族以字段 / 构造参数引用的目标类型 SHALL 为发布后只读（final 类、全 final 字段、无裸数组、无非不可变集合、无写入方法）；\n' +
      '进程级只读快照 SHALL 经 JDK List.copyOf / Map.copyOf 或 Guava ImmutableList.copyOf / ImmutableMap.copyOf 构造期防御性拷贝，SHALL NOT 只靠 final 修饰裸数组字段；\n' +
      'owner 线程独占的可写运行态 SHALL 在清单中显式标注不适用不可变化，SHALL NOT 改成不可变集合；\n' +
      '核对 scripts/ci/check_cross_scope_dependency.py（check_all.py 第 14 步）的 REFS_INCREASE / ARRAY_FIELDS_INCREASE / STALE / READONLY_TARGET_REGISTERED 是否受影响；\n' +
      'SHALL NOT 通过新增基线条目、抬高计数、给持有者加锁或换并发容器放行新增跨族依赖。\n' +
      '每条 finding 带真实 文件:行号 证据并在 why 写明违反的规则条目；已核对项写进 checked_and_clean.',
  },
]

phase('Review')
const results = await pipeline(
  DIMENSIONS,
  (d) => {
    const prompt =
      COLLAB + '\n\n' + NO_TOOL_NOTE + '\n\n' +
      '【评审维度：' + d.title + '】\n\n' + SCOPE_TEXT + '\n\n' +
      '你要做的：\n' + d.task + '\n\n' +
      '输出 JSON（字段名一字不改）：\n' + FINDINGS_TEMPLATE
    return agent(prompt, { label: 'review:' + d.key, phase: 'Review', agentType: d.agentType })
      .then(t => parseJSON(t, 'findings'))
  },
  (parsed, d) => {
    if (!parsed) {
      log('维度 ' + d.key + ' 输出无法解析，视为该维度未覆盖')
      return { dimension: d.key, parseFailed: true, items: [] }
    }
    const fs = Array.isArray(parsed.findings) ? parsed.findings : []
    if (!fs.length) {
      return { dimension: d.key, items: [], clean: parsed.checked_and_clean || [], uncertain: parsed.uncertain || [] }
    }
    return parallel(fs.map(f => () =>
      agent(
        COLLAB + '\n\n' + NO_TOOL_NOTE + '\n\n' +
        '【对抗验证：尝试推翻下面这个 finding】\n' +
        '维度：' + d.title + '\n' +
        'finding：' + JSON.stringify(f, null, 2) + '\n\n' +
        '默认立场是 refuted=true（不成立），除非你打开文件亲自确认后能找到确凿证据支持它。\n' +
        '重点核查：文件与行号是否真实存在、证据是否真的支撑结论、是否把风格偏好当成缺陷、\n' +
        '是否是本维度之外的问题（越界）。\n\n' +
        '只输出下面的 VERDICT JSON，不要输出任何其它结构化报告\n' +
        '（尤其不要输出 violations / checked_and_clean 之类的字段，那些会被判为格式不符）。\n\n' + VERDICT_TEMPLATE,
        { label: 'verify:' + d.key, phase: 'Verify' }
      ).then(v => ({ ...f, dimension: d.key, verdict: parseJSON(v, 'refuted') }))
    )).then(items => ({ dimension: d.key, items: items.filter(Boolean), clean: parsed.checked_and_clean || [], uncertain: parsed.uncertain || [] }))
  }
)

const flats = results.filter(Boolean)
const parseFailed = flats.filter(r => r.parseFailed).map(r => r.dimension)
const allItems = flats.flatMap(r => (r.items || []).map(i => ({ ...i, dimension: i.dimension || r.dimension })))
// 注意：verify 故意不指定 agentType。rule-compliance-reviewer 的系统提示写死了自己的输出格式
// （violations/checked_and_clean/uncertain），会覆盖任务要求的 VERDICT 字段，导致 19 条 finding
// 全部字段不匹配而被判为不成立（2026-10-26 首次试点实测）。对抗验证者用默认 agent 即可。
const confirmed = allItems.filter(i => i.verdict && i.verdict.refuted === false)
const rejected = allItems.filter(i => !i.verdict || i.verdict.refuted !== false)
const dimOf = (r) => r.dimension || 'unknown'
const cleanNotes = flats.flatMap(r => (r.clean || []).map(c => dimOf(r) + ': ' + c))
const uncertain = flats.flatMap(r => (r.uncertain || []).map(c => dimOf(r) + ': ' + c))

const rank = { high: 0, medium: 1, low: 2 }
confirmed.sort((a, b) => (rank[a.severity] ?? 3) - (rank[b.severity] ?? 3))

if (parseFailed.length > 0) {
  log('以下维度未被覆盖：' + parseFailed.join(' / '))
}
log('确认问题 ' + confirmed.length + ' 条（已过对抗验证），推翻 ' + rejected.length + ' 条')

return {
  change: change || 'workspace',
  theme: scopeObj.theme,
  files_reviewed: scopeObj.files,
  confirmed_findings: confirmed.map(c => ({ dimension: c.dimension, severity: c.severity, file: c.file, line: c.line, why: c.why, fix_hint: c.fix_hint })),
  rejected_findings: rejected.map(c => ({ dimension: c.dimension, file: c.file, why: (c.verdict && c.verdict.reason) || '验证输出无法解析' })),
  dimensions_not_covered: parseFailed,
  checked_and_clean: cleanNotes,
  uncertain: uncertain,
}

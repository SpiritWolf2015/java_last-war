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
function parseJSON(text) {
  if (!text) return null
  let s = String(text).trim()
  const fence = s.match(/```(?:json)?\s*([\s\S]*?)```/)
  if (fence) s = fence[1].trim()
  const a = s.indexOf('{')
  const b = s.lastIndexOf('}')
  if (a < 0 || b <= a) return null
  try {
    return JSON.parse(s.slice(a, b + 1))
  } catch (e) {
    return null
  }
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
  '  并用 git log --oneline -10 与 git show --stat HEAD 找出该 change 对应的已提交改动\n' +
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

const scopeObj = parseJSON(scope)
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
      .then(t => parseJSON(t))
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
        '输出 JSON：\n' + VERDICT_TEMPLATE,
        { label: 'verify:' + d.key, phase: 'Verify', agentType: 'rule-compliance-reviewer' }
      ).then(v => ({ ...f, dimension: d.key, verdict: v }))
    )).then(items => ({ dimension: d.key, items: items.filter(Boolean), clean: parsed.checked_and_clean || [], uncertain: parsed.uncertain || [] }))
  }
)

const flats = results.filter(Boolean)
const parseFailed = flats.filter(r => r.parseFailed).map(r => r.dimension)
const allItems = flats.flatMap(r => (r.items || []).map(i => ({ ...i, dimension: i.dimension || r.dimension })))
// 解析失败一律按"不成立"处理，绝不静默当成确认
const confirmed = allItems.filter(i => i.verdict && i.verdict.refuted === false)
const rejected = allItems.filter(i => !i.verdict || i.verdict.refuted !== false)
const cleanNotes = flats.flatMap(r => (r.clean || []).map(c => r.dimension + ': ' + c))
const uncertain = flats.flatMap(r => (r.uncertain || []).map(c => r.dimension + ': ' + c))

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

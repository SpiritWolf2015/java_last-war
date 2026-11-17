export const meta = {
  name: 'porting-survey',
  description: '按 server token 并行考古多个 C++ 服务器模块，产出对应服 details 文档并通过对抗验证',
  whenToUse: '移植前需一次性摸清多个 C++ 模块语义时。args 格式 "[server:]主题1,主题2"，server 为 ss/cs/gs/ls/bs/lg/robot/share/ucore/proto/all，省略则默认 ss。',
  phases: [
    { title: 'Survey', detail: '每模块深挖源码语义' },
    { title: 'Verify', detail: '对抗验证考古结论' },
    { title: 'Write', detail: '回写 details 文档' },
  ],
}

// 本会话的 workflow 运行时**不提供 StructuredOutput 工具**，agent() 的 schema 选项不可用：
// agent 会去找该工具，找不到就把 JSON 写进最终文本，schema 取不到结果 -> 整项判 null
// （2026-10-26 首次试点即因此三模块全灭）。改为：prompt 钉死字段名 + 文本解析。
// 字段名必须在 prompt 里写死，否则各 agent 会各自发挥（实测三个 agent 用了三套字段名）。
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
本环境没有 StructuredOutput 工具，不要去调用它，也不要用 searchTools / REPL 去找它
（实测会浪费大量轮次，还搜出一堆无关工具）。把结果作为最终回复文本直接输出即可。
最终回复只能是一个 JSON，可以放在 json 代码围栏里，但围栏外不要写任何其它文字，
不要写"说明"、"以下是结果"之类的开场白。字段名必须严格照抄模板，
不得改名、不得新增或删减字段（实测放任自流会出现三种不同命名）。`

const SURVEY_TEMPLATE = `{
  "module": "模块名",
  "entry_points": ["相对路径:行号 符号签名", "..."],
  "main_chain": ["步骤1 谁调谁", "步骤2 ..."],
  "algorithm_semantics": "算法语义（数据结构/遍历方式/边界条件/常量含义），不是函数名罗列",
  "design_reason": "为什么这样设计 + 主要优缺点",
  "java_migration_hint": "Java 落点目录 + 需要注意的差异",
  "dead_code_risk": "哪些片段在 C++ 侧查不到调用点",
  "out_of_scope_findings": ["越界发现（只报告不动手）"],
  "confidence": "high 或 medium 或 low"
}`

const VERDICT_TEMPLATE = `{
  "refuted": true,
  "reason": "推翻或支持的依据",
  "corrections": "若认定不成立，指出错在哪、正确结论是什么"
}`

const BRIEF = `【项目约束 · 违反即为缺陷】
1. 外部源码一律只读（C:/lastWar/Server_2015021/cpp_lastwar 与 .../unity_lastwar）：只允许 Read/Grep/Glob，
   禁止 Write/Edit/MultiEdit/格式化/批量替换，也不得用 Bash 或任何其它间接方式写入。
   两者均不受本 Java 项目的 Git 管理，误写无法回滚，是唯一原件。引用一律用绝对路径。
   C++ 文件是 GBK+CRLF，Read 能正确解码。
2. 所有产出只落在 java_last-war 内。
3. 检索 C++ 优先用（注意目录名是 cpp_lastwar，不是 cpp_last-war）：
   通用（跨服务器）：python .codebuddy/scripts/search_cpp_server.py <关键字> --server <token>
   SceneServer 战斗深挖：python .codebuddy/skills/scene-server-details-archivist/scripts/search_scene_server.py <关键字> --include-docs
   文档落点按 server token 路由，见 docs/cppToJava/servers/00-服务器知识库索引与写作约定.md
   两个脚本定位不到 C++ 根都会直接报错退出。SCANNED FILES 为 0 时必须停下来排查，
   不得基于空检索结果下任何结论。
4. 检索范围排除 CommonCPlus/ 与 ThirdFunc/（第三方库，噪声极大，不是移植对象）。
   例外：协议契约在 ThirdFunc/ProtoFile，查协议用 --server proto。
5. 禁止照抄 C++ 死代码：判定某段逻辑值得移植前，先确认它在 C++ 侧确有调用点。
6. 跑 mvn 必须前置 export JAVA_HOME=/d/soft/green/jdk/konaJdk/21（默认是 JDK11，不切必挂）。
7. 禁止 git push 及任何把改动发到远端的动作；也不要 git commit。
8. 红线：BattleSession 只做线程边界+系统装配+facade；虚拟线程必须走 VirtualExecutors；
   禁止手写 static getInstance() 单例。
9. 同名类泛滥，导包前先确认全限定名：MessageHandler / MessageDeserializer /
   SimpleMessageHandler / SerializerFactory 各有 2~3 份。
10. 你只需完成自己那份工作。发现别的模块有问题 -> 写进 out_of_scope_findings，不要自己动手改。`

const SERVERS = ['ss', 'cs', 'gs', 'ls', 'bs', 'lg', 'robot', 'share', 'ucore', 'proto', 'all']

// server token -> 知识库根目录（相对 java_last-war/）。与
// docs/cppToJava/servers/00-服务器知识库索引与写作约定.md 的映射表保持一致，
// 修改时 SHALL 同步该文档与 .codebuddy/rules/移植文档沉淀规则.md 第 0 节。
const DOC_ROOTS = {
  ss: 'docs/cppToJava/battle/SceneServerAnalysis/',
  cs: 'docs/cppToJava/servers/central/',
  ls: 'docs/cppToJava/servers/login/',
  gs: 'docs/cppToJava/servers/gate/',
  bs: 'docs/cppToJava/servers/balance/',
  robot: 'docs/cppToJava/servers/robot/',
  lg: 'docs/cppToJava/servers/log/',
  share: 'docs/cppToJava/servers/common/',
  ucore: 'docs/cppToJava/servers/common/',
  proto: 'docs/cppToJava/servers/common/',
  all: 'docs/cppToJava/servers/common/',
}
// ss 的 00 索引在 details/ 下，其余服在知识库根目录
function docIndex(server) {
  return server === 'ss'
    ? 'docs/cppToJava/battle/SceneServerAnalysis/details/00-索引与写作约定.md'
    : DOC_ROOTS[server] + '00-索引.md'
}

const raw = typeof args === 'string' ? args : String(args ?? '')

// args 支持 "<server>:主题1,主题2" 前缀指定服务器；不指定默认 ss
let server = 'ss'
let body = raw
const pm = raw.match(/^\s*([A-Za-z]+)\s*[:：]/)
if (pm && SERVERS.indexOf(pm[1].toLowerCase()) >= 0) {
  server = pm[1].toLowerCase()
  body = raw.slice(pm[0].length)
}

const modules = body.split(/[,，;；\n]/).map(s => s.trim()).filter(Boolean)

if (!modules.length) {
  log('args 为空：请传 "[server:]主题1,主题2"，例如 "cs:匹配超时,战报" 或 "CSSightMgr,野怪刷新"')
  return { error: 'empty-args' }
}
log('考古服务器 server=' + server + ' | 文档落点 ' + DOC_ROOTS[server] + ' | 目标 ' + modules.length + ' 个：' + modules.join(' / '))

const results = await pipeline(
  modules,
  async (m) => {
    const task =
      BRIEF + '\n\n' + NO_TOOL_NOTE + '\n\n' +
      '【你的任务：C++ 模块考古】\n' +
      '主题：' + m + '\n' +
      '目标服务器 server=' + server + '（映射见你的角色定义；协议用 proto）。\n' +
      '检索请用：python .codebuddy/scripts/search_cpp_server.py <关键字> --server ' + server + '\n' +
      '深挖 C:/lastWar/Server_2015021/cpp_lastwar 下该服务器与该主题相关的实现，回答：\n' +
      '1) 入口类与关键函数（精确到 文件:行号）\n' +
      '2) 主调用链，每一步谁调谁\n' +
      '3) 算法语义（数据结构、遍历方式、边界条件、常量含义），不要只罗列函数名\n' +
      '4) 为什么这样设计，主要优缺点\n' +
      '5) 迁到 Java 时落点在哪（server=' + server + ' 对应 Java 模块的哪一层；ss 为 scene-server 的 world/system/model/service），差异在哪\n' +
      '6) 哪些代码片段在 C++ 侧查不到调用点（可能是死代码，禁止照抄）\n' +
      '先用 --server ' + server + ' 的检索脚本定位，再 Read 原文确认。只写你真正读过的代码。\n' +
      '不要写文件，只返回结论。\n\n' +
      'JSON 模板（字段名一字不改）：\n' + SURVEY_TEMPLATE

    let out = parseJSON(await agent(task, { label: 'survey:' + m, phase: 'Survey', agentType: 'cpp-archaeologist' }))
    if (out) return out
    log('survey:' + m + ' 输出不是合法 JSON，重试一次')
    out = parseJSON(
      await agent(task + '\n\n上次输出不是合法 JSON。这次只输出 JSON 本身，不要任何解释、不要开场白、不要结尾说明。', { label: 'survey-retry:' + m, phase: 'Survey', agentType: 'cpp-archaeologist' })
    )
    if (!out) log('survey:' + m + ' 重试后仍无法解析，丢弃')
    return out
  },
  async (survey, m) => {
    if (!survey) return null
    if (!Array.isArray(survey.entry_points) || survey.entry_points.length === 0 || survey.confidence === 'low') {
      return { ...survey, verdict: { refuted: true, reason: '无源码定位或自评 low confidence，判定不可用' } }
    }
    const task =
      BRIEF + '\n\n' + NO_TOOL_NOTE + '\n\n' +
      '【你的任务：对抗验证】\n' +
      '下面是一份关于 C++ 模块「' + m + '」的考古结论，请尝试推翻它。\n' +
      '默认立场是 refuted=true，除非你打开源码亲自确认后能找到确凿证据支持。\n' +
      '重点核查三类硬伤：\n' +
      'a) 函数/类名是否真实存在，行号是否对得上（编造的符号是最常见失败）\n' +
      'b) 调用链是否断链或方向搞反\n' +
      'c) 被标为有调用点的逻辑，是否真的能找到调用方（死代码判定错误会导致移植无用代码）\n\n' +
      '结论原文：\n' + JSON.stringify(survey, null, 2) + '\n\n' +
      'JSON 模板（字段名一字不改）：\n' + VERDICT_TEMPLATE

    const v = parseJSON(await agent(task, { label: 'verify:' + m, phase: 'Verify', agentType: 'cpp-archaeologist' }))
    // 解析失败按最保守处理：判为不成立，绝不静默当成"验证通过"
    return { ...survey, verdict: v || { refuted: true, reason: '验证 agent 输出无法解析，按不成立处理' } }
  },
  async (survey, m) => {
    if (!survey) return null
    const v = survey.verdict || {}
    const refuted = v.refuted !== false
    const docRoot = DOC_ROOTS[server] || DOC_ROOTS.ss
    const indexPath = docIndex(server)
    const task =
      BRIEF + '\n\n' +
      '【你的任务：回写 details 文档】\n' +
      '本轮 server token = ' + server + '，知识库根目录 = ' + docRoot + '\n' +
      '把下面这份考古结论写成一篇 details 文档。\n' +
      '先读 ' + indexPath + '，\n' +
      '严格按其命名规范（<模块号>-<模块名>-<主题>.md 或 XX.Y.Z- 层级编号）与固定结构\n' +
      '（背景→结论摘要→关键类→主链→技术细节→设计原因→优缺点→Java迁移提示→源码定位）成文。\n' +
      '文档落目录：' + docRoot + 'details/\n' +
      '若已存在同主题文档则只做补充更新，不要覆盖已有内容。\n' +
      '新增文档后同步登记到 ' + indexPath + '。\n' +
      (refuted
        ? '\n注意：该结论未通过对抗验证。必须在文档里显式标注【待确认】段落，列出质疑点：\n' + v.reason + ' ' + (v.corrections || '') + '\n不要把这些存疑内容写成确定结论。\n'
        : '\n该结论已通过对抗验证，可正常成文。\n') +
      '\n考古结论：\n' + JSON.stringify(survey, null, 2) + '\n\n' +
      '最后一行只写文档的相对路径，例如：' + docRoot + 'details/07-小兵刷新-XXX.md'

    const reply = await agent(task, { label: 'write:' + m, phase: 'Write', agentType: 'doc-syncer' })
    const lines = String(reply || '').split(/\r?\n/).map(s => s.trim()).filter(Boolean)
    const path = lines.reverse().find(s => s.includes('details/') && s.endsWith('.md')) || ''
    return { ...survey, doc_path: path }
  }
)

const done = results.filter(Boolean)
const dropped = modules.filter((m, i) => !results[i])
if (dropped.length > 0) {
  log('有 ' + dropped.length + ' 个模块未完成，未覆盖：' + dropped.join(' / '))
}
const flagged = done.filter(r => !r.verdict || r.verdict.refuted !== false)
log('完成 ' + done.length + '/' + modules.length + '，其中 ' + flagged.length + ' 篇带【待确认】标记')

return {
  completed: done.map(r => ({ module: r.module, doc: r.doc_path, refuted: !r.verdict || r.verdict.refuted !== false, confidence: r.confidence })),
  dropped_modules: dropped,
  out_of_scope_findings: done.flatMap(r => (Array.isArray(r.out_of_scope_findings) ? r.out_of_scope_findings : []).map(f => r.module + ': ' + f)),
}

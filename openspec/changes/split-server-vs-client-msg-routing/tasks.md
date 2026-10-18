## 1. 步骤一：注册冲突检测（只加校验，不改索引行为）

- [ ] 1.1 `common/.../handler/MessageHandlerManager.java:41` 的 `registerHandler` 在 put 前检查该 msgId 是否已被占用；已占用则抛 `IllegalStateException`，消息含新旧 handler 的 `getName()` 与 `getClass().getName()`
- [ ] 1.2 全量启动一次（`all-in-one`），收集当前已存在的冲突清单（预期：若 `remove-ss-direct-movedir-handler` 已合入则为空，否则报 SceneServer 16387）
- [ ] 1.3 新增 `common` 单测 `MessageHandlerConflictTest`：构造两个同 msgId 的 handler，断言注册抛 `IllegalStateException` 且不静默覆盖

## 2. 步骤二：引入命名空间并改造索引

- [ ] 2.1 在 `common/.../annotation/MessageHandler.java` 新增 `MessageNamespace` 枚举（`CLIENT` / `SERVER`）及注解属性，默认值 `SERVER`
- [ ] 2.2 `common/.../handler/SimpleMessageHandler.java` 增加 `getMessageNamespace()` 默认方法
- [ ] 2.3 `MessageHandlerManager` 改为 `Map<MessageNamespace, Map<Integer, SimpleMessageHandler>>`；`registerHandler` 按命名空间建表，查表接口增加命名空间参数，保留旧签名委托到默认命名空间以便逐步迁移
- [ ] 2.4 `VirtualThreadServerFramework` 与 `ServerSession` 在分发时按连接来源（客户端连接 vs 服务器间连接）选择命名空间
- [ ] 2.5 为 `gate-server` 全部 handler 标注命名空间
- [ ] 2.6 为 `scene-server` 全部 handler 标注命名空间（除 16385/16386/16387 外，注意其余 `GSToSS` 值）
- [ ] 2.7 为 `central-server` 全部 handler 标注命名空间（重点核对 8193~8197）
- [ ] 2.8 为 `login-server` / `balance-server` 全部 handler 标注命名空间
- [ ] 2.9 适配 `robot-client`：初步按 `CLIENT` 归类（扮演客户端角色），确认其收发两侧均正确
- [ ] 2.10 加启动自检：校验每个 handler 的 msgId 在其声明的命名空间内可解释，异常时列出可疑 handler
- [ ] 2.11 `export JAVA_HOME=/d/soft/green/jdk/konaJdk/21 && mvn clean install -DskipTests` 全量编译通过

## 3. 步骤三：清理语义误导与登记重叠值

- [ ] 3.1 `gate-server/.../handler/CentralMessageForwarder.java:26` 的 8195 注释改为 `GSToCS.MsgID.eMsgToCSFromGS_ReportGCMsg` 语义（**只改注释与常量引用，数值不改**）
- [ ] 3.2 核对 `SceneMessageForwarder` 的注释与常量引用，同样统一为 `GSToSS` 语义
- [ ] 3.3 新增 `MessageNamespaceOverlapTest`：断言 SceneServer 16385/16386/16387 与 CentralServer 8193/8194/8195/8196/8197 在 SERVER 命名空间内各自唯一
- [ ] 3.4 扫描确认是否存在「同一 msgId 在同一服务器既来自客户端又来自服务器」的场景；若有，回到 design.md 的 Open Questions 补充动态判定方案
- [ ] 3.5 核对 `login-server` / `balance-server` 的 GC 与 GS 枚举数值段是否重叠，若有纳入重叠清单与测试

## 4. 验证

- [ ] 4.1 `mvn test` 全量通过（scene-server 163 个、central-server 9 个、common 3 个）
- [ ] 4.2 单独跑 `mvn -pl common "-Dtest=MessageHandlerConflictTest,MessageNamespaceOverlapTest" test`
- [ ] 4.3 重启 `all-in-one`，确认启动日志中不再出现同 msgId 的重复注册
- [ ] 4.4 客户端实连验证：登录 → 大厅驻留 30 秒不掉线 → 点人机对战进战斗（需前两个 change 已合入）

## 5. 收尾

- [ ] 5.1 变更归档（`/opsx:archive`），把 `server-message-routing-namespace` 合入 `openspec/specs/`

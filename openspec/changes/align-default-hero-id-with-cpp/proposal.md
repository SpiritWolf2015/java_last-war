## Why

Java 侧把"地图默认英雄"硬编码成常量 `DEFAULT_HERO_TYPE_ID = 10001`
（`BattleHeroTypeAssigner.java:36`），而 C++ 原件是**按 mapId 从配置里取**的：

```xml
<!-- cpp_lastwar/conf/CSBattleMgr/SSGuideCfg/SS_userHero.xml -->
<userhero><info mapid="1000"><hero>Jinglingnan_6</hero><id>19999</id></info></userhero>
```

即 mapId=1000 的默认英雄是 **19999**，不是 10001。两处偏差：

1. **取值方式不同**：C++ 按地图取（不同地图可以不同），Java 是单一常量
2. **数值不同**：19999 甚至不在机器人英雄池区间 10000~15000 内——
   也就是说真按 C++ 语义取到 19999，它反而不在池里，这个差异需要明确怎么处理

另外文档措辞有连带误导：`tasks.md:13`、`design.md:54`、
`specs/battle-hero-assignment/spec.md:28` 都把 10001 称为"地图默认英雄"，
会引导后来者以为已按地图实现。

（来源：WF-3 评审确认的 medium 级 finding，已过对抗验证。
对抗验证还补了一条硬证据：C++ 配置里 mapid=1000 的回退英雄确为 19999，
且未配置地图时 `GetUserHeroIdByMapId` 返回 0，因此"对齐 C++"在数值层面完全不成立。）

## What Changes

- 确认 Java 侧是否存在等价于 `SS_userHero.xml` 的配置源；有则改为按 mapId 读取，
  无则先补配置装载
- 明确 19999 与机器人池区间（10000~15000）的关系：默认英雄是否必须落在池内
- 同步修正文档措辞（不再把 10001 称为"地图默认英雄"）
- 清理 10001 的多处硬编码，收敛为单一来源

## Capabilities

### New Capabilities

（待实施时确认：可能需要 `battle-default-hero-by-map`。）

### Modified Capabilities

- `battle-hero-assignment`：修改"池为空时回退地图默认英雄"的语义——
  回退值 SHALL 按 mapId 取自配置，而非固定常量

## Impact

- 改 `BattleHeroTypeAssigner` 的回退逻辑 + 可能的配置装载类
- 行为影响：池为空时的回退英雄可能从 10001 变成配置值（如 19999），
  而 19999 不在机器人池内——需确认客户端能否表现该英雄（涉及预加载与配置完整性）
- 依赖：与 `add-bootstrap-hero-variety-tests` 有顺序关系，
  改默认英雄前应先有接入链路测试兜底

> **状态：仅登记，未实施。** 本 change 由 `change-review`（WF-3）评审发现，
> 目前只写 proposal 记录问题与方向；实施前需补 `design.md` / `tasks.md` / `specs/`。
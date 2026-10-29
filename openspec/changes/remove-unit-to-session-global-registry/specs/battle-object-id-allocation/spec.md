# battle-object-id-allocation Specification

## Purpose

约定 battle 内对象 ID（objguid）与效果实例 ID（effectId）的分配规则与对外下发形态，
对齐 C++ `CSSBattle` 的两个 per-battle 计数器：`++m_n64ObjectID`（起点为配置常量
`MiniBattleObjNum`，`SSBattle.h:455` / `SSBattle.cpp:45` / `conf/SSKernel/SSKernelCfg.xml:16`）
与 `++m_n32EffectID`（`SSBattle.cpp:866-870`）；静态建筑沿用 C++ 的
「以配置 `un32ObjIdx` 直接作为 objGUID」（`SSBattle.cpp:1428-1432`）。

## ADDED Requirements

### Requirement: 动态单位 objguid SHALL 是战斗内递增序号，起点由配置给出

动态单位（英雄 / 小兵 / 野怪 / 召唤物 / 祭坛兵）的 objguid SHALL 由本战斗独立计数器递增产生，
SHALL NOT 包含 `battleId` 或其它跨战斗前缀。计数器起点 SHALL 取自配置项 `MiniBattleObjNum`，
首个生成值 SHALL 大于该配置值。
`MiniBattleObjNum` SHALL 大于所有地图配置中出现过的静态 `objIdx` 最大值（当前三张图为 111），
以保证动态计数段与静态段不相交。

#### Scenario: 同一战斗内动态 objguid 互不相同

- **WHEN** 一场战斗连续创建 100 个动态单位
- **THEN** 100 个 objguid SHALL 两两不同
- **AND** 每个 SHALL 大于 `MiniBattleObjNum`

#### Scenario: 不同战斗可复用同一批 objguid

- **WHEN** 同时存在两场战斗且各自创建 10 个动态单位
- **THEN** 两场战斗的 objguid 取值 SHALL 允许相同（与 C++ per-battle 计数语义一致）
- **AND** 两场战斗按 `(battleId, objguid)` 定位单位 SHALL 互不干扰

#### Scenario: 1000 图不会因与静态段相交而丢兵

- **WHEN** 在 objIdx 为 100~111 的地图（1000 图）上开战并持续刷兵
- **THEN** 所有兵线小兵 SHALL 都能成功注册
- **AND** SHALL NOT 出现 objguid 与静态建筑 objIdx 相同的动态单位

### Requirement: 静态建筑 objguid SHALL 等于地图配置的 objIdx

静态建筑 / 静态 NPC 的 objguid SHALL 等于 `SS_MapObjConfig.xml` 中的 `ObjIdx`，
SHALL NOT 叠加 `battleId` 高位；`objIdx <= 0` 时 SHALL 视为非法（返回 0，不注册）。

#### Scenario: 基地的 objguid 与配置一致

- **WHEN** 加载 1001 图（BaseID 1 与 6）
- **THEN** 两个基地的 `getObjectId()` SHALL 分别为 1 与 6
- **AND** 与 C++ `AddNPC(..., rsObjCfg.un32ObjIdx, ...)` 的结果一致

#### Scenario: 非法 objIdx 不产生单位

- **WHEN** 以 `objIdx = 0` 请求生成静态建筑
- **THEN** SHALL 返回 0
- **AND** SHALL NOT 注册任何单位

### Requirement: 对外下发的 objguid SHALL 等于内部 objguid

对外下发（GOAppear、BuffEffect、EmitSkill、RangeEffect、BroadcastBuildingDestory、BattleFinish 等）中的 objguid MUST 等于该单位 getObjectId() 的原值，MUST NOT 经过任何剥离高位的转换层，MUST NOT 存在 clientVisibleObjGuid 之类的出口转换函数。

#### Scenario: 建筑下发值与配置 objIdx 一致

- **WHEN** 下发 1001 图基地（objIdx=1）的出现与摧毁消息
- **THEN** 消息中的 guid / buildingguid SHALL 等于 1
- **AND** 客户端 SHALL 能在本地建筑实体表中查到该实体

### Requirement: 效果实例 ID SHALL 是战斗内 INT32 递增序号且与 objguid 计数独立

效果 / 弹道 / 被动技能实例的唯一 ID SHALL 使用本战斗独立的 INT32 计数器，起点 0，
每次分配的返回值 SHALL 大于 0；计数器达到 `Integer.MAX_VALUE` 时 SHALL 归零后继续。
该计数器 SHALL 与 objguid 计数器相互独立。
对外下发 SHALL 直接使用该序号，SHALL NOT 进行掩码截断或 `System.nanoTime()` 兜底。

#### Scenario: 效果 ID 与 objguid 各自独立递增

- **WHEN** 一场战斗创建 3 个单位并产生 5 个效果
- **THEN** 5 个效果 ID SHALL 为 1..5
- **AND** SHALL 与这 3 个单位的 objguid 无关联

#### Scenario: 下发值不需要截断

- **WHEN** 下发 `EmitSkill` / `BuffEffect` 的 `uniqueid`
- **THEN** 该字段 SHALL 等于分配到的效果实例 ID 原值
- **AND** SHALL NOT 经过 `& 0x7fffffff` 之类的转换

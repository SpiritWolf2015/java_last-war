package com.gzc.just.play.last.war.sceneserver.battle.world;

/**
 * 战斗根对象的全量能力视图：由 BattleSession 统一实现，对外发布 16 个能力域方法。
 *
 * <p>对齐 design D5 / C++ CSSGameUnit 构造器带 CSSBattle*：单位持有战斗级引用是 C++ 原生形态，
 * 要收窄的是类型——从具体战斗根类收成单位实际需要的那组能力。
 * 阶段 C 4.1c' A-4 把 13 个直接父接口重组为 {@link BattleUnitContext}（单位实际需要的
 * 那组能力）与 {@link BattleGuideAccess}；方法集合逐字不变，自身仍不声明方法。
 * 运行时动态对象 SHALL 依赖 {@code BattleUnitContext} 或单个窄接口，SHALL NOT 直接依赖本聚合契约。
 */
public interface BattleContextView extends BattleUnitContext, BattleGuideAccess {
}

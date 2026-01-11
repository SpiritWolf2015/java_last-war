package com.gzc.just.play.last.war.sceneserver.repository;

import org.springframework.data.repository.NoRepositoryBean;

/**
 * 战斗数据访问接口（预留）
 *
 * 说明：当前 `com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo` 是运行时内存模型，
 * 并非 JPA Entity。
 *
 * 如果让 Spring Data JPA 在启动时创建该 Repository，会触发：Not a managed type。
 * 为了不影响 All-in-One / dev 环境启动，先标记为 NoRepositoryBean，暂不参与 Repository 创建。
 *
 * 后续要做战斗持久化：请新建/补齐真正的 `@Entity`（建议放在 `sceneserver.entity` 下），
 * 并重新实现对应 Repository。
 */
@NoRepositoryBean
public interface BattleRepository {
}

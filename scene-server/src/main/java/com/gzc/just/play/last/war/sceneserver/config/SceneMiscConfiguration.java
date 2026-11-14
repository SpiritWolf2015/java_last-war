package com.gzc.just.play.last.war.sceneserver.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 场景服最小散类的显式 bean 清单（8.2d-2-3f 首个子批）。
 *
 * <p>9 个类均无 {@code @Conditional} / {@code @Profile}、无参构造，按
 * {@code @Bean} 显式清单注册；{@code @Autowired} 字段仍由 Spring 对
 * {@code @Bean} 返回对象处理，SHALL NOT 引入双轨入口。
 * 带 {@code @Profile("!test")} 的 3 个类（{@code SceneNettyServer} /
 * {@code SceneCfgSyncService} / {@code SceneServerConnector}）不在本批，
 * 条件语义 SHALL NOT 丢失。
 */
@Configuration
public class SceneMiscConfiguration {

    /** 构造 AI 管理器（保持原 Spring 默认 bean 名 AIManager）。 */
    @Bean("AIManager")
    public AIManager aiManager() {
        return new AIManager();
    }

    /** 构造战斗会话注册表。 */
    @Bean
    public BattleSessionRegistry battleSessionRegistry() {
        return new BattleSessionRegistry();
    }

    /** 构造玩家网络注册表。 */
    @Bean
    public UserNetRegistry userNetRegistry() {
        return new UserNetRegistry();
    }

    /** 构造默认仇恨策略。 */
    @Bean
    public DefaultHatePolicy defaultHatePolicy() {
        return new DefaultHatePolicy();
    }

    /** 构造重连装配器。 */
    @Bean
    public BattleReconnectAssembler battleReconnectAssembler() {
        return new BattleReconnectAssembler();
    }

    /** 构造特殊动作应用服务。 */
    @Bean
    public BattleSpecialActionAppService battleSpecialActionAppService() {
        return new BattleSpecialActionAppService();
    }

    /** 构造战斗道具服务。 */
    @Bean
    public BattleGoodsService battleGoodsService() {
        return new BattleGoodsService();
    }

    /** 构造战复应用服务。 */
    @Bean
    public BattleRecoveryAppService battleRecoveryAppService() {
        return new BattleRecoveryAppService();
    }

    /** 构造被动技能配置管理器。 */
    @Bean
    public PassiveSkillConfigManager passiveSkillConfigManager() {
        return new PassiveSkillConfigManager();
    }
}

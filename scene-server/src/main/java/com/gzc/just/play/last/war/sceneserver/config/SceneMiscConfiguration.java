package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.process.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.process.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.process.UserNetRegistry;

/**
 * 场景服最小散类的显式 bean 清单（8.2d-2-3f 首个子批）。
 *
 * <p>4 个类由工厂方法按依赖参数构造注入，字段上 SHALL NOT 残留 {@code @Inject}；
 * 无参构造仅兼容历史测试反射注入，SHALL NOT 作为第二套装配入口。
 * 另有 3 个类（{@code SceneNettyServer} / {@code SceneCfgSyncService} /
 * {@code SceneServerConnector}）不在本批，条件语义 SHALL NOT 丢失。
 */
public class SceneMiscConfiguration {

    private final SceneMiscComponent component = SceneMiscComponent.create();

    /** 构造 AI 管理器（沿用既有显式 bean 名 AIManager）。 */
    public AIManager aiManager() {
        return new AIManager();
    }

    /** 构造战斗会话注册表。 */
    public BattleSessionRegistry battleSessionRegistry() {
        return component.battleSessionRegistry();
    }

    /** 构造玩家网络注册表。 */
    public UserNetRegistry userNetRegistry() {
        return component.userNetRegistry();
    }

    /** 构造默认仇恨策略。 */
    public DefaultHatePolicy defaultHatePolicy() {
        return new DefaultHatePolicy();
    }

    /** 构造重连装配器。 */
    public BattleReconnectAssembler battleReconnectAssembler() {
        return new BattleReconnectAssembler();
    }

    /** 构造被动技能配置管理器。 */
    public PassiveSkillConfigManager passiveSkillConfigManager(ConfigPayloadCodec configPayloadCodec) {
        PassiveSkillConfigManager manager = component.passiveSkillConfigManager();
        manager.configureCodec(configPayloadCodec);
        return manager;
    }
}

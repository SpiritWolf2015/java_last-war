package com.gzc.just.play.last.war.sceneserver.config;

import com.gzc.just.play.last.war.common.config.cs.ConfigPayloadCodec;
import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSessionRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleCommandExecutor;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;

/**
 * 场景服最小散类的显式 bean 清单（8.2d-2-3f 首个子批）。
 *
 * <p>4 个类由工厂方法按依赖参数构造注入，字段上 SHALL NOT 残留 {@code @Inject}；
 * 无参构造仅兼容历史测试反射注入，SHALL NOT 作为第二套装配入口。
 * 另有 3 个类（{@code SceneNettyServer} / {@code SceneCfgSyncService} /
 * {@code SceneServerConnector}）不在本批，条件语义 SHALL NOT 丢失。
 */
public class SceneMiscConfiguration {

    /** 构造 AI 管理器（沿用既有显式 bean 名 AIManager）。 */
    public AIManager aiManager() {
        return new AIManager();
    }

    /** 构造战斗会话注册表。 */
    public BattleSessionRegistry battleSessionRegistry() {
        return new BattleSessionRegistry();
    }

    /** 构造玩家网络注册表。 */
    public UserNetRegistry userNetRegistry() {
        return new UserNetRegistry();
    }

    /** 构造默认仇恨策略。 */
    public DefaultHatePolicy defaultHatePolicy() {
        return new DefaultHatePolicy();
    }

    /** 构造重连装配器。 */
    public BattleReconnectAssembler battleReconnectAssembler() {
        return new BattleReconnectAssembler();
    }

    /** 构造特殊动作应用服务。 */
    public BattleSpecialActionAppService battleSpecialActionAppService(BattleCommandExecutor battleCommandExecutor) {
        return new BattleSpecialActionAppService(battleCommandExecutor);
    }

    /** 构造战斗道具服务。 */
    public BattleGoodsService battleGoodsService(BattleCommandExecutor battleCommandExecutor) {
        return new BattleGoodsService(battleCommandExecutor);
    }

    /** 构造战复应用服务。 */
    public BattleRecoveryAppService battleRecoveryAppService(BattleCommandExecutor battleCommandExecutor) {
        return new BattleRecoveryAppService(battleCommandExecutor);
    }

    /** 构造被动技能配置管理器。 */
    public PassiveSkillConfigManager passiveSkillConfigManager(ConfigPayloadCodec configPayloadCodec) {
        return new PassiveSkillConfigManager(configPayloadCodec);
    }
}

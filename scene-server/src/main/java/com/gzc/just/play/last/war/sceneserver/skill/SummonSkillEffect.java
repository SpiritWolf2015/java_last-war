package com.gzc.just.play.last.war.sceneserver.skill;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameObjectService;
import com.gzc.just.play.last.war.sceneserver.battle.system.GameUnitQueryService;
import com.gzc.just.play.last.war.sceneserver.battle.system.Vector3Service;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleEffectChainAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleIdentityAccess;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleNotifyGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleOutboundGateway;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleUnitSpaceLookup;
import com.gzc.just.play.last.war.sceneserver.battle.world.GameUnitWriteDao;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitCapabilityProvider;
import com.gzc.just.play.last.war.sceneserver.config.EffectConfig;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;

/** SummonSkillEffect：由 SkillEffectFactory 的匿名 SkillEffect 拆分出的顶层效果类。 */
public class SummonSkillEffect extends SkillEffect {

    private final GameUnitQueryService gameUnitQueryService = new GameUnitQueryService();

    private final GameUnitWriteDao gameUnitWriteDao = new GameUnitWriteDao();

    private final GameObjectService gameObjectService = new GameObjectService();

    private final Vector3Service vector3Service = new Vector3Service();

    private static final Logger LOGGER = LoggerFactory.getLogger(SummonSkillEffect.class);

    private final SkillEffectFactory owner;

    private final EffectConfig config;

    private final GameUnit caster;

    private final List<GameUnit> targets;

    private final long currentTime;

    private final UnitCapabilityProvider capabilityProvider;

    public SummonSkillEffect(SkillEffectFactory owner, EffectConfig config, GameUnit caster,
        List<GameUnit> targets, long currentTime, UnitCapabilityProvider capabilityProvider) {
        super(config, caster, targets, currentTime);
        this.owner = owner;
        this.config = config;
        this.caster = caster;
        this.targets = targets;
        this.currentTime = currentTime;
        this.capabilityProvider = capabilityProvider;
    }

    @Override
    protected void onBegin() {
        BattleIdentityAccess identity = gameUnitQueryService.getIdentity(caster);
        BattleEffectChainAccess effectChain = gameUnitQueryService.getEffectChain(caster);
        BattleUnitSpaceLookup space = gameUnitQueryService.getUnitSpace(caster);
        BattleOutboundGateway outbound = capabilityProvider.getOutbound(caster);
        BattleNotifyGateway notifyGateway = gameUnitQueryService.getNotifyGateway(caster);
        if (identity == null) {
            LOGGER.warn("SUMMON skipped (no session): caster={} effectId={} name={}",
                caster.getObjectId(), config.getEffectId(), config.getEffectName());
            return;
        }

        int lifeTimeMs = Math.max(0, config.getDuration());

        java.util.List<Integer> npcTypeIds = (config.getSummonNpcTypeIds() != null)
            ? config.getSummonNpcTypeIds()
            : java.util.Collections.emptyList();
        java.util.List<Integer> npcNums = (config.getSummonNums() != null)
            ? config.getSummonNums()
            : java.util.Collections.emptyList();

        // 兼容旧映射：若未解析到结构化数组，则回退 baseValue/maxTargets。
        if (npcTypeIds.isEmpty() || npcNums.isEmpty()) {
            npcTypeIds =
                java.util.Collections.singletonList(Math.max(1, Math.round(config.getBaseValue())));
            npcNums = java.util.Collections.singletonList(Math.max(1, config.getMaxTargets()));
        }

        Position masterPos = gameObjectService.getPosition(caster);
        Vector3 dirSnap = (this.chainDir != null) ? this.chainDir
            : gameObjectService.getDirection(caster);

        Position tarPos = masterPos;
        int wayType = config.getSummonWayType();
        if (wayType == 1) {
            // DistDir：施法距离 + 朝向（对齐 C++ eSummonType_DistDir）
            int distCfg = config.getSummonDistance();
            if (masterPos != null && dirSnap != null && distCfg != 0) {
                Vector3 nd = new Vector3(dirSnap.x, dirSnap.y, dirSnap.z);
                vector3Service.normalize(nd);
                tarPos = new Position(
                    masterPos.getX() + nd.getX() * distCfg,
                    masterPos.getY(),
                    masterPos.getZ() + nd.getZ() * distCfg);
            }
        } else if (wayType == 2) {
            // Tarpos：目标位置（对齐 C++ eSummonType_Tarpos）
            if (this.chainPos != null) {
                tarPos = new Position(this.chainPos.getX(), this.chainPos.getY(), this.chainPos.getZ());
            }
        }

        Vector3 cdir = gameObjectService.getDirection(caster);

        int spawnIndex = 0;
        for (int i = 0; i < npcTypeIds.size() && i < npcNums.size(); i++) {
            Integer idObj = npcTypeIds.get(i);
            Integer numObj = npcNums.get(i);

            int npcTypeId = (idObj != null) ? idObj : 0;
            int num = (numObj != null) ? numObj : 0;
            if (npcTypeId <= 0 || num <= 0) {
                continue;
            }

            for (int j = 0; j < num; j++) {
                long objGuid = identity.nextSummonObjGuid();
                if (objGuid <= 0) {
                    continue;
                }

                NPC npc = effectChain.getUnitFactory().createNpc(
                    objGuid,
                    npcTypeId,
                    (config.getEffectName() != null ? config.getEffectName() : "Summon") + "_"
                        + npcTypeId,
                    caster.getCamp(),
                    200,
                    0,
                    20,
                    5,
                    4);

                npc.setMasterGuid(caster.getObjectId());
                if (cdir != null) {
                    gameObjectService.setDirection(npc, cdir);
                }

                // 对齐 C++ ResetPos/GetAroundFreePos：召唤出生点要可落。
                Position base = tarPos != null ? tarPos : masterPos;
                double bx = base != null ? base.getX() : caster.getPosX();
                double by = base != null ? base.getY() : caster.getPosY();
                double bz = base != null ? base.getZ() : caster.getPosZ();

                // 简单环形散开，避免重叠（距离单位同 GameUnit 的坐标系）。
                double angle = identity.getRandom().nextDouble() * Math.PI * 2.0;
                double dist = 0.8 + (spawnIndex * 0.35);
                Position desired = new Position(
                    bx + Math.cos(angle) * dist,
                    by,
                    bz + Math.sin(angle) * dist);

                Position fixed = space.resetPos(desired, objGuid, true, true, 8);
                gameObjectService.setPosition(npc, fixed != null ? fixed : desired);

                // 对齐 C++ SetObjTotalLife
                gameUnitWriteDao.setSummonTotalLife(npc, lifeTimeMs, startTime);

                if (!space.registerUnit(npc)) {
                    // 对齐 C++：召唤物创建失败时不再发 SummonEffect / SummonLife
                    // （否则客户端会出现「有表现、世界内没有」的幽灵召唤物）
                    LOGGER.warn("[SUMMON] register summon npc failed (duplicate objGuid): objGuid={}",
                        objGuid);
                    continue;
                }

                // 对齐 C++ SendSummonMsg：SummonEffect + SummonLife
                // 直接调用 sendMsgToAllWatcher（对齐 C++ SendMsgToAllWatcher）
                long casterGuid = caster.getObjectId();
                com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.SummonEffect summonMsg =
                    com.gzc.just.play.last.war.protobuf.gs.gstogc.GSToGC.SummonEffect.newBuilder()
                        .setMsgid(
                            GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect)
                        .setGuid(casterGuid)
                        .setEffectid(config.getEffectId())
                        .setNpcguid(objGuid)
                        .build();
                outbound.sendMsgToAllWatcher(casterGuid, summonMsg,
                    GSToGC.MsgID.eMsgToGCFromGS_NotifySkillModelSummonEffect_VALUE);

                notifyGateway.notifySummonLifeTime(
                    caster.getObjectId(),
                    objGuid,
                    lifeTimeMs,
                    lifeTimeMs,
                    gameObjectService.getPosition(npc),
                    gameObjectService.getDirection(npc));

                spawnIndex++;
            }
        }

    }

    @Override
    protected boolean onUpdate(long currentTime, int tickSpan) {
        return true;
    }

    @Override
    protected void onEnd() {
        // no-op
    }
}

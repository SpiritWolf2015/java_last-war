package com.gzc.just.play.last.war.sceneserver.battle.layer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.RecordComponent;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.AIConfig;
import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.ai.AIState;
import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorNode;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.HeroRobotAiController;
import com.gzc.just.play.last.war.sceneserver.ai.NPCBehavior;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.ai.factory.BattleAiFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAbsorbAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAbsorbingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAcquireTargetAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConfigManager;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAiConstants;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAttackingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotAutoAttackingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotBeHurtedCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotBuyItemAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotCheckAttackTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotControlCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotCpBiggerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotDeadCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyHeroAttackFriendHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyHeroHPLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotEnemyTargetHpLowerThanHitCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFriendHeroHurtedCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFullFuryCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotFuryExpersionAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotGameInStartTimeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasAbsorbMonsterCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasCpForAbsorbCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasCpToBuyItemCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasEmptyAbsorbSlotCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasEnemyHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasItemToBuyCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasSelfAltarCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHasTargetCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHaveSkillByTypeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroBehaviorTreeFactory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroInSpringCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotHeroNumLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotIdleAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotInAttackRangeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotLevelBiggerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMonsterTypeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveByPathAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMoveToLockedTargetAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotMovingCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNoEnemyCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNoEnemyHeroCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNotBeHurtCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotNotSilenceCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPathRuntimeSupport;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPrepareSkillCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotPutAltarMonsterAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotRandomCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotRestrainCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSelfHPLowerCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillHasCostCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillInDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillMemory;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillNotCdCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillOutDistCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotSkillTypeCheckCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotStopMoveAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotTransHomeAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotTransHomeCondition;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUseSkillAction;
import com.gzc.just.play.last.war.sceneserver.ai.robot.RobotUsingSkillCondition;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeCalculator;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeModifier;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeType;
import com.gzc.just.play.last.war.sceneserver.attribute.AttributeValue;
import com.gzc.just.play.last.war.sceneserver.attribute.HeroAttribute;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionAppService;
import com.gzc.just.play.last.war.sceneserver.battle.action.BattleSpecialActionMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatAppService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleCombatMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.BattleUnitCombatService;
import com.gzc.just.play.last.war.sceneserver.battle.combat.HeroAutoAttackSupport;
import com.gzc.just.play.last.war.sceneserver.battle.combat.HeroSkillChaseSupport;
import com.gzc.just.play.last.war.sceneserver.battle.di.BattleSeed;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainFacade;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectChainService;
import com.gzc.just.play.last.war.sceneserver.battle.effect.BattleEffectManager;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleEntryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleHeroTypeAssigner;
import com.gzc.just.play.last.war.sceneserver.battle.entry.BattleReconnectAssembler;
import com.gzc.just.play.last.war.sceneserver.battle.finish.BattleFinishRulesService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.goods.BattleGoodsService;
import com.gzc.just.play.last.war.sceneserver.battle.heartbeat.BattleHeartbeatManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleCoordinator;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleMapNpcManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleSession;
import com.gzc.just.play.last.war.sceneserver.battle.manager.BattleTickDispatcher;
import com.gzc.just.play.last.war.sceneserver.battle.manager.EnhancedBattleSessionManager;
import com.gzc.just.play.last.war.sceneserver.battle.manager.SessionLifecycleState;
import com.gzc.just.play.last.war.sceneserver.battle.manager.UserNetInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleMessageContext;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattlePlayer;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleRecord;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleState;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfo;
import com.gzc.just.play.last.war.sceneserver.battle.model.BattleUserInfoId;
import com.gzc.just.play.last.war.sceneserver.battle.model.EnterBattleResult;
import com.gzc.just.play.last.war.sceneserver.battle.model.UnitMovementState;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementAppService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleMovementMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattlePathCacheService;
import com.gzc.just.play.last.war.sceneserver.battle.move.BattleUnitMovementService;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveDirResult;
import com.gzc.just.play.last.war.sceneserver.battle.move.MoveRejectStateSyncService;
import com.gzc.just.play.last.war.sceneserver.battle.move.NavigationService;
import com.gzc.just.play.last.war.sceneserver.battle.phase.BattlePhaseAppService;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageOutbound;
import com.gzc.just.play.last.war.sceneserver.battle.processor.BattleMessageRouter;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAbsorbMonsterMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskAutoAttackMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskBuyRebornHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskEnterBattleMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGasExplosionMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskGuideStepCompMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskLockTargetMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveDirMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMoveGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskMovePosMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskQuickBattleEndMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSelectRunePageMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskSellGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskStopMoveMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskTrySelectHeroMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseGoodsMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.AskUseSkillMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.GuideStepCompGuideMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportAltarStrawSolderMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.processor.handler.ReportLoadBattleCompleteMessageHandler;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryAppService;
import com.gzc.just.play.last.war.sceneserver.battle.recovery.BattleRecoveryMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattlePlayerStateMessageService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleService;
import com.gzc.just.play.last.war.sceneserver.battle.service.BattleSyncAllBattleInfoService;
import com.gzc.just.play.last.war.sceneserver.battle.space.BattleSpaceService;
import com.gzc.just.play.last.war.sceneserver.battle.system.ActionStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleEffectTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleGuideEventService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleHurtRuleService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleNotifyService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattlePassiveTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleRobotAiTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSightTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleSpawnSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitBehaviorService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitEventBridgeService;
import com.gzc.just.play.last.war.sceneserver.battle.system.BattleUnitTickSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.GuideBattleEventRule;
import com.gzc.just.play.last.war.sceneserver.battle.system.MovementSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.RobotAiSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SightSystem;
import com.gzc.just.play.last.war.sceneserver.battle.system.SkillStateSyncSystem;
import com.gzc.just.play.last.war.sceneserver.battle.target.DefaultHatePolicy;
import com.gzc.just.play.last.war.sceneserver.battle.target.TargetSelectionService;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleMath;
import com.gzc.just.play.last.war.sceneserver.battle.util.BattleThreadGateHelper;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerMembershipService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattlePlayerRuntimeService;
import com.gzc.just.play.last.war.sceneserver.battle.world.BattleWorldLifecycleService;
import com.gzc.just.play.last.war.sceneserver.battle.world.PlayerRegistry;
import com.gzc.just.play.last.war.sceneserver.battle.world.UnitRegistry;
import com.gzc.just.play.last.war.sceneserver.buff.AttributeModificationRecord;
import com.gzc.just.play.last.war.sceneserver.buff.BuffInstance;
import com.gzc.just.play.last.war.sceneserver.damage.CombatResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageCalculator;
import com.gzc.just.play.last.war.sceneserver.damage.DamageResult;
import com.gzc.just.play.last.war.sceneserver.damage.DamageType;
import com.gzc.just.play.last.war.sceneserver.effect.BuffEffect;
import com.gzc.just.play.last.war.sceneserver.effect.DamageEffect;
import com.gzc.just.play.last.war.sceneserver.effect.FlyEffect;
import com.gzc.just.play.last.war.sceneserver.effect.HealEffect;
import com.gzc.just.play.last.war.sceneserver.effect.LeadingEffect;
import com.gzc.just.play.last.war.sceneserver.effect.LinkEffect;
import com.gzc.just.play.last.war.sceneserver.effect.RangeEffect;
import com.gzc.just.play.last.war.sceneserver.effect.StatusEffect;
import com.gzc.just.play.last.war.sceneserver.effect.StatusType;
import com.gzc.just.play.last.war.sceneserver.effect.SwitchEffect;
import com.gzc.just.play.last.war.sceneserver.effect.factory.BattleEffectFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObject;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectType;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Position;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.Vector3;
import com.gzc.just.play.last.war.sceneserver.gameobject.factory.BattleUnitFactory;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnitType;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.NPC;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsConfig;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsManager;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsType;
import com.gzc.just.play.last.war.sceneserver.goods.GoodsUseSystem;
import com.gzc.just.play.last.war.sceneserver.goods.InventoryItem;
import com.gzc.just.play.last.war.sceneserver.move.MoveManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathFinder;
import com.gzc.just.play.last.war.sceneserver.move.astar.AStarPathResult;
import com.gzc.just.play.last.war.sceneserver.move.astar.GridNavMap;
import com.gzc.just.play.last.war.sceneserver.move.astar.MapFileNavMapLoader;
import com.gzc.just.play.last.war.sceneserver.move.astar.NavMapManager;
import com.gzc.just.play.last.war.sceneserver.move.astar.TriBlockDir;
import com.gzc.just.play.last.war.sceneserver.move.astar.WorldPoint;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfig;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillConfigManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillInstance;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillManager;
import com.gzc.just.play.last.war.sceneserver.passive.PassiveSkillTriggerType;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectBloodSeek;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectConfig;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectFactory;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRebound;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectRelive;
import com.gzc.just.play.last.war.sceneserver.passive.effect.PassiveEffectType;
import com.gzc.just.play.last.war.sceneserver.sight.bridge.CssSightSourceAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSight;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.CssSightMgr;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightMsgType;
import com.gzc.just.play.last.war.sceneserver.sight.cssight.SightType;
import com.gzc.just.play.last.war.sceneserver.sight.notify.SightNotifyService;
import com.gzc.just.play.last.war.sceneserver.sight.object.BuffSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.GameUnitSightAdapter;
import com.gzc.just.play.last.war.sceneserver.sight.object.LinkSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.PassiveSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.RangeSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.object.VirtualSightObject;
import com.gzc.just.play.last.war.sceneserver.sight.registry.DefaultSightRegistryCenter;
import com.gzc.just.play.last.war.sceneserver.skill.Skill;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffect;
import com.gzc.just.play.last.war.sceneserver.skill.SkillEffectFactory;
import com.gzc.just.play.last.war.sceneserver.skill.SkillState;
import com.gzc.just.play.last.war.sceneserver.skill.SkillType;

/**
 * 战斗内四层契约的静态检查：层次声明唯一、依赖单向、契约不引入跨战斗共享状态。
 *
 * <p>覆盖 {@code battle-layer-contract} 与 {@code battle-layer-dao-service-declaration} 的
 * 全部 scenario。用反射枚举本 change 触及的战斗内类清单，不依赖 classpath 扫描库；
 * 新增战斗内类时须同步加入清单，否则该检查会提示遗漏。
 */
@DisplayName("战斗内四层契约：层次声明与单向依赖静态检查")
class BattleLayerContractTest {

    private static final List<Class<?>> CONTRACTS = List.of(
        InBattleController.class, InBattleService.class, InBattleDao.class, InBattlePojo.class);

    private static final List<Class<?>> CONTROLLER_CLASSES = List.of(
        BattleMessageRouter.class, BattleMessageOutbound.class,
        AskAbsorbMonsterMessageHandler.class, AskAttackMessageHandler.class,
        AskAutoAttackMessageHandler.class, AskBuyGoodsMessageHandler.class,
        AskBuyRebornHeroMessageHandler.class, AskEnterBattleMessageHandler.class,
        AskGasExplosionMessageHandler.class, AskGuideStepCompMessageHandler.class,
        AskLockTargetMessageHandler.class, AskMoveDirMessageHandler.class,
        AskMoveGoodsMessageHandler.class, AskMovePosMessageHandler.class,
        AskQuickBattleEndMessageHandler.class, AskSelectHeroMessageHandler.class,
        AskSelectRunePageMessageHandler.class, AskSellGoodsMessageHandler.class,
        AskStopMoveMessageHandler.class, AskTrySelectHeroMessageHandler.class,
        AskUseGoodsMessageHandler.class, AskUseSkillMessageHandler.class,
        GuideStepCompGuideMessageHandler.class, ReportAltarStrawSolderMessageHandler.class,
        ReportLoadBattleCompleteMessageHandler.class);

    private static final List<Class<?>> SERVICE_CLASSES = List.of(
        BattleSpecialActionAppService.class, BattleCombatAppService.class,
        BattleSpecialActionMessageService.class,
        BattleCombatMessageService.class,
        BattleUnitCombatService.class,
        BattleUnitMovementService.class,
        BattleEffectChainService.class, BattleEntryAppService.class,
        BattleEntryMessageService.class,
        BattleFinishRulesService.class, BattleGoodsMessageService.class, BattleGoodsRuleService.class,
        BattleGoodsService.class,
        BattleMovementAppService.class, BattlePathCacheService.class,
        BattleMovementMessageService.class,
        MoveRejectStateSyncService.class, NavigationService.class,
        BattlePhaseAppService.class, BattleRecoveryAppService.class,
        BattleRecoveryMessageService.class,
        BattlePlayerStateMessageService.class, BattleService.class,
        BattleSyncAllBattleInfoService.class, BattleSpaceService.class,
        ActionStateSyncSystem.class, BattleEffectTickSystem.class, BattleGuideEventService.class,
        BattleHurtRuleService.class, BattleNotifyService.class, BattlePassiveTickSystem.class,
        BattleRobotAiTickSystem.class, BattleSightTickSystem.class, BattleSpawnSystem.class,
        BattleUnitEventBridgeService.class, BattleUnitTickSystem.class, BattleUnitBehaviorService.class,
        MovementSyncSystem.class,
        RobotAiSystem.class, SightSystem.class, SkillStateSyncSystem.class,
        TargetSelectionService.class, BattlePlayerMembershipService.class,
        BattlePlayerRuntimeService.class, BattleWorldLifecycleService.class,
        SightNotifyService.class, CssSightMgr.class, CssSightSourceAdapter.class,
        BuffSightObject.class, GameUnitSightAdapter.class, LinkSightObject.class,
        PassiveSightObject.class, RangeSightObject.class, VirtualSightObject.class,
        AStarPathFinder.class, MapFileNavMapLoader.class, NavMapManager.class,
        BattleUnitFactory.class, GoodsUseSystem.class, MoveManager.class,
        AttributeCalculator.class, HeroAttribute.class, AttributeModificationRecord.class,
        BuffInstance.class, DamageCalculator.class,
        BuffEffect.class, DamageEffect.class, FlyEffect.class, HealEffect.class,
        LeadingEffect.class, LinkEffect.class, RangeEffect.class, StatusEffect.class,
        SwitchEffect.class, BattleEffectFactory.class,
        PassiveSkillConfigManager.class, PassiveSkillInstance.class, PassiveSkillManager.class,
        PassiveEffectBloodSeek.class, PassiveEffectFactory.class, PassiveEffectRebound.class,
        PassiveEffectRelive.class, Skill.class, SkillEffect.class, SkillEffectFactory.class,
        BehaviorNode.class, ActionNode.class, ConditionNode.class, SelectorNode.class, SequenceNode.class,
        RobotAbsorbAction.class, RobotAbsorbingCondition.class, RobotAcquireTargetAction.class,
        RobotAttackingCondition.class, RobotAutoAttackAction.class,
        RobotAutoAttackingCondition.class, RobotBeHurtedCondition.class, RobotBuyItemAction.class,
        RobotCheckAttackTargetCondition.class, RobotControlCondition.class, RobotCpBiggerCondition.class,
        RobotDeadCondition.class, RobotEnemyHeroAttackFriendHeroCondition.class,
        RobotEnemyHeroHPLowerCondition.class, RobotEnemyTargetHpLowerThanHitCondition.class,
        RobotFriendHeroHurtedCondition.class, RobotFullFuryCondition.class, RobotFuryExpersionAction.class,
        RobotGameInStartTimeCondition.class, RobotHasAbsorbMonsterCondition.class,
        RobotHasCpForAbsorbCondition.class, RobotHasCpToBuyItemCondition.class,
        RobotHasEmptyAbsorbSlotCondition.class, RobotHasEnemyHeroCondition.class,
        RobotHasItemToBuyCondition.class,
        RobotHasSelfAltarCondition.class, RobotHasTargetCondition.class,
        RobotHaveSkillByTypeCondition.class, RobotHeroInSpringCondition.class,
        RobotHeroNumLowerCondition.class, RobotIdleAction.class, RobotInAttackRangeCondition.class,
        RobotLevelBiggerCondition.class, RobotMonsterTypeCondition.class, RobotMoveByPathAction.class,
        RobotMoveToLockedTargetAction.class, RobotMovingCondition.class, RobotNoEnemyCondition.class,
        RobotNoEnemyHeroCondition.class, RobotNotBeHurtCondition.class, RobotNotSilenceCondition.class,
        RobotPrepareSkillCondition.class, RobotPutAltarMonsterAction.class, RobotRandomCondition.class,
        RobotRestrainCondition.class, RobotSelfHPLowerCondition.class, RobotSkillHasCostCondition.class,
        RobotSkillInDistCondition.class, RobotSkillNotCdCondition.class, RobotSkillOutDistCondition.class,
        RobotSkillTypeCheckCondition.class, RobotStopMoveAction.class, RobotTransHomeAction.class,
        RobotTransHomeCondition.class, RobotUseSkillAction.class, RobotUsingSkillCondition.class,
        AIConfig.class, AIManager.class, BehaviorTree.class, HeroRobotAiController.class,
        NPCBehavior.class, BattleAiFactory.class, RobotAiConfigManager.class,
        RobotHeroBehaviorTreeFactory.class, RobotPathRuntimeSupport.class, RobotSkillMemory.class,
        HeroAutoAttackSupport.class, HeroSkillChaseSupport.class, BattleEffectManager.class,
        BattleHeroTypeAssigner.class, BattleReconnectAssembler.class, BattleLifecycleState.class,
        BattleRecord.class, GuideBattleEventRule.class, BattleMath.class, BattleThreadGateHelper.class,
        BattleEffectChainFacade.class, BattleHeartbeatManager.class, BattleLifecycleCoordinator.class,
        BattleMapNpcManager.class, BattleTickDispatcher.class);

    private static final List<Class<?>> DAO_CLASSES = List.of(
        UnitRegistry.class, PlayerRegistry.class, CssSight.class, DefaultSightRegistryCenter.class,
        GridNavMap.class, GoodsManager.class);

    private static final List<Class<?>> POJO_CLASSES = List.of(
        BattleSeed.class, BattleUserInfo.class, BattleInfo.class,
        EnterBattleResult.class,
        GameObject.class, GameUnit.class, Hero.class, NPC.class,
        SightMsgType.class, SightType.class,
        GameObjectCamp.class, GameObjectType.class, Position.class, Vector3.class,
        GameUnitType.class, GoodsConfig.class, GoodsType.class, InventoryItem.class,
        AStarPathResult.class, TriBlockDir.class, WorldPoint.class,
        AttributeType.class, AttributeModifier.class, AttributeValue.class,
        CombatResult.class, DamageResult.class, DamageType.class, StatusType.class,
        PassiveSkillTriggerType.class, PassiveSkillConfig.class,
        PassiveEffectType.class, PassiveEffectConfig.class, SkillState.class, SkillType.class,
        AIState.class, RobotAiConstants.class,
        UserNetInfo.class, BattleMessageContext.class, BattlePlayer.class, BattleUserInfoId.class,
        UnitMovementState.class, MoveDirResult.class, DefaultHatePolicy.class,
        SessionLifecycleState.class, BattleState.class);

    /**
     * D1 允许保留在 pojo 的登记方法：状态刷新原语、事件通知原语、只读值查询、
     * 监听器集合原语与基于自身字段的纯值计算 helper。
     *
     * <p>按类显式登记，依据 design D1 / D8 / D11；未登记方法仍按前缀白名单判定，
     * 故新增业务方法若未先迁移就会被 pojoClassesHaveNoBusinessMethods 拦下。
     * 本名单 SHALL NOT 用于放行控制流 / 跨对象协作 / 时间 / IO / 状态变更业务方法。
     */
    private static final Map<Class<?>, Set<String>> D1_ALLOWED_METHODS = Map.of(
        GameUnit.class, Set.of(
            // D1 纯值计算：private static，无实例状态可改
            "sanitizeOffset", "applyPositionOffset", "classifyHurtSourceType", "normalizePermille",
            // D1 / D8 只读值查询：基于自身字段、不修改状态、不跨对象协作
            "ifCanImpact", "sumDamageTakenForRobotAi",
            // D11 状态刷新原语：按传入时间刷新自身字段，被 getter 与 combat service 共用
            "updateShieldState",
            // 监听器集合原语：等价于集合字段的 add 访问器
            "addListener",
            // 事件通知原语：单行监听器转发，由 battle/combat 与 battle/move 的 service 调用
            "notifyDamageTaken", "notifyHealthRestored", "notifyManaRestored",
            "notifyDead", "notifyRevived", "notifyMoved", "notifyKillAchieved"),
        Hero.class, Set.of(
            // D1 纯值计算：道具特殊位 / 数量 / 狂暴状态的归一化
            "normalizeGoodsSpecialFlag", "normalizeGoodsCount", "normalizeFuryState"),
        BattleInfo.class, Set.of(
            // 容器 add 原语：等价于 playerInfos 字段的 put 访问器
            "addBattleUser"));

    /**
     * D13 值对象原语：基于自身字段的纯值计算、返回新对象的复制与等价字段 setter 的状态刷新原语。
     *
     * <p>按类显式登记，与 {@link #D1_ALLOWED_METHODS} 并列但互不影响；D1 名单及其注释口径保持不变。
     * 本名单 SHALL NOT 用于放行控制流 / 跨对象协作 / 时间 / IO 等业务逻辑方法。
     * 语言结构（record 组件访问器、枚举静态工厂）按结构通用判定，不在此登记。
     */
    private static final Map<Class<?>, Set<String>> VALUE_OBJECT_PRIMITIVES = Map.of(
        Vector3.class, Set.of(
            // D13 纯值计算：返回新对象或标量，不修改自身
            "add", "subtract", "dot", "cross", "scale", "multiply", "normalized", "length", "angleTo",
            // D13 状态刷新原语：原地归一化自身字段，等价向量值的 setter
            "normalize"),
        Position.class, Set.of(
            // D13 纯值计算：基于自身坐标求距离与方向
            "distance", "directionTo"),
        InventoryItem.class, Set.of(
            // D13 状态刷新原语：等价 quantity 字段的 setter
            "addQuantity", "reduceQuantity",
            // D13 对象复制：返回新实例，不修改自身
            "clone"),
        AttributeModifier.class, Set.of(
            // D13 状态刷新原语：deactivate 等价 active 字段的 setter；update 按传入时间判定并刷新 active
            "update", "deactivate"),
        AttributeValue.class, Set.of(
            // D13 状态刷新原语：resetModification 清零自身修正值；add* 等价修正值字段的累加 setter
            "resetModification", "addModificationValue", "addPercentModification",
            // D13 对象复制：返回新实例，不修改自身
            "clone"),
        PassiveSkillConfig.class, Set.of(
            // D13 容器 add 原语：等价于集合字段的 add 访问器
            "addTriggerType", "addPassiveEffect"),
        PassiveEffectConfig.class, Set.of(
            // D13 纯值计算：基于自身字段的千分比钳制
            "clampPermille"));

    /**
     * 允许保留的静态字段：进程级无状态用途，不承载战斗运行态，按类与字段名显式登记。
     *
     * <p>唯一项为告警节流开关；确属跨战斗共享状态的静态字段 SHALL NOT 登记在此。
     * 每项 SHALL 在目标类确有声明，由 fourLayerClassesHoldNoCrossBattleState 校验。
     */
    private static final Map<Class<?>, Set<String>> ALLOWED_STATIC_STATE = Map.of(
        DamageCalculator.class, Set.of("LEGACY_DAMAGE_API_WARNED"));

    /**
     * 已知违规的跨战斗共享状态：SHALL 由后续 change 修复并从本清单移除，SHALL NOT 新增登记项。
     *
     * <p>唯一项为进程级全局黑板；本清单只让新增断言在当前基线可闭环，不代表该状态合规。
     * 登记项 SHALL 在目标类确有声明，由 fourLayerClassesHoldNoCrossBattleState 校验。
     */
    private static final Map<Class<?>, Set<String>> KNOWN_CROSS_BATTLE_STATE_GAPS = Map.of(
        RobotSkillMemory.class, Set.of("MEM"));

    /** 全局反查入口的方法名关键词（小写比较）；返回自身类型的静态工厂不在此列。 */
    private static final List<String> GLOBAL_LOOKUP_NAMES = List.of(
        "getinstance", "getbybattle", "forbattle", "ofbattle", "findbybattle", "findby",
        "getcurrent", "currentbattle", "global", "lookup", "resolvebattle", "getbattlebyid");

    @Test
    @DisplayName("全库实现任一层次契约的 public 类 SHALL 已登记在四层清单中")
    void everyContractImplementorIsRegistered() throws Exception {
        Set<Class<?>> listed = new HashSet<>();
        listed.addAll(CONTROLLER_CLASSES);
        listed.addAll(SERVICE_CLASSES);
        listed.addAll(DAO_CLASSES);
        listed.addAll(POJO_CLASSES);
        List<String> missing = new ArrayList<>();
        for (Class<?> cls : scanSceneServerClasses()) {
            if (cls.isInterface() || !Modifier.isPublic(cls.getModifiers())) {
                continue;
            }
            if (CONTRACTS.stream().anyMatch(contract -> contract.isAssignableFrom(cls))
                && !listed.contains(cls)) {
                missing.add(cls.getName());
            }
        }
        assertTrue(missing.isEmpty(), "classes declaring a layer contract but not registered: " + missing);
    }

    @Test
    @DisplayName("本 change 触及的每个战斗内类恰好实现一个层次契约")
    void everyTouchedClassDeclaresExactlyOneLayer() {
        List<Class<?>> all = new ArrayList<>();
        all.addAll(CONTROLLER_CLASSES);
        all.addAll(SERVICE_CLASSES);
        all.addAll(DAO_CLASSES);
        all.addAll(POJO_CLASSES);
        for (Class<?> cls : all) {
            long declared = CONTRACTS.stream().filter(contract -> contract.isAssignableFrom(cls)).count();
            assertEquals(1, declared, cls.getName() + " must declare exactly one layer contract");
        }
    }

    @Test
    @DisplayName("消息入口类只声明 controller 层")
    void controllerClassesDeclareOnlyController() {
        for (Class<?> cls : CONTROLLER_CLASSES) {
            assertTrue(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("service 层类只声明 InBattleService")
    void serviceClassesDeclareOnlyService() {
        for (Class<?> cls : SERVICE_CLASSES) {
            assertTrue(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("dao 层类只声明 InBattleDao")
    void daoClassesDeclareOnlyDao() {
        for (Class<?> cls : DAO_CLASSES) {
            assertTrue(InBattleDao.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleController.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattleService.class.isAssignableFrom(cls), cls.getName());
            assertFalse(InBattlePojo.class.isAssignableFrom(cls), cls.getName());
        }
    }

    @Test
    @DisplayName("契约接口仍为空标记接口，无字段、无静态方法（不构成全局反查入口）")
    void contractsAreEmptyMarkersWithoutGlobalLookup() {
        for (Class<?> contract : CONTRACTS) {
            assertTrue(contract.isInterface(), contract.getName());
            assertEquals(0, contract.getDeclaredMethods().length, contract.getName());
            assertEquals(0, contract.getDeclaredFields().length, contract.getName());
        }
        assertTrue(BattleMessageHandler.class.isInterface());
        assertEquals(1, BattleMessageHandler.class.getInterfaces().length);
        assertEquals(InBattleController.class, BattleMessageHandler.class.getInterfaces()[0]);
    }

    @Test
    @DisplayName("pojo 层不反向依赖 controller / service 层")
    void pojoDoesNotDependOnUpperLayers() {
        for (Class<?> pojo : POJO_CLASSES) {
            for (Field field : pojo.getDeclaredFields()) {
                assertFalse(isUpperLayer(field.getType()),
                    pojo.getName() + " field " + field.getName() + " must not depend on upper layers");
            }
            for (Constructor<?> constructor : pojo.getDeclaredConstructors()) {
                for (Class<?> parameter : constructor.getParameterTypes()) {
                    assertFalse(isUpperLayer(parameter),
                        pojo.getName() + " constructor parameter " + parameter.getName()
                            + " must not depend on upper layers");
                }
            }
        }
    }

    @Test
    @DisplayName("service 层不反向依赖 controller 层")
    void serviceDoesNotDependOnController() {
        for (Class<?> cls : SERVICE_CLASSES) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class));
        }
    }

    @Test
    @DisplayName("dao 层不反向依赖 controller / service 层")
    void daoDoesNotDependOnUpperLayers() {
        for (Class<?> cls : DAO_CLASSES) {
            assertNoUpperLayerTypes(cls, List.of(InBattleController.class, InBattleService.class));
        }
    }

    @Test
    @DisplayName("controller 层不直接持有战斗状态容器；service 层不含 playerId 反查依赖")
    void upperLayersDoNotBypassServiceBoundary() {
        for (Class<?> controller : CONTROLLER_CLASSES) {
            for (Field field : controller.getDeclaredFields()) {
                assertFalse(field.getType() == UnitRegistry.class || field.getType() == BattleSession.class,
                    controller.getName() + " field " + field.getName() + " must not hold a battle state container");
            }
        }
        for (Class<?> service : List.of(BattleGoodsMessageService.class, BattleCombatMessageService.class,
            BattleSpecialActionMessageService.class, BattleRecoveryMessageService.class,
            BattleMovementMessageService.class, BattleEntryMessageService.class,
            BattlePlayerStateMessageService.class)) {
            for (Field field : service.getDeclaredFields()) {
                assertFalse(field.getType() == EnhancedBattleSessionManager.class,
                    "service must not resolve battle sessions by playerId");
            }
        }
    }

    @Test
    @DisplayName("四层实现类 SHALL NOT 持有跨战斗共享运行态（静态可变字段）")
    void fourLayerClassesHoldNoCrossBattleState() {
        assertStaticStateRegistrationsAreDeclared(ALLOWED_STATIC_STATE);
        assertStaticStateRegistrationsAreDeclared(KNOWN_CROSS_BATTLE_STATE_GAPS);
        for (Class<?> cls : allLayerClasses()) {
            for (Field field : cls.getDeclaredFields()) {
                if (!Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                boolean mutable = !Modifier.isFinal(field.getModifiers())
                    || isMutableStaticState(field.getType());
                if (!mutable) {
                    continue;
                }
                boolean exempt = ALLOWED_STATIC_STATE.getOrDefault(cls, Set.of()).contains(field.getName())
                    || KNOWN_CROSS_BATTLE_STATE_GAPS.getOrDefault(cls, Set.of()).contains(field.getName());
                assertTrue(exempt,
                    cls.getName() + " field " + field.getName() + " holds cross-battle shared state");
            }
        }
    }

    @Test
    @DisplayName("四层实现类 SHALL NOT 暴露静态全局反查入口")
    void fourLayerClassesExposeNoGlobalLookup() {
        for (Class<?> cls : allLayerClasses()) {
            for (Method method : cls.getDeclaredMethods()) {
                if (!Modifier.isStatic(method.getModifiers()) || !Modifier.isPublic(method.getModifiers())) {
                    continue;
                }
                String lowerName = method.getName().toLowerCase(Locale.ROOT);
                boolean lookup = GLOBAL_LOOKUP_NAMES.stream().anyMatch(lowerName::contains)
                    || method.getReturnType() == BattleSession.class
                    || method.getReturnType() == UnitRegistry.class;
                assertFalse(lookup,
                    cls.getName() + "." + method.getName() + " must not expose a global battle lookup");
            }
        }
    }

    @Test
    @DisplayName("两场战斗的 pojo 实例状态互不影响")
    void twoBattlesHaveIsolatedPojoState() {
        BattleSeed first = new BattleSeed(101L, "Battle-A", 112L, BattleInfo.BattleType.MATCH, null, null);
        BattleSeed second = new BattleSeed(202L, "Battle-B", 112L, BattleInfo.BattleType.GUIDE1, null, null);
        assertEquals(101L, first.getBattleId());
        assertEquals(202L, second.getBattleId());
        assertFalse(first.getBattleType() == second.getBattleType());

        BattleInfo firstBattle = new BattleInfo();
        BattleInfo secondBattle = new BattleInfo();
        firstBattle.setBattleId(101L);
        firstBattle.setStatus(BattleState.IN_PROGRESS);
        secondBattle.setBattleId(202L);
        secondBattle.setStatus(BattleState.LOADING);
        assertEquals(101L, firstBattle.getBattleId());
        assertEquals(202L, secondBattle.getBattleId());
        assertEquals(BattleState.IN_PROGRESS, firstBattle.getStatus());
        assertEquals(BattleState.LOADING, secondBattle.getStatus());

        BattleUserInfo firstUser = new BattleUserInfo();
        BattleUserInfo secondUser = new BattleUserInfo();
        firstUser.setUserId(1001L);
        firstUser.setKills(5);
        secondUser.setUserId(2002L);
        assertEquals(1001L, firstUser.getUserId());
        assertEquals(2002L, secondUser.getUserId());
        assertEquals(5, firstUser.getKills());
        assertEquals(0, secondUser.getKills());
    }

    /** 四层清单的全部实现类，供跨战斗状态与全局反查断言复用。 */
    private static List<Class<?>> allLayerClasses() {
        List<Class<?>> all = new ArrayList<>();
        all.addAll(CONTROLLER_CLASSES);
        all.addAll(SERVICE_CLASSES);
        all.addAll(DAO_CLASSES);
        all.addAll(POJO_CLASSES);
        return all;
    }

    /** 判定静态字段类型是否为可承载运行态的可变容器。 */
    private static boolean isMutableStaticState(Class<?> type) {
        if (Collection.class.isAssignableFrom(type) || Map.class.isAssignableFrom(type)) {
            return true;
        }
        String name = type.getName();
        return name.startsWith("java.util.concurrent.atomic.")
            || name.contains("Cache") || name.contains("Registry");
    }

    /** 校验静态状态 / 已知缺口登记项在目标类确有声明，防止登记腐化。 */
    private static void assertStaticStateRegistrationsAreDeclared(Map<Class<?>, Set<String>> registry) {
        for (Map.Entry<Class<?>, Set<String>> entry : registry.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredFields())
                .map(Field::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                assertTrue(declared.contains(name),
                    entry.getKey().getSimpleName() + "." + name + " 未在类中声明，登记项已失效");
            }
        }
    }

    /** 扫描 sceneserver 包下全部顶层类（纯 JDK，跳过内部类；接口与非 public 类由调用方过滤）。 */
    private static List<Class<?>> scanSceneServerClasses() throws Exception {
        String pkg = "com.gzc.just.play.last.war.sceneserver";
        String path = pkg.replace('.', '/');
        ClassLoader loader = BattleLayerContractTest.class.getClassLoader();
        List<Class<?>> result = new ArrayList<>();
        List<String> unloadable = new ArrayList<>();
        for (URL root : Collections.list(loader.getResources(path))) {
            if (!"file".equals(root.getProtocol())) {
                unloadable.add(root.toString());
                continue;
            }
            Path dir = Paths.get(root.toURI());
            try (Stream<Path> walk = Files.walk(dir)) {
                for (Path file : walk.filter(p -> p.toString().endsWith(".class")).toList()) {
                    String relative = dir.relativize(file).toString();
                    String name = relative.substring(0, relative.length() - ".class".length())
                        .replace(File.separatorChar, '.');
                    if (name.contains("$")) {
                        continue;
                    }
                    try {
                        result.add(Class.forName(pkg + "." + name, false, loader));
                    } catch (ClassNotFoundException | LinkageError e) {
                        unloadable.add(name);
                    }
                }
            }
        }
        assertTrue(unloadable.isEmpty(), "classpath roots or classes could not be loaded: " + unloadable);
        assertFalse(result.isEmpty(), "classpath scan returned no classes under sceneserver");
        return result;
    }

    /** 检查类的字段、构造参数与方法签名，确保不引用上层契约的实现类型。 */
    private static void assertNoUpperLayerTypes(Class<?> cls, List<Class<?>> upperLayers) {
        for (Field field : cls.getDeclaredFields()) {
            assertNoUpperLayerType(cls, "field " + field.getName(), field.getType(), upperLayers);
        }
        for (Constructor<?> constructor : cls.getDeclaredConstructors()) {
            Class<?>[] parameters = constructor.getParameterTypes();
            for (int i = 0; i < parameters.length; i++) {
                assertNoUpperLayerType(cls, "ctor param " + i, parameters[i], upperLayers);
            }
        }
        for (Method method : cls.getDeclaredMethods()) {
            assertNoUpperLayerType(cls, "method " + method.getName() + " return",
                method.getReturnType(), upperLayers);
            Class<?>[] parameters = method.getParameterTypes();
            for (int i = 0; i < parameters.length; i++) {
                assertNoUpperLayerType(cls, "method " + method.getName() + " param " + i,
                    parameters[i], upperLayers);
            }
        }
    }

    /** 断言单个类型不属于任一上层契约。 */
    private static void assertNoUpperLayerType(Class<?> cls, String where, Class<?> type,
        List<Class<?>> upperLayers) {
        for (Class<?> upper : upperLayers) {
            assertFalse(upper.isAssignableFrom(type),
                cls.getName() + " " + where + " (" + type.getName() + ") must not depend on "
                    + upper.getSimpleName());
        }
    }

    @Test
    @DisplayName("pojo 层实现类不承载业务逻辑")
    void pojoClassesHaveNoBusinessMethods() {
        for (Class<?> pojo : POJO_CLASSES) {
            for (Method method : pojo.getDeclaredMethods()) {
                if (method.isSynthetic()) {
                    continue;
                }
                assertTrue(isAccessorOrValueQuery(method),
                    pojo.getName() + "." + method.getName() + " must be a plain accessor in a pojo");
            }
        }
    }

    @Test
    @DisplayName("D1 登记原语在对应类确有声明，且不与前缀白名单重复")
    void d1AllowedMethodsAreDeclaredAndNonRedundant() {
        assertFalse(D1_ALLOWED_METHODS.isEmpty(), "D1 登记名单不应为空");
        for (Map.Entry<Class<?>, Set<String>> entry : D1_ALLOWED_METHODS.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                assertTrue(declared.contains(name),
                    entry.getKey().getSimpleName() + "." + name + " 未在类中声明，登记项已失效");
                assertFalse(name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
                    || name.startsWith("has") || name.startsWith("can"),
                    entry.getKey().getSimpleName() + "." + name + " 已被前缀白名单覆盖，登记冗余");
            }
        }
    }

    @Test
    @DisplayName("D13 值对象原语在对应类确有声明，且不与前缀白名单重复")
    void valueObjectPrimitivesAreDeclaredAndNonRedundant() {
        assertFalse(VALUE_OBJECT_PRIMITIVES.isEmpty(), "值对象原语清单不应为空");
        for (Map.Entry<Class<?>, Set<String>> entry : VALUE_OBJECT_PRIMITIVES.entrySet()) {
            Set<String> declared = Arrays.stream(entry.getKey().getDeclaredMethods())
                .map(Method::getName)
                .collect(Collectors.toSet());
            for (String name : entry.getValue()) {
                assertTrue(declared.contains(name),
                    entry.getKey().getSimpleName() + "." + name + " 未在类中声明，登记项已失效");
                assertFalse(name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
                    || name.startsWith("has") || name.startsWith("can"),
                    entry.getKey().getSimpleName() + "." + name + " 已被前缀白名单覆盖，登记冗余");
            }
        }
    }

    /** 判定方法是否为 pojo 允许的访问器、只读值查询、登记原语或语言结构。 */
    private static boolean isAccessorOrValueQuery(Method method) {
        String name = method.getName();
        Class<?> owner = method.getDeclaringClass();
        if (D1_ALLOWED_METHODS.getOrDefault(owner, Set.of()).contains(name)) {
            return true;
        }
        // 枚举由编译器生成的 values()/valueOf() 非 synthetic，属语言结构而非业务逻辑
        if (owner.isEnum() && (name.equals("values") || name.equals("valueOf"))) {
            return true;
        }
        // D13 值对象原语：按类显式登记的纯值计算 / 状态刷新 / 对象复制
        if (VALUE_OBJECT_PRIMITIVES.getOrDefault(owner, Set.of()).contains(name)) {
            return true;
        }
        // D13 record 组件访问器：编译器生成、无 get 前缀，等价 getter
        if (owner.isRecord() && Arrays.stream(owner.getRecordComponents())
            .map(RecordComponent::getName).anyMatch(component -> component.equals(name))) {
            return true;
        }
        // D13 枚举静态工厂：fromXxx 静态查表，不修改状态、不跨对象协作
        if (owner.isEnum() && Modifier.isStatic(method.getModifiers()) && name.startsWith("from")) {
            return true;
        }
        return name.startsWith("get") || name.startsWith("set") || name.startsWith("is")
            || name.startsWith("has") || name.startsWith("can") || name.equals("equals")
            || name.equals("hashCode") || name.equals("toString");
    }

    private static boolean isUpperLayer(Class<?> type) {
        return InBattleController.class.isAssignableFrom(type) || InBattleService.class.isAssignableFrom(type);
    }
}

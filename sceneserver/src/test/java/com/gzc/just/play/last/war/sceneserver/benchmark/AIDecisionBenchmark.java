package com.gzc.just.play.last.war.sceneserver.benchmark;

import com.gzc.just.play.last.war.sceneserver.ai.AIManager;
import com.gzc.just.play.last.war.sceneserver.ai.NPCBehavior;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.infra.Blackhole;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

/**
 * AI决策基准测试
 * 
 * 测试目标: 500 AI decisions/sec
 * 期望延迟: < 2ms per decision
 * 
 * 运行方式:
 * mvn clean test -Dtest=AIDecisionBenchmark
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@State(Scope.Thread)
@Warmup(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 10, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 2)
public class AIDecisionBenchmark {
    
    private AIManager aiManager;
    private List<GameUnit> npcList;
    private List<GameUnit> playerList;
    
    @Setup(Level.Trial)
    public void setup() {
        // 初始化AI管理器
        aiManager = new AIManager(1000); // 最多1000个AI实体
        
        // 创建NPC列表
        npcList = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            GameUnit npc = new GameUnit(1000 + i, "NPC_" + i);
            npc.setHealth(500);
            npc.setBaseAttack(50);
            npc.setBaseDefense(30);
            
            // 为每个NPC创建AI行为
            NPCBehavior behavior = new NPCBehavior(npc);
            aiManager.registerAI(1000 + i, behavior);
            
            npcList.add(npc);
        }
        
        // 创建玩家列表作为潜在目标
        playerList = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            GameUnit player = new GameUnit(100 + i, "Player_" + i);
            player.setHealth(1000);
            player.setBaseAttack(100);
            playerList.add(player);
        }
    }
    
    @Benchmark
    public void benchmarkSingleAIDecision(Blackhole blackhole) {
        // 单个AI的决策
        GameUnit npc = npcList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            int action = behavior.makeDecision(playerList);
            blackhole.consume(action);
        }
    }
    
    @Benchmark
    public void benchmarkAIDecisionWithComplexLogic(Blackhole blackhole) {
        // 复杂决策逻辑 - 包括寻路、目标选择等
        GameUnit npc = npcList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            // 查找最近的敌人
            GameUnit target = behavior.findNearestEnemy(playerList);
            // 评估战斗力
            int decision = behavior.evaluateCombat(npc, target);
            blackhole.consume(decision);
        }
    }
    
    @Benchmark
    public void benchmarkMultipleAIDecisions(Blackhole blackhole) {
        // 多个AI并发决策
        int totalDecisions = 0;
        for (GameUnit npc : npcList) {
            NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
            if (behavior != null) {
                int action = behavior.makeDecision(playerList);
                totalDecisions += action;
            }
        }
        blackhole.consume(totalDecisions);
    }
    
    @Benchmark
    public void benchmarkBehaviorTreeEvaluation(Blackhole blackhole) {
        // 行为树评估
        GameUnit npc = npcList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            boolean result = behavior.evaluateBehaviorTree();
            blackhole.consume(result);
        }
    }
    
    @Benchmark
    public void benchmarkStateTransition(Blackhole blackhole) {
        // AI状态转换
        GameUnit npc = npcList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            behavior.updateState("CHASE");
            String currentState = behavior.getCurrentState();
            blackhole.consume(currentState);
        }
    }
    
    @Benchmark
    public void benchmarkPathfinding(Blackhole blackhole) {
        // 寻路计算
        GameUnit npc = npcList.get(0);
        GameUnit target = playerList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            List<int[]> path = behavior.findPath(npc.getPosition(), target.getPosition());
            blackhole.consume(path != null ? path.size() : 0);
        }
    }
    
    @Benchmark
    public void benchmarkDecisionCaching(Blackhole blackhole) {
        // 缓存决策效果测试
        GameUnit npc = npcList.get(0);
        NPCBehavior behavior = aiManager.getAIBehavior(npc.getId());
        if (behavior != null) {
            int decision1 = behavior.makeDecision(playerList);
            int decision2 = behavior.makeDecision(playerList); // 可能使用缓存
            blackhole.consume(decision1 == decision2);
        }
    }
    
    @Benchmark
    public void benchmarkConcurrentAIUpdate(Blackhole blackhole) {
        // 并发AI更新
        aiManager.updateAllAI(playerList);
        blackhole.consume(aiManager.getActiveAICount());
    }
    
    /**
     * 性能目标:
     * - AI决策: 500 ops/sec
     * - 平均延迟: 2ms
     * - 支持实体: 1000+ NPCs
     */
    public static void main(String[] args) throws RunnerException {
        Options opt = new OptionsBuilder()
                .include(AIDecisionBenchmark.class.getSimpleName())
                .result("ai-benchmark-results.json")
                .resultFormat(org.openjdk.jmh.results.format.ResultFormatType.JSON)
                .build();
        
        new Runner(opt).run();
    }
}

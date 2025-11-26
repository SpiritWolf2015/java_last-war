package com.gzc.just.play.last.war.sceneserver.benchmark;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.openjdk.jmh.annotations.*;
import org.openjdk.jmh.runner.Runner;
import org.openjdk.jmh.runner.RunnerException;
import org.openjdk.jmh.runner.options.Options;
import org.openjdk.jmh.runner.options.OptionsBuilder;

import java.util.*;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

/**
 * AI决策性能基准测试
 * 
 * 测试目标:
 * - AI决策: 500 ops/sec
 * - 平均延迟: < 2ms
 * - 99% 延迟: < 10ms
 */
@BenchmarkMode(Mode.Throughput)
@OutputTimeUnit(TimeUnit.SECONDS)
@State(Scope.Thread)
@Warmup(iterations = 3, time = 1, timeUnit = TimeUnit.SECONDS)
@Measurement(iterations = 5, time = 1, timeUnit = TimeUnit.SECONDS)
@Fork(value = 1)
public class AIDecisionBenchmark {
    
    private Random random = new Random();
    private List<NPC> npcs;
    private List<Player> players;
    private BehaviorTree behaviorTree;
    
    @BeforeEach
    public void setup() {
        // 初始化NPC
        npcs = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            NPC npc = new NPC(
                3000 + i, 
                "NPC" + i, 
                40 + i, 
                500 + i * 50,
                i % 3  // 0=攻击型, 1=防御型, 2=辅助型
            );
            npcs.add(npc);
        }
        
        // 初始化玩家
        players = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            Player player = new Player(
                1000 + i,
                "Player" + i,
                45 + i,
                800 + i * 100
            );
            players.add(player);
        }
        
        // 初始化行为树
        behaviorTree = new BehaviorTree();
    }
    
    @Benchmark
    public int benchmarkBehaviorTreeEvaluation() {
        // 行为树评估
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        return behaviorTree.evaluate(npc, players);
    }
    
    @Benchmark
    public Player benchmarkTargetSelection() {
        // 目标选择
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        
        Player nearestPlayer = null;
        double minDistance = Double.MAX_VALUE;
        
        for (Player player : players) {
            double distance = calculateDistance(npc, player);
            if (distance < minDistance && player.currentHealth > 0) {
                minDistance = distance;
                nearestPlayer = player;
            }
        }
        
        return nearestPlayer;
    }
    
    private double calculateDistance(NPC npc, Player player) {
        // 简化的距离计算
        return Math.sqrt(
            Math.pow(npc.x - player.x, 2) + 
            Math.pow(npc.y - player.y, 2)
        );
    }
    
    @Benchmark
    public Action benchmarkActionDecision() {
        // 动作决策
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        Player target = benchmarkTargetSelection();
        
        if (target == null) {
            return Action.IDLE;
        }
        
        // 根据AI类型和状态决定动作
        if (npc.type == 0) { // 攻击型
            return Action.ATTACK;
        } else if (npc.type == 1) { // 防御型
            return npc.health < npc.maxHealth * 0.3 ? Action.DEFEND : Action.ATTACK;
        } else { // 辅助型
            return findLowHealthAlly() != null ? Action.HEAL : Action.ATTACK;
        }
    }
    
    @Benchmark
    public Player benchmarkAllySelection() {
        // 盟友选择（用于辅助/治疗）
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        return findLowHealthAlly();
    }
    
    private Player findLowHealthAlly() {
        // 找到血量最低的盟友（简化为血量最低的NPC）
        NPC weakestAlly = null;
        double minHealthPercentage = 1.0;
        
        for (NPC npc : npcs) {
            double healthPercentage = (double) npc.health / npc.maxHealth;
            if (healthPercentage < minHealthPercentage && healthPercentage > 0) {
                minHealthPercentage = healthPercentage;
                weakestAlly = npc;
            }
        }
        
        // 转换为Player对象返回（简化处理）
        if (weakestAlly != null) {
            return new Player(
                weakestAlly.id,
                "Ally" + weakestAlly.id,
                weakestAlly.level,
                weakestAlly.maxHealth
            );
        }
        
        return null;
    }
    
    @Benchmark
    public void benchmarkStateTransition() {
        // 状态转换
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        
        // 简化的状态机：IDLE -> MOVING -> ATTACKING -> CASTING -> IDLE
        switch (npc.state) {
            case IDLE:
                npc.state = NPCState.MOVING;
                break;
            case MOVING:
                npc.state = NPCState.ATTACKING;
                break;
            case ATTACKING:
                npc.state = random.nextBoolean() ? NPCState.CASTING : NPCState.IDLE;
                break;
            case CASTING:
                npc.state = NPCState.IDLE;
                break;
        }
    }
    
    @Benchmark
    public List<Player> benchmarkThreatAssessment() {
        // 威胁评估
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        List<Player> threats = new ArrayList<>();
        
        for (Player player : players) {
            if (player.currentHealth <= 0) continue;
            
            double distance = calculateDistance(npc, player);
            double threat = player.level / distance;
            
            if (threat > 0.5) { // 阈值
                threats.add(player);
            }
        }
        
        return threats;
    }
    
    @Benchmark
    public Position benchmarkPathfinding() {
        // 寻路（简化版本）
        NPC npc = npcs.get(random.nextInt(npcs.size()));
        Player target = benchmarkTargetSelection();
        
        if (target == null) {
            return new Position(npc.x, npc.y);
        }
        
        // 简化的A*寻路算法
        Position start = new Position(npc.x, npc.y);
        Position end = new Position(target.x, target.y);
        
        // 直线移动（简化）
        int steps = 5;
        Position[] path = new Position[steps];
        for (int i = 0; i < steps; i++) {
            double progress = (i + 1.0) / steps;
            int newX = (int) (start.x + (end.x - start.x) * progress);
            int newY = (int) (start.y + (end.y - start.y) * progress);
            path[i] = new Position(newX, newY);
        }
        
        return path[0]; // 返回下一步位置
    }
    
    @Benchmark
    public void benchmarkMultipleNPCDecisions() {
        // 多NPC并发决策
        for (NPC npc : npcs) {
            benchmarkBehaviorTreeEvaluation();
            benchmarkActionDecision();
            benchmarkStateTransition();
        }
    }
    
    // 简化的内部类
    private static class NPC {
        int id;
        String name;
        int level;
        int maxHealth;
        int health;
        int type; // 0=攻击型, 1=防御型, 2=辅助型
        NPCState state;
        int x;
        int y;
        
        public NPC(int id, String name, int level, int maxHealth, int type) {
            this.id = id;
            this.name = name;
            this.level = level;
            this.maxHealth = maxHealth;
            this.health = maxHealth;
            this.type = type;
            this.state = NPCState.IDLE;
            this.x = (int) (Math.random() * 100);
            this.y = (int) (Math.random() * 100);
        }
    }
    
    private static class Player {
        int id;
        String name;
        int level;
        int currentHealth;
        int x;
        int y;
        
        public Player(int id, String name, int level, int currentHealth) {
            this.id = id;
            this.name = name;
            this.level = level;
            this.currentHealth = currentHealth;
            this.x = (int) (Math.random() * 100);
            this.y = (int) (Math.random() * 100);
        }
    }
    
    private static class BehaviorTree {
        public int evaluate(NPC npc, List<Player> players) {
            // 简化的行为树评估
            switch (npc.type) {
                case 0: // 攻击型
                    return 1; // 攻击
                case 1: // 防御型
                    return npc.health < npc.maxHealth * 0.3 ? 2 : 1; // 防御或攻击
                case 2: // 辅助型
                    return 3; // 治疗
                default:
                    return 0; // 闲置
            }
        }
    }
    
    private static class Position {
        int x;
        int y;
        
        public Position(int x, int y) {
            this.x = x;
            this.y = y;
        }
    }
    
    private enum NPCState {
        IDLE, MOVING, ATTACKING, CASTING
    }
    
    private enum Action {
        IDLE, ATTACK, DEFEND, HEAL, MOVE
    }
    
    /**
     * JUnit 测试方法 - 验证基准测试是否可以正常工作
     */
    @Test
    public void testAIDecisionSetup() {
        // 测试设置是否正确
        assertNotNull(npcs, "NPCs should not be null");
        assertFalse(npcs.isEmpty(), "NPCs should not be empty");
        assertNotNull(players, "Players should not be null");
        assertFalse(players.isEmpty(), "Players should not be empty");
        assertNotNull(behaviorTree, "Behavior tree should not be null");
        
        // 测试方法可以正常运行
        int decision = benchmarkBehaviorTreeEvaluation();
        assertTrue(decision >= 0 && decision <= 3, "Decision should be in range 0-3");
        
        Player target = benchmarkTargetSelection();
        Action action = benchmarkActionDecision();
        assertNotNull(action, "Action should not be null");
        
        Position position = benchmarkPathfinding();
        assertNotNull(position, "Position should not be null");
    }
    
    /**
     * JUnit 测试方法 - 验证基准测试方法的性能
     */
    @Test
    public void testAIDecisionPerformance() {
        // 初始化测试数据
        setup();
        
        // 测试行为树评估性能
        long startTime = System.nanoTime();
        for (int i = 0; i < 100; i++) {
            benchmarkBehaviorTreeEvaluation();
        }
        long duration = System.nanoTime() - startTime;
        
        // 验证在合理时间内完成（1秒内）
        assertTrue(duration < 1_000_000_000L, 
            "Behavior tree evaluation should complete within 1 second");
        
        // 测试目标选择性能
        startTime = System.nanoTime();
        for (int i = 0; i < 100; i++) {
            benchmarkTargetSelection();
        }
        duration = System.nanoTime() - startTime;
        
        // 验证在合理时间内完成（1秒内）
        assertTrue(duration < 1_000_000_000L, 
            "Target selection should complete within 1 second");
    }
}
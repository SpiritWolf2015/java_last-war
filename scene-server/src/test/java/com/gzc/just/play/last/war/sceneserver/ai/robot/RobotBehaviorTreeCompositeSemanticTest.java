package com.gzc.just.play.last.war.sceneserver.ai.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertIterableEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import com.gzc.just.play.last.war.sceneserver.ai.ActionNode;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorNodeUtils;
import com.gzc.just.play.last.war.sceneserver.ai.BehaviorTree;
import com.gzc.just.play.last.war.sceneserver.ai.ConditionNode;
import com.gzc.just.play.last.war.sceneserver.ai.SelectorNode;
import com.gzc.just.play.last.war.sceneserver.ai.SequenceNode;
import com.gzc.just.play.last.war.sceneserver.gameobject.base.GameObjectCamp;
import com.gzc.just.play.last.war.sceneserver.gameobject.unit.Hero;

@DisplayName("RobotAi：组合节点语义对齐")
class RobotBehaviorTreeCompositeSemanticTest {

    private static final class FixedCondition extends ConditionNode {
        private final Result fixedResult;

        private int tickCount;

        private FixedCondition(String name, Result fixedResult) {
            super(name);
            this.fixedResult = fixedResult;
        }

        @Override
        public Result tick(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit unit, long deltaTime) {
            tickCount++;
            lastResult = fixedResult;
            return lastResult;
        }

        public int getTickCount() {
            return tickCount;
        }
    }

    private static final class RecordingAction extends ActionNode {
        private final Result fixedResult;

        private final List<String> executionLog;

        private int tickCount;

        private RecordingAction(String name, Result fixedResult, List<String> executionLog) {
            super(name);
            this.fixedResult = fixedResult;
            this.executionLog = executionLog;
        }

        @Override
        public Result tick(com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit unit, long deltaTime) {
            tickCount++;
            executionLog.add(getName());
            lastResult = fixedResult;
            return lastResult;
        }

        public int getTickCount() {
            return tickCount;
        }
    }

    @Test
    @DisplayName("AddChild：应保持 Condition -> Composite -> Action 排序")
    void addChildShouldKeepCppOrder() {
        SelectorNode root = new SelectorNode("Root");
        RecordingAction action = new RecordingAction("Action", ActionNode.Result.SUCCESS, new ArrayList<>());
        SequenceNode sequence = new SequenceNode("Sequence");
        FixedCondition condition = new FixedCondition("Condition", ConditionNode.Result.SUCCESS);

        root.addChild(action);
        root.addChild(condition);
        root.addChild(sequence);

        List<String> names = root.getChildren().stream()
            .map(BehaviorNodeUtils::getName)
            .collect(Collectors.toList());
        assertIterableEquals(List.of("Condition", "Sequence", "Action"), names);
    }

    @Test
    @DisplayName("Selector：guard 条件失败时应立即收敛失败，不执行 fallback action")
    void selectorShouldAbortWhenGuardFails() {
        List<String> log = new ArrayList<>();
        SelectorNode root = new SelectorNode("Root");
        FixedCondition guard = new FixedCondition("Guard", ConditionNode.Result.FAILURE);
        RecordingAction fallback = new RecordingAction("Fallback", ActionNode.Result.SUCCESS, log);
        root.addChild(guard);
        root.addChild(fallback);

        BehaviorTree tree = newTree(root);
        assertEquals(BehaviorNodeUtils.Result.FAILURE, tree.tick(System.currentTimeMillis()));
        assertTrue(log.isEmpty(), "guard 失败时不应执行 fallback action");
        assertEquals(1, guard.getTickCount(), "guard 应被执行一次");
        assertEquals(0, fallback.getTickCount(), "fallback action 不应被执行");
    }

    @Test
    @DisplayName("Selector：前置分支失败后应退回到本层 fallback action")
    void selectorShouldFallbackToDirectAction() {
        List<String> log = new ArrayList<>();
        SelectorNode root = new SelectorNode("Root");

        SequenceNode branch = new SequenceNode("Branch");
        branch.addChild(new FixedCondition("BranchGuard", ConditionNode.Result.FAILURE));
        branch.addChild(new RecordingAction("BranchAction", ActionNode.Result.SUCCESS, log));

        RecordingAction fallback = new RecordingAction("Fallback", ActionNode.Result.SUCCESS, log);
        root.addChild(branch);
        root.addChild(fallback);

        BehaviorTree tree = newTree(root);
        assertEquals(BehaviorNodeUtils.Result.SUCCESS, tree.tick(System.currentTimeMillis()));
        assertEquals(List.of("Fallback"), log, "前置分支 miss 后应只执行 fallback action");
    }

    @Test
    @DisplayName("Sequence：本层 direct action 应覆盖子树选出的 action")
    void sequenceShouldPreferDirectActionOverNestedAction() {
        List<String> log = new ArrayList<>();

        SelectorNode nested = new SelectorNode("NestedSelector");
        nested.addChild(new FixedCondition("NestedGuard", ConditionNode.Result.SUCCESS));
        RecordingAction nestedAction = new RecordingAction("NestedAction", ActionNode.Result.SUCCESS, log);
        nested.addChild(nestedAction);

        SequenceNode root = new SequenceNode("RootSequence");
        root.addChild(nested);
        RecordingAction directAction = new RecordingAction("DirectAction", ActionNode.Result.SUCCESS, log);
        root.addChild(directAction);

        BehaviorTree tree = newTree(root);
        assertEquals(BehaviorNodeUtils.Result.SUCCESS, tree.tick(System.currentTimeMillis()));
        assertEquals(List.of("DirectAction"), log, "Sequence 应执行本层 direct action，而不是子树动作");
        assertEquals(0, nestedAction.getTickCount(), "子树动作不应被提前执行");
        assertEquals(1, directAction.getTickCount(), "direct action 应被执行一次");
    }

    @Test
    @DisplayName("Sequence：纯动作序列不应误判成功")
    void sequenceShouldFailWhenOnlyActionsExist() {
        List<String> log = new ArrayList<>();
        SequenceNode root = new SequenceNode("RootSequence");
        RecordingAction onlyAction = new RecordingAction("OnlyAction", ActionNode.Result.SUCCESS, log);
        root.addChild(onlyAction);

        BehaviorTree tree = newTree(root);
        assertEquals(BehaviorNodeUtils.Result.FAILURE, tree.tick(System.currentTimeMillis()));
        assertTrue(log.isEmpty(), "纯动作序列不应执行动作");
        assertEquals(0, onlyAction.getTickCount(), "纯动作序列下动作不应被执行");
    }

    private static BehaviorTree newTree(BehaviorNodeUtils root) {
        Hero hero = new Hero(90001L, 80001L, 1, "H", "p", GameObjectCamp.CAMP_1, 1000, 0);
        BehaviorTree tree = new BehaviorTree("robot-composite-test", hero, root);
        tree.initialize();
        return tree;
    }
}

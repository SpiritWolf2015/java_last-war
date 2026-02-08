package com.gzc.just.play.last.war.sceneserver.ai;

import com.gzc.just.play.last.war.sceneserver.gameobject.unit.GameUnit;
import java.util.ArrayList;
import java.util.List;

/**
 * 序列器节点 - 依次执行所有子节点
 * 
 * 映射自C++ SequenceNode
 * 会依次执行子节点，任何一个子节点返回FAILURE就停止，否则继续
 * 
 * @author AI编程助手
 * @version 1.0
 */
public class SequenceNode extends BehaviorNode {
    
    private List<BehaviorNode> children = new ArrayList<>();
    private int currentChildIndex = 0;
    
    /**
     * 构造函数
     * 
     * @param name 节点名称
     */
    public SequenceNode(String name) {
        super(name, NodeType.SEQUENCE);
    }
    
    /**
     * 添加子节点
     * 
     * @param child 子节点
     */
    public void addChild(BehaviorNode child) {
        if (child == null) {
            return;
        }

        // 对齐 C++ `CSSBTreeNode::AddChild`：Condition 尽量靠前，Action 永远靠后。
        if (child.getNodeType() == NodeType.ACTION) {
            children.add(child);
            return;
        }

        for (int i = 0; i < children.size(); i++) {
            BehaviorNode existing = children.get(i);
            if (existing == null) {
                continue;
            }

            if (child.getNodeType() == NodeType.CONDITION && existing.getNodeType() != NodeType.CONDITION) {
                children.add(i, child);
                return;
            }

            if (existing.getNodeType() == NodeType.ACTION
                    && (child.getNodeType() == NodeType.SELECTOR
                    || child.getNodeType() == NodeType.SEQUENCE
                    || child.getNodeType() == NodeType.PARALLEL)) {
                children.add(i, child);
                return;
            }
        }

        children.add(child);
    }
    
    /**
     * 移除子节点
     * 
     * @param child 子节点
     */
    public void removeChild(BehaviorNode child) {
        children.remove(child);
    }
    
    /**
     * 获取所有子节点
     * 
     * @return 子节点列表
     */
    public List<BehaviorNode> getChildren() {
        return new ArrayList<>(children);
    }
    
    @Override
    public Result tick(GameUnit unit, long deltaTime) {
        // 如果没有子节点，返回成功
        if (children.isEmpty()) {
            lastResult = Result.SUCCESS;
            return lastResult;
        }
        
        // 从当前子节点开始执行
        for (int i = currentChildIndex; i < children.size(); i++) {
            BehaviorNode child = children.get(i);
            Result childResult = child.tick(unit, deltaTime);
            
            // 如果子节点失败，序列失败
            if (childResult == Result.FAILURE) {
                currentChildIndex = 0;
                lastResult = Result.FAILURE;
                return lastResult;
            }
            
            // 如果子节点运行中，保存进度并返回运行中
            if (childResult == Result.RUNNING) {
                currentChildIndex = i;
                lastResult = Result.RUNNING;
                return lastResult;
            }
            
            // 如果子节点成功，继续执行下一个
        }
        
        // 所有子节点都成功
        currentChildIndex = 0;
        lastResult = Result.SUCCESS;
        return lastResult;
    }
    
    @Override
    public void initialize(GameUnit unit) {
        super.initialize(unit);
        currentChildIndex = 0;
        for (BehaviorNode child : children) {
            child.initialize(unit);
        }
    }
    
    @Override
    public void terminate(GameUnit unit) {
        super.terminate(unit);
        for (BehaviorNode child : children) {
            child.terminate(unit);
        }
        currentChildIndex = 0;
    }
}

package com.gzc.just.play.last.war.manager;

import com.gzc.just.play.last.war.game.GameUnit;
import com.gzc.just.play.last.war.game.MoveObject;
import com.gzc.just.play.last.war.game.MoveObjectImpactType;
import com.gzc.just.play.last.war.game.MoveState;
import com.gzc.just.play.last.war.model.Vector3D;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 移动管理器
 * 对应C++中的CSSMoveMgr
 */
public class MoveManager {
    private static final Logger logger = LoggerFactory.getLogger(MoveManager.class);
    
    private final Battle battle;
    
    // 移动对象
    private final Map<Long, MoveObject> moveObjects = new ConcurrentHashMap<>();
    
    // 移动网格
    private final int gridWidth;
    private final int gridHeight;
    private final float cellSize;
    private final List<MoveObject>[][] moveGrid;
    
    public MoveManager(Battle battle) {
        this.battle = battle;
        
        // 初始化移动网格（假设地图大小为10000x10000，每个格子500）
        this.gridWidth = 20;
        this.gridHeight = 20;
        this.cellSize = 500.0f;
        this.moveGrid = new List[gridWidth][gridHeight];
        
        // 初始化网格
        for (int x = 0; x < gridWidth; x++) {
            for (int y = 0; y < gridHeight; y++) {
                moveGrid[x][y] = new ArrayList<>();
            }
        }
    }
    
    /**
     * 初始化移动系统
     */
    public void initialize() {
        // 将所有游戏对象添加到移动系统
        for (GameUnit unit : battle.getGameObjectMap().values()) {
            if (unit instanceof MoveObject) {
                addMoveObject((MoveObject) unit);
            }
        }
    }
    
    /**
     * 更新移动
     */
    public void update() {
        // 更新所有移动对象
        moveObjects.values().forEach(this::updateMoveObject);
        
        // 处理碰撞检测
        processCollisions();
    }
    
    /**
     * 添加移动对象
     */
    public void addMoveObject(MoveObject obj) {
        moveObjects.put((long) obj.hashCode(), obj);
        
        // 添加到网格
        int gridX = (int) (obj.getCollisionVector().x / cellSize);
        int gridY = (int) (obj.getCollisionVector().y / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            moveGrid[gridX][gridY].add(obj);
        }
    }
    
    /**
     * 移除移动对象
     */
    public void removeMoveObject(MoveObject obj) {
        moveObjects.remove(obj.hashCode());
        
        // 从网格中移除
        int gridX = (int) (obj.getCollisionVector().x / cellSize);
        int gridY = (int) (obj.getCollisionVector().y / cellSize);
        
        if (gridX >= 0 && gridX < gridWidth && gridY >= 0 && gridY < gridHeight) {
            moveGrid[gridX][gridY].remove(obj);
        }
    }
    
    /**
     * 更新移动对象
     */
    private void updateMoveObject(MoveObject obj) {
        // 检查位置是否变化
        if (obj instanceof GameUnit) {
            GameUnit unit = (GameUnit) obj;
            
            int oldGridX = (int) (unit.getPosition().x / cellSize);
            int oldGridY = (int) (unit.getPosition().z / cellSize);
            
            int newGridX = (int) (unit.getPosition().x / cellSize);
            int newGridY = (int) (unit.getPosition().z / cellSize);
            
            // 如果位置变化，更新网格
            if (oldGridX != newGridX || oldGridY != newGridY) {
                if (oldGridX >= 0 && oldGridX < gridWidth && oldGridY >= 0 && oldGridY < gridHeight) {
                    moveGrid[oldGridX][oldGridY].remove(obj);
                }
                
                if (newGridX >= 0 && newGridX < gridWidth && newGridY >= 0 && newGridY < gridHeight) {
                    moveGrid[newGridX][newGridY].add(obj);
                }
            }
        }
    }
    
    /**
     * 处理碰撞检测
     */
    private void processCollisions() {
        // 对每个移动对象，检查与其他对象的碰撞
        moveObjects.values().forEach(obj1 -> {
            if (!obj1.canImpact()) {
                return;
            }
            
            // 获取对象周围的网格
            int gridX = (int) (obj1.getCollisionVector().x / cellSize);
            int gridY = (int) (obj1.getCollisionVector().y / cellSize);
            
            int startX = Math.max(0, gridX - 1);
            int endX = Math.min(gridWidth - 1, gridX + 1);
            int startY = Math.max(0, gridY - 1);
            int endY = Math.min(gridHeight - 1, gridY + 1);
            
            // 检查周围网格中的对象
            for (int x = startX; x <= endX; x++) {
                for (int y = startY; y <= endY; y++) {
                    for (MoveObject obj2 : moveGrid[x][y]) {
                        if (obj1 == obj2 || !obj2.canImpact()) {
                            continue;
                        }
                        
                        // 检查碰撞
                        if (checkCollision(obj1, obj2)) {
                            // 处理碰撞
                            handleCollision(obj1, obj2);
                        }
                    }
                }
            }
        });
    }
    
    /**
     * 检查两个对象是否碰撞
     */
    private boolean checkCollision(MoveObject obj1, MoveObject obj2) {
        return obj1.getCollisionSphere().intersects(obj2.getCollisionSphere());
    }
    
    /**
     * 处理碰撞
     */
    private void handleCollision(MoveObject obj1, MoveObject obj2) {
        // 根据碰撞类型处理
        MoveObjectImpactType type1 = obj1.getImpactType();
        MoveObjectImpactType type2 = obj2.getImpactType();
        
        // 如果是个体碰撞，只处理两个对象
        if (type1 == MoveObjectImpactType.INDIVIDUAL && type2 == MoveObjectImpactType.INDIVIDUAL) {
            processIndividualCollision(obj1, obj2);
        }
        // 如果是群体碰撞，处理影响范围内的所有对象
        else if (type1 == MoveObjectImpactType.GROUP || type2 == MoveObjectImpactType.GROUP) {
            MoveObject source = (type1 == MoveObjectImpactType.GROUP) ? obj1 : obj2;
            MoveObject target = (type1 == MoveObjectImpactType.GROUP) ? obj2 : obj1;
            
            processGroupCollision(source, target);
        }
        // 如果是全体碰撞，处理所有受影响的对象
        else if (type1 == MoveObjectImpactType.ALL || type2 == MoveObjectImpactType.ALL) {
            MoveObject source = (type1 == MoveObjectImpactType.ALL) ? obj1 : obj2;
            MoveObject target = (type1 == MoveObjectImpactType.ALL) ? obj2 : obj1;
            
            processAllCollision(source, target);
        }
    }
    
    /**
     * 处理个体碰撞
     */
    private void processIndividualCollision(MoveObject obj1, MoveObject obj2) {
        // 如果对象是GameUnit，可以处理游戏逻辑
        if (obj1 instanceof GameUnit && obj2 instanceof GameUnit) {
            GameUnit unit1 = (GameUnit) obj1;
            GameUnit unit2 = (GameUnit) obj2;
            
            // 处理阻挡
            if (unit1.getMoveState() == MoveState.RUNNING) {
                unit1.onMoveBlock();
            }
            
            if (unit2.getMoveState() == MoveState.RUNNING) {
                unit2.onMoveBlock();
            }
        }
    }
    
    /**
     * 处理群体碰撞
     */
    private void processGroupCollision(MoveObject source, MoveObject target) {
        // 实现群体碰撞逻辑
        // 例如：技能影响范围内的多个敌人
    }
    
    /**
     * 处理全体碰撞
     */
    private void processAllCollision(MoveObject source, MoveObject target) {
        // 实现全体碰撞逻辑
        // 例如：全图技能效果
    }
    
    /**
     * 寻路算法
     */
    public List<Vector3D> findPath(Vector3D start, Vector3D end, GameUnit unit) {
        // 简化的A*算法实现
        List<Vector3D> path = new ArrayList<>();
        
        // 检查起点和终点是否有效
        if (!isValidPosition(start) || !isValidPosition(end)) {
            return path;
        }
        
        // 如果起点和终点很近，直接返回
        if (start.distanceTo(end) < 100) {
            path.add(end);
            return path;
        }
        
        // 这里应该实现完整的A*算法
        // 为了简化，我们只实现一个直线路径
        path.add(end);
        
        return path;
    }
    
    /**
     * 检查位置是否有效
     */
    private boolean isValidPosition(Vector3D pos) {
        // 检查是否在地图范围内
        return pos.x >= 0 && pos.x <= 10000 && pos.z >= 0 && pos.z <= 10000;
    }
}
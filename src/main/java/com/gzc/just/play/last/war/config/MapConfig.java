package com.gzc.just.play.last.war.config;

/**
 * 鍦板浘閰嶇疆绫?
 */
public class MapConfig {
    private int id;
    private String name;
    private int width;            // 鍦板浘瀹藉害
    private int height;           // 鍦板浘楂樺害
    private int gridWidth;         // 缃戞牸瀹藉害
    private int gridHeight;        // 缃戞牸楂樺害
    
    public MapConfig() {
    }
    
    public MapConfig(int id, String name, int width, int height, int gridWidth, int gridHeight) {
        this.id = id;
        this.name = name;
        this.width = width;
        this.height = height;
        this.gridWidth = gridWidth;
        this.gridHeight = gridHeight;
    }
    
    // Getters and Setters
    public int getId() {
        return id;
    }
    
    public void setId(int id) {
        this.id = id;
    }
    
    public String getName() {
        return name;
    }
    
    public void setName(String name) {
        this.name = name;
    }
    
    public int getWidth() {
        return width;
    }
    
    public void setWidth(int width) {
        this.width = width;
    }
    
    public int getHeight() {
        return height;
    }
    
    public void setHeight(int height) {
        this.height = height;
    }
    
    public int getGridWidth() {
        return gridWidth;
    }
    
    public void setGridWidth(int gridWidth) {
        this.gridWidth = gridWidth;
    }
    
    public int getGridHeight() {
        return gridHeight;
    }
    
    public void setGridHeight(int gridHeight) {
        this.gridHeight = gridHeight;
    }
}

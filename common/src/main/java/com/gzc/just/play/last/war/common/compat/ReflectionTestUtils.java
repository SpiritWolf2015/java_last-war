package com.gzc.just.play.last.war.common.compat;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;

/**
 * 测试反射工具（无 Spring 依赖的自有等价类型）。
 *
 * <p>覆盖测试实际调用的 {@code getField} / {@code setField} / {@code invokeMethod} 语义，
 * 令测试源码无需改写即可脱离 Spring 反射工具。
 */
public final class ReflectionTestUtils {

    private ReflectionTestUtils() {
    }

    /**
     * 读取字段值（含父类字段）。
     *
     * @param target 目标对象或类
     * @param name 字段名
     * @return 字段值
     */
    public static Object getField(Object target, String name) {
        Field field = findField(target, name);
        try {
            field.setAccessible(true);
            return field.get(target instanceof Class ? null : target);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to get field: " + name, e);
        }
    }

    /**
     * 读取字段值并做类型强转。
     *
     * @param target 目标对象
     * @param name 字段名
     * @param type 期望类型
     * @param <T> 结果类型
     * @return 字段值
     */
    public static <T> T getField(Object target, String name, Class<T> type) {
        return type.cast(getField(target, name));
    }

    /**
     * 设置字段值（含父类字段）。
     *
     * @param target 目标对象
     * @param name 字段名
     * @param value 值
     */
    public static void setField(Object target, String name, Object value) {
        Field field = findField(target, name);
        try {
            field.setAccessible(true);
            field.set(target, value);
        } catch (IllegalAccessException e) {
            throw new IllegalStateException("Failed to set field: " + name, e);
        }
    }

    /**
     * 调用无参或带参方法（含私有方法）。
     *
     * @param target 目标对象
     * @param name 方法名
     * @param args 实参
     * @param <T> 返回类型
     * @return 方法返回值
     */
    public static <T> T invokeMethod(Object target, String name, Object... args) {
        Class<?>[] types = new Class<?>[args.length];
        for (int i = 0; i < args.length; i++) {
            types[i] = args[i] == null ? Object.class : args[i].getClass();
        }
        Method method = findMethod(target.getClass(), name, types, args);
        try {
            method.setAccessible(true);
            Object result = method.invoke(target, args);
            @SuppressWarnings("unchecked")
            T typed = (T) result;
            return typed;
        } catch (IllegalAccessException | InvocationTargetException e) {
            throw new IllegalStateException("Failed to invoke method: " + name, e);
        }
    }

    private static Field findField(Object target, String name) {
        Class<?> type = target instanceof Class ? (Class<?>) target : target.getClass();
        Class<?> current = type;
        while (current != null) {
            try {
                return current.getDeclaredField(name);
            } catch (NoSuchFieldException e) {
                current = current.getSuperclass();
            }
        }
        throw new IllegalStateException("Field not found: " + name + " on " + type.getName());
    }

    private static Method findMethod(Class<?> type, String name, Class<?>[] types, Object[] args) {
        Class<?> current = type;
        while (current != null) {
            for (Method method : current.getDeclaredMethods()) {
                if (!method.getName().equals(name) || method.getParameterCount() != args.length) {
                    continue;
                }
                if (isCompatible(method.getParameterTypes(), args)) {
                    return method;
                }
            }
            current = current.getSuperclass();
        }
        throw new IllegalStateException("Method not found: " + name + " on " + type.getName());
    }

    private static boolean isCompatible(Class<?>[] params, Object[] args) {
        for (int i = 0; i < params.length; i++) {
            Object arg = args[i];
            if (arg == null) {
                if (params[i].isPrimitive()) {
                    return false;
                }
                continue;
            }
            Class<?> param = wrap(params[i]);
            if (!param.isAssignableFrom(arg.getClass())) {
                return false;
            }
        }
        return true;
    }

    private static Class<?> wrap(Class<?> type) {
        if (!type.isPrimitive()) {
            return type;
        }
        if (type == int.class) {
            return Integer.class;
        }
        if (type == long.class) {
            return Long.class;
        }
        if (type == boolean.class) {
            return Boolean.class;
        }
        if (type == double.class) {
            return Double.class;
        }
        if (type == float.class) {
            return Float.class;
        }
        if (type == short.class) {
            return Short.class;
        }
        if (type == byte.class) {
            return Byte.class;
        }
        if (type == char.class) {
            return Character.class;
        }
        return type;
    }
}

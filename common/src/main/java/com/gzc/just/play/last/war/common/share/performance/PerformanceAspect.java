package com.gzc.just.play.last.war.common.share.performance;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * 性能监控切面
 * 监控方法的执行性能
 */
@Aspect
@Component
public class PerformanceAspect {

    private static final Logger log = LoggerFactory.getLogger(PerformanceAspect.class);
    private final PerformanceMonitor performanceMonitor;
    
    public PerformanceAspect(PerformanceMonitor performanceMonitor) {
        this.performanceMonitor = performanceMonitor;
    }

    /**
     * 监控带 @Monitored 注解的方法
     */
    @Around("@annotation(monitored)")
    public Object monitorMethod(ProceedingJoinPoint joinPoint, Monitored monitored) throws Throwable {
        String methodName = joinPoint.getSignature().toShortString();
        String timerName = monitored.value().isEmpty() ? methodName : monitored.value();
        boolean logParameters = monitored.logParameters();
        boolean logResult = monitored.logResult();
        long thresholdMs = monitored.thresholdMs();
        
        // 记录开始时间
        long startTime = System.currentTimeMillis();
        Object[] args = joinPoint.getArgs();
        
        // 记录调用日志
        if (logParameters) {
            log.debug("Calling {} with arguments: {}", methodName, args);
        }
        
        try {
            // 执行目标方法
            Object result = joinPoint.proceed();
            
            // 计算执行耗时
            long duration = System.currentTimeMillis() - startTime;
            
            // 记录性能指标
            performanceMonitor.recordTimer(timerName, duration);
            performanceMonitor.incrementCounter(timerName + ".count");
            
            // 记录返回结果
            if (logResult) {
                log.debug("Method {} returned: {} ({}ms)", methodName, result, duration);
            }
            
            // 检查性能阈值
            if (duration > thresholdMs) {
                log.warn("Method {} took {}ms (threshold: {}ms)", methodName, duration, thresholdMs);
                performanceMonitor.incrementCounter("slow_method_calls");
            }
            
            return result;
        } catch (Exception e) {
            // 计算执行耗时
            long duration = System.currentTimeMillis() - startTime;
            
            // 记录性能指标
            performanceMonitor.recordTimer(timerName + ".error", duration);
            performanceMonitor.incrementCounter(timerName + ".error_count");
            performanceMonitor.recordError();
            
            log.error("Method {} failed after {}ms", methodName, duration, e);
            throw e;
        }
    }
}
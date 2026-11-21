package com.gzc.just.play.last.war.robotclient;

import java.util.Comparator;

import com.gzc.just.play.last.war.common.distributed.ServiceInstance;

/** 实例 ID 比较器：null 排末尾，替代方法引用与 Comparator.comparing。 */
public class ServiceInstanceIdComparator implements Comparator<ServiceInstance> {

    @Override
    public int compare(ServiceInstance left, ServiceInstance right) {
        String idLeft = left.getInstanceId();
        String idRight = right.getInstanceId();
        if (idLeft == null && idRight == null) {
            return 0;
        }
        if (idLeft == null) {
            return 1;
        }
        if (idRight == null) {
            return -1;
        }
        return idLeft.compareTo(idRight);
    }
}

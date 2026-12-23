package com.gzc.just.play.last.war.sceneserver.process;

import org.mockito.invocation.InvocationOnMock;
import org.mockito.stubbing.Answer;

import com.gzc.just.play.last.war.common.actor.ProcessGlobalCommand;

/**
 * 测试夹具：让 mock 的 submitGlobalCommand 同步执行命令，供定向测试复用。
 *
 * <p>仅存在于 src/test，避免各测试重复写 lambda 投递桩。
 */
public class ImmediateCommandAnswer implements Answer<Boolean> {

    @Override
    public Boolean answer(InvocationOnMock invocation) throws Throwable {
        ProcessGlobalCommand command = invocation.getArgument(0);
        command.execute();
        return true;
    }
}

package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface DurableWaitChannel {

  WaitResult waitFor(List<WaitCondition> conditions);
}

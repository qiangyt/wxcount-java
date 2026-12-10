package com.wxcount.hatchet.sdk;

import java.util.List;

public interface DurableWaitChannel {

  WaitResult waitFor(List<WaitCondition> conditions);
}

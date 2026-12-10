package com.wxcount.framework.event;

@FunctionalInterface
public interface BroadcastEventListener {

  void onEvent(BroadcastEvent event);
}

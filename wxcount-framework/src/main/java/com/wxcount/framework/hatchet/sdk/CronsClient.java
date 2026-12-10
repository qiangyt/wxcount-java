package com.wxcount.framework.hatchet.sdk;

import java.util.List;

public interface CronsClient {

  CronDto create(CronCreateOpts opts);

  List<CronDto> list();

  CronDto get(String id);

  boolean delete(String id);
}

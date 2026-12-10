package com.wxcount.framework.hatchet;

public class HatchetUnauthorizedException extends HatchetManagementException {

  private static final long serialVersionUID = 1L;

  public HatchetUnauthorizedException(String message) {
    super(message, 401);
  }
}

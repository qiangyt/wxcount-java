package com.wxcount.common.document.easydoc;

public class EasyDocPermanentException extends EasyDocException {

  public EasyDocPermanentException(String message) {
    super(message);
  }

  public EasyDocPermanentException(String message, Throwable cause) {
    super(message, cause);
  }

  @Override
  public boolean isPermanent() {
    return true;
  }
}

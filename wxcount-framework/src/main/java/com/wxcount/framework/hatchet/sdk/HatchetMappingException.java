package com.wxcount.framework.hatchet.sdk;

import com.wxcount.common.exception.InternalErrorException;

public class HatchetMappingException extends InternalErrorException {

  public HatchetMappingException(String message, Throwable cause) {
    super(HatchetErrorCode.MAPPING_FAILED, message, cause);
  }

  public HatchetMappingException(String message) {
    super(HatchetErrorCode.MAPPING_FAILED, message);
  }
}

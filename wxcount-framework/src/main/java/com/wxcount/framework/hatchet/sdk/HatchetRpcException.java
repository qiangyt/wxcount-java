package com.wxcount.framework.hatchet.sdk;

import com.wxcount.common.exception.BadGatewayException;
import io.grpc.StatusException;

public final class HatchetRpcException extends BadGatewayException {

  private static final long serialVersionUID = 1L;

  public HatchetRpcException(String message, Throwable cause) {
    super(HatchetErrorCode.RPC_FAILED, message, cause);
  }
}

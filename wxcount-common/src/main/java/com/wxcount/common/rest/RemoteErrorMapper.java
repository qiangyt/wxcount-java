package com.wxcount.common.rest;

import com.wxcount.common.exception.BaseException;

public interface RemoteErrorMapper {

  BaseException map(int status, String body, String reqUri);
}

/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.document.easydoc;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDoc error classification (D10 transient/permanent)")
class EasyDocExceptionTest {

  @Test
  @DisplayName("transient exception: isPermanent()=false, message/cause passed through")
  void transientException() {
    EasyDocException e = new EasyDocException("rate limited");
    assertFalse(e.isPermanent(), "transient error isPermanent should be false");
    assertEquals("rate limited", e.getMessage());

    IOException cause = new IOException("connection reset");
    EasyDocException withCause = new EasyDocException("network io", cause);
    assertFalse(withCause.isPermanent());
    assertSame(cause, withCause.getCause(), "cause should be passed through");
  }

  @Test
  @DisplayName(
      "permanent exception: isPermanent()=true, subclass of EasyDocException (catchable by the same catch)")
  void permanentException() {
    EasyDocPermanentException e = new EasyDocPermanentException("api-key expired (401)");
    assertTrue(e.isPermanent(), "permanent error isPermanent should be true");
    assertEquals("api-key expired (401)", e.getMessage());

    EasyDocException asBase = e;
    assertTrue(asBase.isPermanent());

    EasyDocPermanentException withCause =
        new EasyDocPermanentException("file corrupted", new IllegalStateException("bad pdf"));
    assertTrue(withCause.isPermanent());
    assertSame(IllegalStateException.class, withCause.getCause().getClass());
  }
}

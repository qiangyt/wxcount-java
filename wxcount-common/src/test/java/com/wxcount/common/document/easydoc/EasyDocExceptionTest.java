package com.wxcount.common.document.easydoc;

import java.io.IOException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("EasyDoc 错误分类（D10 瞬时/永久）")
class EasyDocExceptionTest {

  @Test
  @DisplayName("瞬时异常：isPermanent()=false，message/cause 透传")
  void transientException() {
    EasyDocException e = new EasyDocException("rate limited");
    assertFalse(e.isPermanent(), "瞬时错误 isPermanent 应为 false");
    assertEquals("rate limited", e.getMessage());

    IOException cause = new IOException("connection reset");
    EasyDocException withCause = new EasyDocException("network io", cause);
    assertFalse(withCause.isPermanent());
    assertSame(cause, withCause.getCause(), "cause 应透传");
  }

  @Test
  @DisplayName("永久异常：isPermanent()=true，是 EasyDocException 子类（可用同一 catch 捕获）")
  void permanentException() {
    EasyDocPermanentException e = new EasyDocPermanentException("api-key 失效 (401)");
    assertTrue(e.isPermanent(), "永久错误 isPermanent 应为 true");
    assertEquals("api-key 失效 (401)", e.getMessage());

    EasyDocException asBase = e;
    assertTrue(asBase.isPermanent());

    EasyDocPermanentException withCause =
        new EasyDocPermanentException("文件损坏", new IllegalStateException("bad pdf"));
    assertTrue(withCause.isPermanent());
    assertSame(IllegalStateException.class, withCause.getCause().getClass());
  }
}

package com.wxcount.framework.document.convert;

public interface FormatConverter {

  byte[] convertToPdf(byte[] source, String filename);
}

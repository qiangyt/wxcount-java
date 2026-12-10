/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.page;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PageQueryTest {

  @Test
  void testDefaultConstructor() {
    PageQuery query = new PageQuery();
    assertEquals(1, query.page());
    assertEquals(20, query.size());
    assertNull(query.sortBy());
    assertNull(query.sortOrder());
  }

  @Test
  void testPageAndSizeConstructor() {
    PageQuery query = new PageQuery(2, 50);
    assertEquals(2, query.page());
    assertEquals(50, query.size());
  }

  @Test
  void testFullConstructor() {
    PageQuery query = new PageQuery(3, 10, "name", "desc");
    assertEquals(3, query.page());
    assertEquals(10, query.size());
    assertEquals("name", query.sortBy());
    assertEquals("desc", query.sortOrder());
  }

  @Test
  void testToSpringPage() {
    PageQuery query = new PageQuery(1, 10);
    assertEquals(0, query.toSpringPage());
  }

  @Test
  void testGetSortByOrDefault_withValue() {
    PageQuery query = new PageQuery(1, 10, "name", null);
    assertEquals("name", query.getSortByOrDefault());
  }

  @Test
  void testGetSortByOrDefault_null() {
    PageQuery query = new PageQuery(1, 10, null, null);
    assertEquals("id", query.getSortByOrDefault());
  }

  @Test
  void testGetSortByOrDefault_blank() {
    PageQuery query = new PageQuery(1, 10, "  ", null);
    assertEquals("id", query.getSortByOrDefault());
  }

  @Test
  void testGetSortOrderOrDefault_withValue() {
    PageQuery query = new PageQuery(1, 10, null, "DESC");
    assertEquals("desc", query.getSortOrderOrDefault());
  }

  @Test
  void testGetSortOrderOrDefault_null() {
    PageQuery query = new PageQuery(1, 10, null, null);
    assertEquals("asc", query.getSortOrderOrDefault());
  }

  @Test
  void testGetSortOrderOrDefault_blank() {
    PageQuery query = new PageQuery(1, 10, null, "  ");
    assertEquals("asc", query.getSortOrderOrDefault());
  }
}

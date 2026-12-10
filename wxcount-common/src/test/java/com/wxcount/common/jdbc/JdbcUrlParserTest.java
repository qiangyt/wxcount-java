/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.jdbc;

import com.wxcount.common.error.SystemErrorCode;
import com.wxcount.common.exception.BadRequestException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcUrlParserTest {

  @Test
  @DisplayName("jdbc:mysql:// happy path: scheme is the segment between jdbc: and ://")
  void testMysqlSchemeHappyPath() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host:3306/db");
    assertEquals("mysql", url.scheme());
  }

  @Test
  @DisplayName("jdbc:postgresql:// happy path: same shape, other sub-scheme")
  void testPostgresqlSchemeHappyPath() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://host:5432/db");
    assertEquals("postgresql", url.scheme());
  }

  @Test
  @DisplayName("unsupported sub-scheme fails fast (no silent mysql/postgresql guess)")
  void testRejectsUnsupportedScheme() {
    assertParseFails("jdbc:sqlserver://host:1433/db", "unsupported jdbc scheme");
    assertParseFails("jdbc:mariadb://host:3306/db", "unsupported jdbc scheme");

  }

  @Test
  @DisplayName("missing jdbc: prefix fails fast (java.net.URI-style and bare scheme URLs)")
  void testRejectsMissingJdbcPrefix() {
    assertParseFails("mysql://host:3306/db", "must start with \"jdbc:<scheme>://\"");
    assertParseFails("postgresql://host:5432/db", "must start with");
    assertParseFails("//host:3306/db", "must start with");
  }

  @Test
  @DisplayName("scheme segment without the ':' separator fails fast")
  void testRejectsMissingSchemeSeparator() {
    assertParseFails("jdbc:mysql", "missing the scheme separator");
    assertParseFails("jdbc:", "missing the scheme separator");
  }

  @Test
  @DisplayName(
      "missing // authority marker fails fast (socket-style single-segment forms rejected)")
  void testRejectsMissingAuthorityMarker() {
    assertParseFails("jdbc:mysql:host:3306/db", "missing the \"//\" authority marker");
    assertParseFails("jdbc:postgresql:db", "missing the \"//\" authority marker");
  }

  @Test
  @DisplayName("scheme match is case-sensitive (JDBC:MYSQL:// is not jdbc:mysql://)")
  void testRejectsUppercaseScheme() {
    assertParseFails("JDBC:MYSQL://host:3306/db", "must start with \"jdbc:<scheme>://\"");
    assertParseFails("jdbc:MySQL://host:3306/db", "unsupported jdbc scheme");
  }

  @Test
  @DisplayName("null url fails fast with a message that needs no URL echo")
  void testRejectsNullUrl() {
    JdbcUrlParseException e =
        assertThrows(JdbcUrlParseException.class, () -> JdbcUrlParser.parse(null));
    assertEquals("jdbc url must not be null", e.getMessage());
  }

  @Test
  @DisplayName("bare host only: port, database and query are all null")
  void testBareHostOnly() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host");
    assertEquals("mysql", url.scheme());
    assertEquals("host", url.host());
    assertNull(url.port());
    assertNull(url.database());
    assertNull(url.query());

  }

  @Test
  @DisplayName("port without database or query")
  void testPortWithoutDatabase() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host:3306");
    assertEquals("host", url.host());
    assertEquals(3306, url.port());
    assertNull(url.database());
    assertNull(url.query());
  }

  @Test
  @DisplayName("database without port or query")
  void testDatabaseWithoutPort() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db");
    assertEquals("host", url.host());
    assertNull(url.port());
    assertEquals("db", url.database());
    assertNull(url.query());
  }

  @Test
  @DisplayName("query without port: jdbc:mysql://host?useSSL=false no longer dirties the host")
  void testQueryWithoutPort() {

    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host?useSSL=false");
    assertEquals("host", url.host());
    assertNull(url.port());
    assertNull(url.database());
    assertEquals(Map.of("useSSL", "false"), url.query());
  }

  @Test
  @DisplayName(
      "port plus query, no path: jdbc:mysql://host:3306?useSSL=false no longer breaks the port")
  void testPortAndQueryWithoutPath() {

    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host:3306?useSSL=false");
    assertEquals("host", url.host());
    assertEquals(3306, url.port());
    assertNull(url.database());
    assertEquals(Map.of("useSSL", "false"), url.query());
  }

  @Test
  @DisplayName("full form: userinfo + host + port + database + multi-parameter query")
  void testFullForm() {
    JdbcUrl url =
        JdbcUrlParser.parse(
            "jdbc:postgresql://pguser:pgpass@db.internal:5432/appdb?ssl=true&application_name=x");
    assertEquals("postgresql", url.scheme());
    assertEquals("pguser", url.user());
    assertEquals("pgpass", url.password());
    assertEquals("db.internal", url.host());
    assertEquals(5432, url.port());
    assertEquals("appdb", url.database());
    assertEquals(2, url.query().size());
    assertEquals("true", url.query().get("ssl"));
    assertEquals("x", url.query().get("application_name"));
  }

  @Test
  @DisplayName(
      "trailing slash with empty path means no database (pgjdbc skips PG_DBNAME the same way)")
  void testTrailingSlashYieldsNullDatabase() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host:13306/");
    assertEquals("host", url.host());
    assertEquals(13306, url.port());
    assertNull(url.database());
    assertNull(url.query());
  }

  @Test
  @DisplayName("empty query body after '?' is rejected, so absent and empty never overlap")
  void testRejectsEmptyQueryBody() {
    assertParseFails("jdbc:mysql://host?", "empty parameter key");
    assertParseFails("jdbc:mysql://host/db?", "empty parameter key");
  }

  @Test
  @DisplayName("nested path (more than one database segment) is rejected")
  void testRejectsMultiSegmentPath() {

    assertParseFails("jdbc:postgresql://host/db/extra", "single database segment");
    assertParseFails("jdbc:mysql://host/db/extra/x", "single database segment");
  }

  @Test
  @DisplayName("hostname host")
  void testHostname() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://db.internal:5432/appdb");
    assertEquals("db.internal", url.host());
  }

  @Test
  @DisplayName("IPv4 host")
  void testIpv4() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://10.0.0.7:13306/");
    assertEquals("10.0.0.7", url.host());
    assertEquals(13306, url.port());
  }

  @Test
  @DisplayName("bracketed IPv6 with port: host is the bare address inside the brackets")
  void testIpv6BracketWithPort() {

    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://[::1]:5432/db");
    assertEquals("::1", url.host());
    assertEquals(5432, url.port());
    assertEquals("db", url.database());
  }

  @Test
  @DisplayName(
      "bracketed IPv6 without port: the colons inside must not be read as a port separator")
  void testIpv6BracketWithoutPort() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://[2001:db8::1]/db");
    assertEquals("2001:db8::1", url.host());
    assertNull(url.port());
    assertEquals("db", url.database());
  }

  @Test
  @DisplayName("full 8-group IPv6 with port")
  void testIpv6FullAddressWithPort() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://[2001:db8:0:0:0:0:2:1]:3306/db");
    assertEquals("2001:db8:0:0:0:0:2:1", url.host());
    assertEquals(3306, url.port());
  }

  @Test
  @DisplayName("unterminated IPv6 bracket fails fast")
  void testRejectsUnterminatedIpv6Bracket() {
    assertParseFails("jdbc:postgresql://[::1:5432/db", "unterminated IPv6 bracket");
    assertParseFails("jdbc:mysql://[::1", "unterminated IPv6 bracket");
  }

  @Test
  @DisplayName("stray text between the closing bracket and the port fails fast")
  void testRejectsTextAfterIpv6Bracket() {
    assertParseFails("jdbc:mysql://[::1]x:3306/db", "unexpected text after the IPv6 bracket");
    assertParseFails("jdbc:mysql://[::1]x/db", "unexpected text after the IPv6 bracket");
  }

  @Test
  @DisplayName("unbracketed IPv6 literal fails fast instead of producing a dirty host")
  void testRejectsUnbracketedIpv6Literal() {

    assertParseFails("jdbc:mysql://2001:db8::1/db", "host must bracket an IPv6 literal");
    assertParseFails("jdbc:postgresql://2001:db8::1", "host must bracket an IPv6 literal");
    assertParseFails("jdbc:mysql://ho:st:3306/db", "host must bracket an IPv6 literal");
  }

  @Test
  @DisplayName("double-port form fails fast instead of silently keeping the first port in the host")
  void testRejectsDoublePortForm() {

    assertParseFails("jdbc:mysql://host:3306:3307/db", "host must bracket an IPv6 literal");
  }

  @Test
  @DisplayName("empty brackets are an empty host, not a wildcard")
  void testRejectsEmptyBrackets() {
    assertParseFails("jdbc:mysql://[]:3306/db", "empty host");
  }

  @Test
  @DisplayName("empty or absent host fails fast (pgjdbc defaults it to localhost - we do not)")
  void testRejectsEmptyHost() {
    assertParseFails("jdbc:mysql://:3306/", "empty host");
    assertParseFails("jdbc:mysql://", "no host");
    assertParseFails("jdbc:mysql:///db", "no host");
    assertParseFails("jdbc:postgresql:///db", "no host");
  }

  @Test
  @DisplayName("non-numeric port fails fast (Connector/J throws WrongArgumentException here too)")
  void testRejectsNonNumericPort() {
    assertParseFails("jdbc:mysql://host:abc/", "port is not a number");
    assertParseFails("jdbc:mysql://host:12ab/", "port is not a number");
    assertParseFails("jdbc:mysql://host:3306a/", "port is not a number");

    assertParseFails("jdbc:mysql://host:-1/", "port is not a number");
    assertParseFails("jdbc:mysql://host:3306.0/", "port is not a number");

    assertParseFails("jdbc:mysql://host:\u0663\u0663/", "port is not a number");
  }

  @Test
  @DisplayName("empty port text fails fast instead of defaulting")
  void testRejectsEmptyPort() {
    assertParseFails("jdbc:mysql://host:/", "port is not a number");
    assertParseFails("jdbc:mysql://host:", "port is not a number");
  }

  @Test
  @DisplayName("port overflowing the int range fails instead of wrapping")
  void testRejectsPortOverflow() {
    assertParseFails("jdbc:mysql://host:99999999999/", "port overflows the int range");
  }

  @Test
  @DisplayName("comma-separated multi-host authority is rejected, not silently mangled")
  void testRejectsMultiHostAuthority() {

    assertParseFails("jdbc:postgresql://h1:5432,h2:5433/db", "multi-host authority");
  }

  @Test
  @DisplayName("multiple query parameters keep their appearance order")
  void testQueryOrderPreserved() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://host/db?c=3&a=1&b=2");
    assertEquals(List.of("c", "a", "b"), new ArrayList<>(url.query().keySet()));
    assertEquals("3", url.query().get("c"));
    assertEquals("1", url.query().get("a"));
    assertEquals("2", url.query().get("b"));
  }

  @Test
  @DisplayName("bare flag key maps to a null value (pgjdbc uses \"\" here - documented deviation)")
  void testBareFlagKeyHasNullValue() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db?flag");
    assertEquals(1, url.query().size());
    assertTrue(url.query().containsKey("flag"));
    assertNull(url.query().get("flag"));
  }

  @Test
  @DisplayName("query values are raw text: percent escapes are not decoded by the parser")
  void testQueryValuesAreNotPercentDecoded() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://host/db?options=-c%20search_path%3Dx");
    assertEquals("-c%20search_path%3Dx", url.query().get("options"));

  }

  @Test
  @DisplayName("'+' is not translated to a space (Connector/J decodes it - documented deviation)")
  void testPlusIsNotDecodedToSpace() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db?name=a+b");
    assertEquals("a+b", url.query().get("name"));
  }

  @Test
  @DisplayName("duplicate keys: last value wins, first-occurrence position kept")
  void testDuplicateKeyLastWinsFirstPosition() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db?k=1&other=x&k=2");
    assertEquals(List.of("k", "other"), new ArrayList<>(url.query().keySet()));
    assertEquals("2", url.query().get("k"));
  }

  @Test
  @DisplayName("empty value after '=' is the empty string, distinct from a null flag value")
  void testEmptyValueKeptAsEmptyString() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db?k=");
    assertEquals("", url.query().get("k"));
  }

  @Test
  @DisplayName("value may contain '=': the pair is cut at the first '='")
  void testValueMayContainEquals() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://host/db?options=-c%20a=b");
    assertEquals("-c%20a=b", url.query().get("options"));
  }

  @Test
  @DisplayName("empty pairs ('&&' or trailing '&') fail instead of being dropped")
  void testRejectsEmptyQueryPair() {

    assertParseFails("jdbc:mysql://host/db?a=1&&b=2", "empty parameter key");
    assertParseFails("jdbc:mysql://host/db?a=1&", "empty parameter key");
  }

  @Test
  @DisplayName("empty query key ('=value') fails fast")
  void testRejectsEmptyQueryKey() {
    assertParseFails("jdbc:mysql://host/db?=v", "empty parameter key");
  }

  @Test
  @DisplayName("absent query is null, present query is a non-null map")
  void testQueryAbsentIsNull() {
    assertNull(JdbcUrlParser.parse("jdbc:mysql://host/db").query());
    assertFalse(JdbcUrlParser.parse("jdbc:mysql://host/db?k=v").query().isEmpty());
  }

  @Test
  @DisplayName("query map is immutable")
  void testQueryMapIsImmutable() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://host/db?k=v");
    assertThrows(UnsupportedOperationException.class, () -> url.query().put("x", "y"));
    assertThrows(UnsupportedOperationException.class, () -> url.query().remove("k"));
  }

  @Test
  @DisplayName("malformed URL table: each shape fails with its own message fragment")
  void testMalformedFormsFailFast() {

    assertParseFails("mysql://host/db", "must start with");
    assertParseFails("jdbc:mysql:host/db", "missing the \"//\" authority marker");
    assertParseFails("jdbc:sqlserver://host/db", "unsupported jdbc scheme");

    assertParseFails("jdbc:mysql://", "no host");
    assertParseFails("jdbc:mysql:///db", "no host");
    assertParseFails("jdbc:mysql://:3306/db", "empty host");

    assertParseFails("jdbc:mysql://host:abc/db", "port is not a number");

    assertParseFails("jdbc:mysql://host/db?", "empty parameter key");

    assertParseFails("jdbc:mysql://host/db/extra", "single database segment");
    assertParseFails("jdbc:mysql://[::1/db", "unterminated IPv6 bracket");
    assertParseFails("jdbc:mysql://2001:db8::1/db", "host must bracket an IPv6 literal");
    assertParseFails("jdbc:mysql://host:3306:3307/db", "host must bracket an IPv6 literal");
  }

  @Test
  @DisplayName("every failure message ends with the offending URL (caller diagnostics)")
  void testErrorMessageContainsUrl() {
    for (String bad :
        List.of(
            "mysql://host/db",
            "jdbc:mysql",
            "jdbc:sqlserver://host/db",
            "jdbc:mysql:host/db",
            "jdbc:mysql://",
            "jdbc:mysql://:3306/db",
            "jdbc:mysql://host:abc/db",
            "jdbc:mysql://host/db?",
            "jdbc:mysql://host/db/extra",
            "jdbc:mysql://[::1/db",
            "jdbc:mysql://2001:db8::1/db",
            "jdbc:mysql://host:3306:3307/db")) {
      JdbcUrlParseException e =
          assertThrows(JdbcUrlParseException.class, () -> JdbcUrlParser.parse(bad));
      assertTrue(
          e.getMessage().endsWith(bad),
          "message should end with the offending URL, got: " + e.getMessage());
    }
  }

  @Test
  @DisplayName("user and password are split out of the authority for the caller")
  void testUserAndPasswordSplit() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://user:secret@host:3306/db");
    assertEquals("user", url.user());
    assertEquals("secret", url.password());
    assertEquals("host", url.host());
    assertEquals(3306, url.port());
  }

  @Test
  @DisplayName("user without password: password is null, not empty")
  void testUserWithoutPassword() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://user@host/db");
    assertEquals("user", url.user());
    assertNull(url.password());
    assertEquals("host", url.host());
  }

  @Test
  @DisplayName("password may contain ':' (cut at the first ':' of the userinfo)")
  void testPasswordMayContainColon() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://user:pa:ss@host/db");
    assertEquals("user", url.user());
    assertEquals("pa:ss", url.password());
  }

  @Test
  @DisplayName("'@' inside the password is not supported: first '@' ends the userinfo")
  void testAtSignInPasswordIsNotSupported() {

    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://user:pa@ss@host:3306/db");
    assertEquals("user", url.user());
    assertEquals("pa", url.password());
    assertEquals("ss@host", url.host());
    assertEquals(3306, url.port());
  }

  @Test
  @DisplayName("empty userinfo (@host) hands nothing to the caller")
  void testEmptyUserInfoHandsNothingToCaller() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://@host:3306/db");
    assertNull(url.user());
    assertNull(url.password());
    assertEquals("host", url.host());
  }

  @Test
  @DisplayName("empty password after ':' is the empty string, not null")
  void testEmptyPasswordIsEmptyString() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://user:@host/db");
    assertEquals("user", url.user());
    assertEquals("", url.password());
  }

  @Test
  @DisplayName("empty user with a password keeps the empty user (structural split, no policy)")
  void testEmptyUserWithPassword() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://:pass@host/db");
    assertEquals("", url.user());
    assertEquals("pass", url.password());
  }

  @Test
  @DisplayName("userinfo combines with a bracketed IPv6 host")
  void testUserInfoWithIpv6Host() {
    JdbcUrl url = JdbcUrlParser.parse("jdbc:postgresql://user:pass@[::1]:5432/db");
    assertEquals("user", url.user());
    assertEquals("pass", url.password());
    assertEquals("::1", url.host());
    assertEquals(5432, url.port());
  }

  @Test
  @DisplayName("localhost is kept verbatim: the 127.0.0.1 translation belongs to the caller")
  void testLocalhostKeptVerbatim() {

    JdbcUrl url = JdbcUrlParser.parse("jdbc:mysql://localhost:3306/db");
    assertEquals("localhost", url.host());
    assertEquals(3306, url.port());

    JdbcUrl pgUrl = JdbcUrlParser.parse("jdbc:postgresql://localhost/db");
    assertEquals("localhost", pgUrl.host());
    assertNull(pgUrl.port());
  }

  @Test
  @DisplayName("record copies the query defensively: later caller mutations do not leak in")
  void testRecordCopiesQueryDefensively() {
    Map<String, String> source = new LinkedHashMap<>();
    source.put("a", "1");
    JdbcUrl url = new JdbcUrl("mysql", null, null, "host", 3306, "db", source);
    source.put("b", "2");
    assertEquals(1, url.query().size());
    assertEquals("1", url.query().get("a"));
    assertFalse(url.query().containsKey("b"));
  }

  @Test
  @DisplayName("record keeps a null query null (absent and empty never overlap)")
  void testRecordKeepsNullQueryNull() {
    JdbcUrl url = new JdbcUrl("mysql", null, null, "host", null, null, null);
    assertNull(url.query());
  }

  @Test
  @DisplayName("record rejects null scheme/host (parser invariants enforced for direct calls too)")
  void testRecordRejectsNullSchemeAndHost() {
    assertThrows(
        NullPointerException.class, () -> new JdbcUrl(null, null, null, "host", null, null, null));
    assertThrows(
        NullPointerException.class, () -> new JdbcUrl("mysql", null, null, null, null, null, null));
  }

  @Test
  @DisplayName("exception is a unified-hierarchy BadRequestException carrying SYS-3007 (400)")
  void testExceptionIsUnifiedHierarchyBadRequest() {
    JdbcUrlParseException e = new JdbcUrlParseException("x");
    assertTrue(e instanceof BadRequestException);
    assertEquals(SystemErrorCode.INVALID_ARGUMENT, e.getErrorCode());
    assertEquals(400, e.getHttpStatus());
    assertEquals("x", e.getMessage());

    JdbcUrlParseException withCause = new JdbcUrlParseException("x", new RuntimeException("cause"));
    assertTrue(withCause instanceof BadRequestException);
    assertEquals(SystemErrorCode.INVALID_ARGUMENT, withCause.getErrorCode());
  }

  private static void assertParseFails(String url, String messageFragment) {
    JdbcUrlParseException e =
        assertThrows(
            JdbcUrlParseException.class,
            () -> JdbcUrlParser.parse(url),
            "expected parse failure for: " + url);
    assertTrue(
        e.getMessage().contains(messageFragment),
        "message should contain \"" + messageFragment + "\", got: " + e.getMessage());
    assertTrue(
        e.getMessage().endsWith(url),
        "message should end with the offending URL, got: " + e.getMessage());
  }
}

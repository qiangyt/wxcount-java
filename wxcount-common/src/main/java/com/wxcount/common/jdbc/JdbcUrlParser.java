/*
 * Copyright (c) 2026 Yiting Qiang
 * SPDX-License-Identifier: MPL-2.0
 */
package com.wxcount.common.jdbc;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class JdbcUrlParser {

  private static final String JDBC_PREFIX = "jdbc:";

  private static final String AUTHORITY_MARKER = "//";

  private static final Set<String> SUPPORTED_SCHEMES = Set.of("mysql", "postgresql");

  private JdbcUrlParser() {}

  public static JdbcUrl parse(String url) {
    if (url == null) {
      throw new JdbcUrlParseException("jdbc url must not be null");
    }
    if (!url.startsWith(JDBC_PREFIX)) {
      throw new JdbcUrlParseException("jdbc url must start with \"jdbc:<scheme>://\": " + url);
    }
    int schemeStart = JDBC_PREFIX.length();
    int schemeEnd = url.indexOf(':', schemeStart);
    if (schemeEnd < 0) {
      throw new JdbcUrlParseException(
          "jdbc url is missing the scheme separator \":\" (expected jdbc:<scheme>://...): " + url);
    }
    String scheme = url.substring(schemeStart, schemeEnd);
    if (!SUPPORTED_SCHEMES.contains(scheme)) {
      throw new JdbcUrlParseException(
          "unsupported jdbc scheme \"" + scheme + "\" (supported: mysql, postgresql): " + url);
    }
    if (!url.startsWith(AUTHORITY_MARKER, schemeEnd + 1)) {
      throw new JdbcUrlParseException(
          "jdbc url is missing the \"//\" authority marker (expected jdbc:"
              + scheme
              + "://<host>[:<port>][/<database>][?<query>]): "
              + url);
    }
    String rest = url.substring(schemeEnd + 1 + AUTHORITY_MARKER.length());

    int queryStart = rest.indexOf('?');
    String serverAndPath = queryStart < 0 ? rest : rest.substring(0, queryStart);
    String queryText = queryStart < 0 ? null : rest.substring(queryStart + 1);

    int pathStart = serverAndPath.indexOf('/');
    String authority = pathStart < 0 ? serverAndPath : serverAndPath.substring(0, pathStart);
    String path = pathStart < 0 ? null : serverAndPath.substring(pathStart + 1);
    UserInfo userInfo = splitUserInfo(authority);
    HostAndPort hostAndPort = splitHostAndPort(userInfo.hostPort(), url);
    String database = databaseOf(path, url);
    Map<String, String> query = queryText == null ? null : parseQuery(queryText, url);
    return new JdbcUrl(
        scheme,
        userInfo.user(),
        userInfo.password(),
        hostAndPort.host(),
        hostAndPort.port(),
        database,
        query);
  }

  private static UserInfo splitUserInfo(String authority) {
    int at = authority.indexOf('@');
    if (at < 0) {
      return new UserInfo(null, null, authority);
    }
    String userInfoText = authority.substring(0, at);
    String hostPort = authority.substring(at + 1);
    if (userInfoText.isEmpty()) {
      return new UserInfo(null, null, hostPort);
    }
    int colon = userInfoText.indexOf(':');
    String user = colon < 0 ? userInfoText : userInfoText.substring(0, colon);
    String password = colon < 0 ? null : userInfoText.substring(colon + 1);
    return new UserInfo(user, password, hostPort);
  }

  private static HostAndPort splitHostAndPort(String hostPort, String url) {
    if (hostPort.isEmpty()) {
      throw new JdbcUrlParseException("jdbc url authority carries no host: " + url);
    }
    if (hostPort.indexOf(',') >= 0) {
      throw new JdbcUrlParseException(
          "jdbc url carries a comma-separated multi-host authority, which this parser does not"
              + " support (single host only): "
              + url);
    }
    if (hostPort.startsWith("[")) {
      int bracketEnd = hostPort.indexOf(']');
      if (bracketEnd < 0) {
        throw new JdbcUrlParseException("jdbc url has an unterminated IPv6 bracket: " + url);
      }
      String host = hostPort.substring(1, bracketEnd);
      requireNonEmptyHost(host, url);
      String afterBracket = hostPort.substring(bracketEnd + 1);
      if (afterBracket.isEmpty()) {
        return new HostAndPort(host, null);
      }
      if (!afterBracket.startsWith(":")) {
        throw new JdbcUrlParseException(
            "jdbc url has unexpected text after the IPv6 bracket (only \":<port>\" may follow): "
                + url);
      }
      return new HostAndPort(host, parsePort(afterBracket.substring(1), url));
    }
    int colon = hostPort.lastIndexOf(':');
    String host = colon < 0 ? hostPort : hostPort.substring(0, colon);
    requireNonEmptyHost(host, url);
    if (host.indexOf(':') >= 0) {
      throw new JdbcUrlParseException(
          "jdbc url host must bracket an IPv6 literal (an unbracketed \":\" is not a valid host"
              + " character): "
              + url);
    }
    Integer port = colon < 0 ? null : parsePort(hostPort.substring(colon + 1), url);
    return new HostAndPort(host, port);
  }

  private static Integer parsePort(String portText, String url) {
    if (portText.isEmpty() || !portText.chars().allMatch(c -> c >= '0' && c <= '9')) {
      throw new JdbcUrlParseException(
          "jdbc url port is not a number: \"" + portText + "\": " + url);
    }
    try {
      return Integer.valueOf(portText);
    } catch (NumberFormatException e) {

      throw new JdbcUrlParseException(
          "jdbc url port overflows the int range: \"" + portText + "\": " + url, e);
    }
  }

  private static String databaseOf(String path, String url) {
    if (path == null || path.isEmpty()) {
      return null;
    }
    if (path.indexOf('/') >= 0) {
      throw new JdbcUrlParseException(
          "jdbc url path must be a single database segment (no nested \"/\"): " + url);
    }
    return path;
  }

  @SuppressWarnings({"PMD.UseConcurrentHashMap", "PMD.PrematureDeclaration"})
  private static Map<String, String> parseQuery(String queryText, String url) {
    Map<String, String> query = new LinkedHashMap<>();
    for (String pair : queryText.split("&", -1)) {
      int eq = pair.indexOf('=');
      String key = eq < 0 ? pair : pair.substring(0, eq);
      if (key.isEmpty()) {
        throw new JdbcUrlParseException("jdbc url query has an empty parameter key: " + url);
      }

      String value = eq < 0 ? null : pair.substring(eq + 1);

      query.put(key, value);
    }
    return query;
  }

  private static void requireNonEmptyHost(String host, String url) {
    if (host.isEmpty()) {
      throw new JdbcUrlParseException("jdbc url authority has an empty host: " + url);
    }
  }

  private record UserInfo(String user, String password, String hostPort) {}

  private record HostAndPort(String host, Integer port) {}
}

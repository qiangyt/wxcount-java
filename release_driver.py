import http.client
import json
import re
import urllib.error
import urllib.request
import xml.etree.ElementTree as ET
from collections.abc import Callable, Iterable
from dataclasses import dataclass
from typing import cast

Version = tuple[int, int, int]
HttpResponse = tuple[int, str]
HttpGet = Callable[[str, dict[str, str]], HttpResponse]

@dataclass(frozen=True)
class ReleaseRepo:

    name: str
    gitea_repo: str
    version_file: str
    maven_artifact: str
    pypi_package: str | None
    container_package: str | None
    stamp_files: tuple[str, ...]

REPOS: dict[str, ReleaseRepo] = {
    "wxcount-java": ReleaseRepo(
        name="wxcount-java",
        gitea_repo="tangka/wxcount-java",
        version_file=".mvn/maven.config",
        maven_artifact="com/wxcount/wxcount-framework",
        pypi_package=None,
        container_package=None,
        stamp_files=(".mvn/maven.config",),
    ),
    "kailash": ReleaseRepo(
        name="kailash",
        gitea_repo="tangka/kailash",
        version_file=".mvn/maven.config",
        maven_artifact="com/wxcount/kailash-sdk",
        pypi_package=None,
        container_package=None,
        stamp_files=(".mvn/maven.config", "kailash-client-python/pyproject.toml"),
    ),
    "wxcount-iam": ReleaseRepo(
        name="wxcount-iam",
        gitea_repo="tangka/wxcount-iam",
        version_file=".mvn/maven.config",
        maven_artifact="com/wxcount/iam/wxcount-iam-sdk",
        pypi_package=None,
        container_package=None,
        stamp_files=(
            ".mvn/maven.config",
            "wxcount-iam-client-python/pyproject.toml",
            "wxcount-iam-client-typescript/package.json",
        ),
    ),
    "code": ReleaseRepo(
        name="code",
        gitea_repo="tangka/tangka-code",
        version_file="backend/.mvn/maven.config",
        maven_artifact="com/tangka/tangka-sdk",
        pypi_package="tangka-client",
        container_package="tangka/container/tangka-app",
        stamp_files=("backend/.mvn/maven.config", "tangka-client-python/pyproject.toml"),
    ),
}

_SEMVER_PATTERN: re.Pattern[str] = re.compile(r"([0-9]+)\.([0-9]+)\.([0-9]+)")

_PYPI_FILE_VERSION_PATTERN: re.Pattern[str] = re.compile(
    r"[-_]([0-9]+)\.([0-9]+)\.([0-9]+)(?:-[^\s\"'<>]+\.whl|\.tar\.gz)"
)

_MAVEN_REVISION_LINE_PATTERN: re.Pattern[str] = re.compile(
    r"(?m)^-Drevision=[^\r\n]*(?=\r?\n|$)"
)
_MAVEN_REVISION_VALUE_PATTERN: re.Pattern[str] = re.compile(
    r"-Drevision=(?P<version>[^ \t\r\n]*)[ \t]*"
)
_PYPROJECT_VERSION_LINE_PATTERN: re.Pattern[str] = re.compile(
    r"(?m)^[ \t]*version[ \t]*=[^\r\n]*(?=\r?\n|$)"
)
_PYPROJECT_VERSION_VALUE_PATTERN: re.Pattern[str] = re.compile(
    r"[ \t]*version[ \t]*=[ \t]*\"(?P<version>[^\"\r\n]*)\"[ \t]*(?:#.*)?"
)
_PACKAGE_JSON_VERSION_LINE_PATTERN: re.Pattern[str] = re.compile(
    r"(?m)^[ \t]*\"version\"[ \t]*:[^\r\n]*(?=\r?\n|$)"
)
_PACKAGE_JSON_VERSION_VALUE_PATTERN: re.Pattern[str] = re.compile(
    r"[ \t]*\"version\"[ \t]*:[ \t]*\"(?P<version>[^\"\r\n]*)\"[ \t]*,?[ \t]*"
)

def target_line(base: Version, increment: str) -> tuple[int, int]:

    major, minor, _ = base
    if increment == "fix":
        return major, minor
    if increment == "minor":
        return major, minor + 1
    if increment == "major":
        return major + 1, 0
    raise ValueError(f"不支持的 increment: {increment!r}，只支持 fix/minor/major")

def next_version(line: tuple[int, int], published: Iterable[Version]) -> Version:

    major, minor = line
    patches: list[int] = [
        patch
        for current_major, current_minor, patch in published
        if (current_major, current_minor) == line
    ]
    return major, minor, max(patches, default=-1) + 1

def format_version(version: Version) -> str:

    major, minor, patch = version
    return f"{major}.{minor}.{patch}"

def parse_semver(text: str) -> Version | None:

    matched: re.Match[str] | None = _SEMVER_PATTERN.fullmatch(text)
    if matched is None:
        return None
    return int(matched.group(1)), int(matched.group(2)), int(matched.group(3))

def parse_maven_versions(xml_text: str) -> set[Version]:

    try:
        root: ET.Element = ET.fromstring(xml_text)
    except ET.ParseError as exc:
        raise ValueError("Maven 版本元数据 XML 解析失败") from exc

    versions: set[Version] = set()
    for element in root.findall("./versioning/versions/version"):
        if element.text is None:
            continue
        version: Version | None = parse_semver(element.text)
        if version is not None:
            versions.add(version)
    return versions

def parse_pypi_versions(html_text: str) -> set[Version]:

    return {
        (int(matched.group(1)), int(matched.group(2)), int(matched.group(3)))
        for matched in _PYPI_FILE_VERSION_PATTERN.finditer(html_text)
    }

def parse_container_versions(json_text: str) -> set[Version]:

    payload: object = json.loads(json_text)
    if not isinstance(payload, list):
        raise ValueError("容器版本响应必须是 JSON 数组")

    versions: set[Version] = set()
    for item in payload:
        if not isinstance(item, dict):
            continue
        version_text: object = item.get("version")
        if not isinstance(version_text, str):
            continue
        version: Version | None = parse_semver(version_text)
        if version is not None:
            versions.add(version)
    return versions

def select_jenkins_status(statuses: list[dict[str, object]]) -> dict[str, object] | None:

    latest: tuple[str, dict[str, object]] | None = None
    for status in statuses:
        context: object = status.get("context")
        if not isinstance(context, str) or not context.endswith("/pipeline/head"):
            continue
        target_url: object = status.get("target_url")
        if not isinstance(target_url, str) or "/job/" not in target_url:
            continue
        updated_at: object = status.get("updated_at")
        if not isinstance(updated_at, str):
            continue
        if not isinstance(status.get("status"), str):
            continue
        if latest is None or updated_at > latest[0]:
            latest = updated_at, status

    if latest is None:
        return None
    return latest[1]

def _urllib_get(url: str, headers: dict[str, str]) -> HttpResponse:

    request = urllib.request.Request(url, headers=headers, method="GET")
    try:
        response = urllib.request.urlopen(request, timeout=20)
    except urllib.error.HTTPError as exc:
        try:
            body = exc.read().decode("utf-8")
        finally:
            exc.close()
        return exc.code, body

    status = response.status
    try:
        body = response.read().decode("utf-8")
    finally:
        response.close()
    return status, body

def _request(url: str, token: str, get: HttpGet) -> str | None:

    try:
        status, body = get(url, {"Authorization": f"token {token}"})
    except (OSError, http.client.IncompleteRead) as exc:
        raise SystemExit(f"请求失败: {url}（网络错误：{type(exc).__name__}）") from exc

    if status == 404:
        return None
    if status != 200:
        raise SystemExit(f"请求失败: {url}（HTTP {status}）")
    return body

def fetch_published_versions(
    repo: ReleaseRepo,
    base_url: str,
    token: str,
    *,
    get: HttpGet = _urllib_get,
) -> set[Version]:

    base = base_url.rstrip("/")
    versions: set[Version] = set()

    maven_url = f"{base}/api/packages/public/maven/{repo.maven_artifact}/maven-metadata.xml"
    maven_body = _request(maven_url, token, get)
    if maven_body is not None:
        versions.update(parse_maven_versions(maven_body))

    if repo.pypi_package is not None:
        pypi_url = f"{base}/api/packages/public/pypi/simple/{repo.pypi_package}/"
        pypi_body = _request(pypi_url, token, get)
        if pypi_body is not None:
            versions.update(parse_pypi_versions(pypi_body))

    if repo.container_package is not None:
        container_url = f"{base}/api/v1/packages/{repo.container_package}"
        container_body = _request(container_url, token, get)
        if container_body is not None:
            versions.update(parse_container_versions(container_body))

    return versions

def fetch_jenkins_status(
    repo: ReleaseRepo,
    sha: str,
    base_url: str,
    token: str,
    *,
    get: HttpGet = _urllib_get,
) -> dict[str, object] | None:

    base = base_url.rstrip("/")
    url = f"{base}/api/v1/repos/{repo.gitea_repo}/statuses/{sha}"
    body = _request(url, token, get)
    if body is None:
        return None

    payload: object = json.loads(body)
    if not isinstance(payload, list):
        raise ValueError("Jenkins 状态响应必须是 JSON 数组")
    statuses = [cast(dict[str, object], item) for item in payload if isinstance(item, dict)]
    return select_jenkins_status(statuses)

def _find_version_line(
    text: str,
    line_pattern: re.Pattern[str],
    value_pattern: re.Pattern[str],
    description: str,
) -> tuple[re.Match[str], re.Match[str], Version]:

    lines = list(line_pattern.finditer(text))
    if len(lines) != 1:
        raise ValueError(f"{description} 必须恰好有一行版本号，实际找到 {len(lines)} 行")

    line = lines[0]
    value_match = value_pattern.fullmatch(line.group(0))
    if value_match is None:
        raise ValueError(f"{description} 版本行格式非法")
    version = parse_semver(value_match.group("version"))
    if version is None:
        raise ValueError(f"{description} 版本号必须是纯数字三段")
    return line, value_match, version

def maven_config_version(text: str) -> Version:

    _, _, version = _find_version_line(
        text,
        _MAVEN_REVISION_LINE_PATTERN,
        _MAVEN_REVISION_VALUE_PATTERN,
        "maven.config",
    )
    return version

def _replace_version_line(
    text: str,
    line_pattern: re.Pattern[str],
    value_pattern: re.Pattern[str],
    description: str,
    version: Version,
) -> str:

    line, value_match, _ = _find_version_line(text, line_pattern, value_pattern, description)
    start = line.start() + value_match.start("version")
    end = line.start() + value_match.end("version")
    return text[:start] + format_version(version) + text[end:]

def bump_version_file(text: str, version: Version) -> str:

    return _replace_version_line(
        text,
        _MAVEN_REVISION_LINE_PATTERN,
        _MAVEN_REVISION_VALUE_PATTERN,
        "maven.config",
        version,
    )

def stamp_pyproject(text: str, version: Version) -> str:

    return _replace_version_line(
        text,
        _PYPROJECT_VERSION_LINE_PATTERN,
        _PYPROJECT_VERSION_VALUE_PATTERN,
        "pyproject.toml",
        version,
    )

def stamp_package_json(text: str, version: Version) -> str:

    return _replace_version_line(
        text,
        _PACKAGE_JSON_VERSION_LINE_PATTERN,
        _PACKAGE_JSON_VERSION_VALUE_PATTERN,
        "package.json",
        version,
    )

import os
import subprocess
import sys
from pathlib import Path

GITEA_BASE_URL = "https://gitea2.wxcount.com"
STATE_PATH = Path(".release-state.json")
VERSION_PATH = Path(".release-version")
FAKE_RESPONSES_ENV = "RELEASE_FAKE_RESPONSES_JSON"
FAKE_GET_LOG_ENV = "RELEASE_FAKE_GET_LOG"

def _required_env(name: str) -> str:
    value = os.environ.get(name)
    if not value:
        raise SystemExit(f"缺少必需环境变量 {name}")
    return value

def _repo() -> ReleaseRepo:
    name = _required_env("REPO_NAME")
    if name not in REPOS:
        raise SystemExit(f"未知发版仓库: {name}")
    return REPOS[name]

def _git(*args: str) -> str:
    result = subprocess.run(
        ["git", *args], capture_output=True, text=True, check=False
    )
    if result.returncode != 0:
        detail = (result.stderr or result.stdout).strip()
        raise SystemExit(
            f"git {' '.join(args)} 失败（exit {result.returncode}）: {detail}"
        )
    return result.stdout.strip()

def _package_token() -> str:
    env_path = Path(".env.local")
    if not env_path.is_file():
        raise SystemExit("缺少 .env.local，无法读取 GITEA_PYPI_TOKEN")
    for raw_line in env_path.read_text(encoding="utf-8").splitlines():
        line = raw_line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("export "):
            line = line[len("export "):].lstrip()
        if "=" not in line:
            continue
        key, value = line.split("=", 1)
        if key.strip() != "GITEA_PYPI_TOKEN":
            continue
        value = value.strip()
        if len(value) >= 2 and value[0] == value[-1] and value[0] in ("'", '"'):
            value = value[1:-1]
        if not value:
            break
        return value
    raise SystemExit(".env.local 中缺少非空 GITEA_PYPI_TOKEN")

def _http_get() -> HttpGet:

    fake_path_text = os.environ.get(FAKE_RESPONSES_ENV)
    if not fake_path_text:
        return _urllib_get

    payload = json.loads(Path(fake_path_text).read_text(encoding="utf-8"))
    if not isinstance(payload, dict):
        raise ValueError("fake responses 必须是 URL 到 [status, body] 的 JSON 对象")
    responses: dict[str, tuple[int, str]] = {}
    for url, entry in payload.items():
        if not isinstance(entry, list) or len(entry) != 2:
            raise ValueError(f"fake response 格式非法: {url}")
        responses[str(url)] = int(entry[0]), str(entry[1])
    call_log_text = os.environ.get(FAKE_GET_LOG_ENV)

    def fake_get(url: str, headers: dict[str, str]) -> HttpResponse:
        if call_log_text:
            with Path(call_log_text).open("a", encoding="utf-8") as stream:
                stream.write(json.dumps({"url": url, "headers": headers}) + "\n")
        if url not in responses:
            raise SystemExit(f"fake get 未配置 URL: {url}")
        return responses[url]

    return fake_get

def _read_state() -> dict:
    if not STATE_PATH.is_file():
        raise SystemExit("缺少 .release-state.json，必须先成功执行 Preflight")
    return json.loads(STATE_PATH.read_text(encoding="utf-8"))

def _line_max(published: Iterable[Version], line: tuple[int, int]) -> Version | None:
    return max((version for version in published if version[:2] == line), default=None)

def _serialized_version(version: Version | None) -> list[int] | None:
    return list(version) if version is not None else None

def preflight() -> None:
    repo = _repo()
    base_sha = _required_env("BASE_SHA")
    increment = _required_env("VERSION_INCREMENT")
    http_get = _http_get()

    _git("fetch", "origin", "main")
    head_sha = _git("rev-parse", "HEAD")
    origin_sha = _git("rev-parse", "origin/main")
    if head_sha != base_sha:
        raise SystemExit(f"Checkout 后 HEAD 已变化: BASE_SHA={base_sha}, HEAD={head_sha}")
    if origin_sha != base_sha:
        raise SystemExit(
            f"BASE_SHA 必须等于 origin/main: BASE_SHA={base_sha}, origin/main={origin_sha}"
        )
    dirty = _git("status", "--porcelain", "--untracked-files=no")
    if dirty:
        raise SystemExit(f"工作区存在 tracked 改动，拒绝发版:\n{dirty}")

    status = fetch_jenkins_status(
        repo, base_sha, GITEA_BASE_URL, _required_env("GITEA_STATUS_TOKEN"), get=http_get
    )
    if status is None:
        raise SystemExit("无 CI 记录：该 commit 没有 Jenkins pipeline/head 状态，先让 CI 跑完")
    ci_status = status.get("status")
    if ci_status == "pending":
        raise SystemExit("CI 正在跑：稍后再发")
    if ci_status != "success":
        raise SystemExit(f"CI 未通过：状态={ci_status}，先修复日常 CI")
    print(f"CI 状态: success（BASE_SHA={base_sha}）")

    published = fetch_published_versions(
        repo, GITEA_BASE_URL, _package_token(), get=http_get
    )
    version_text = Path(repo.version_file).read_text(encoding="utf-8")
    base_version = maven_config_version(version_text)
    line = target_line(base_version, increment)
    release_version = next_version(line, published)
    published_max = _line_max(published, line)

    print(f"git 记录版本: {format_version(base_version)}")
    published_text = ", ".join(format_version(version) for version in sorted(published))
    print(f"各通道已有版本: {published_text or '无'}")
    print(f"目标线: {line[0]}.{line[1]}")
    print(f"本次版本: {format_version(release_version)}")

    state = {
        "base_sha": base_sha,
        "release_version": format_version(release_version),
        "target_line": list(line),
        "published_max": _serialized_version(published_max),
    }
    STATE_PATH.write_text(
        json.dumps(state, ensure_ascii=False, indent=2) + "\n", encoding="utf-8"
    )
    VERSION_PATH.write_text(format_version(release_version) + "\n", encoding="utf-8")

def recheck() -> None:
    repo = _repo()
    base_sha = _required_env("BASE_SHA")
    release_version = _required_env("RELEASE_VERSION")
    state = _read_state()
    if state.get("base_sha") != base_sha or state.get("release_version") != release_version:
        raise SystemExit("Recheck 状态与 Preflight 不一致，拒绝继续")

    remote_output = _git("ls-remote", "origin", "main")
    main_refs = []
    for line in remote_output.splitlines():
        fields = line.split()
        if len(fields) == 2 and fields[1] == "refs/heads/main":
            main_refs.append(fields[0])
    if len(main_refs) != 1:
        raise SystemExit(f"git ls-remote origin main 未返回唯一 main 引用: {remote_output!r}")
    if main_refs[0] != base_sha:
        raise SystemExit(
            f"origin/main 已变化: BASE_SHA={base_sha}, 当前={main_refs[0]}；"
            "尚未改版本文件、未 commit、未 publish"
        )

    published = fetch_published_versions(
        repo, GITEA_BASE_URL, _package_token(), get=_http_get()
    )
    line_values = state["target_line"]
    line = int(line_values[0]), int(line_values[1])
    current_max = _serialized_version(_line_max(published, line))
    if current_max != state.get("published_max"):
        raise SystemExit(
            f"registry 目标线最大号已变化: 原={state.get('published_max')}, 当前={current_max}；"
            "尚未改版本文件、未 commit、未 publish"
        )
    current_release = format_version(next_version(line, published))
    if current_release != release_version:
        raise SystemExit(
            f"重新算号结果变化: 原={release_version}, 当前={current_release}；"
            "尚未改版本文件、未 commit、未 publish"
        )
    print(f"Recheck 通过: origin/main={base_sha}，registry 最大号未变，本次版本={release_version}")

def _checked_release_version(state: dict) -> Version:
    release_version = _required_env("RELEASE_VERSION")
    if state.get("release_version") != release_version:
        raise SystemExit("RELEASE_VERSION 与 Preflight 状态不一致")
    parsed = parse_semver(release_version)
    if parsed is None:
        raise SystemExit(f"RELEASE_VERSION 非法: {release_version}")
    return parsed

def stamp() -> None:
    repo = _repo()
    version = _checked_release_version(_read_state())
    stamped_contents: dict[Path, str] = {}
    for relative in repo.stamp_files:
        path = Path(relative)
        text = path.read_text(encoding="utf-8")
        if relative == repo.version_file:
            stamped = bump_version_file(text, version)
        elif path.name == "pyproject.toml":
            stamped = stamp_pyproject(text, version)
        elif path.name == "package.json":
            stamped = stamp_package_json(text, version)
        else:
            raise ValueError(f"没有与 {relative} 对应的 stamp 函数")
        stamped_contents[path] = stamped

    for path, stamped in stamped_contents.items():
        with path.open("w", encoding="utf-8", newline="") as stream:
            stream.write(stamped)
    print(f"已写入版本 {format_version(version)}: {', '.join(repo.stamp_files)}")

def check_diff() -> None:
    repo = _repo()
    actual = sorted(
        line for line in os.environ.get("CHANGED_FILES", "").splitlines() if line
    )
    expected = sorted(repo.stamp_files)
    if actual != expected:
        raise SystemExit(
            "git diff --name-only 必须精确等于版本文件集；"
            f"预期={expected}，实际={actual}"
        )
    print(f"tracked 改动文件校验通过: {actual}")

def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("用法: python3 .release_driver.py preflight|recheck|stamp|check-diff")
    phase = sys.argv[1]
    if phase == "preflight":
        preflight()
    elif phase == "recheck":
        recheck()
    elif phase == "stamp":
        stamp()
    elif phase == "check-diff":
        check_diff()
    else:
        raise SystemExit(f"未知发版阶段: {phase}")

if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError) as exc:
        raise SystemExit(f"发版驱动失败: {exc}") from exc

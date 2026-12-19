"""Static route and fixture checks. No network, environment variables or running services required."""
from argparse import ArgumentParser
from io import BytesIO
from pathlib import Path
import re
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend"
MAPPING = re.compile(r'@(Request|Post|Get|Delete|Put|Patch)Mapping\(\s*(?:value\s*=\s*)?"([^"]+)"')


def read(path):
    return path.read_text(encoding="utf-8-sig")


def controller_routes(module, java):
    """This project's controllers use literal paths and at most one class prefix."""
    text = re.sub(r"(?m)^\s*//.*$", "", java)
    header, _, methods = text.partition("public class ")
    prefix = MAPPING.search(header)
    base = prefix[2] if prefix else ""
    return {(module, verb, "/" + "/".join(part.strip("/") for part in (base, path) if part))
            for verb, path in MAPPING.findall(methods)}


def api_calls(js, name):
    base = re.search(r"""const API_PREFIX = ['"]([^'"]+)['"]""", js)
    paths = re.findall(r"axios\.post\(\x60\$\{API_PREFIX\}([^\x60]+)\x60", js)
    assert len(paths) == js.count("axios.post("), f"Unrecognized request in {name}"
    return {base[1] + part for part in paths}


def compare_archive(path, current, calls):
    """Read only nested controller and API sources. Never extract, import or run the reference."""
    def nested(outer, suffix):
        item, = [entry for entry in outer.infolist() if entry.filename.endswith("/" + suffix)]
        if item.file_size > 100 * 1024 * 1024:
            raise ValueError("Unexpected nested ZIP size")
        return ZipFile(BytesIO(outer.read(item)))

    baseline, original_calls = set(), set()
    with ZipFile(path) as outer, nested(outer, "xiaohashu2.zip") as java, nested(outer, "xiaohashu-vue3.zip") as ui:
        for name in java.namelist():
            if "/src/main/java/" in name and name.endswith("Controller.java"):
                module = name.split("/")[1]
                baseline.update(controller_routes(module, java.read(name).decode("utf-8-sig")))
        for name in ui.namelist():
            if re.match(r"^[^/]+/src/api/[^/]+\.js$", name):
                original_calls.update(api_calls(ui.read(name).decode("utf-8-sig"), name))
    assert baseline and original_calls, "Unexpected archive layout"
    assert not baseline - current, sorted(baseline - current)
    assert not original_calls - calls, sorted(original_calls - calls)
    print(f"PASS archive: {len(baseline)} service routes, {len(original_calls)} frontend calls retained")
    print("Additional routes:", sorted(current - baseline))
    print("Additional frontend calls:", sorted(calls - original_calls))


def check_routes(reference):
    gateway = read(BACKEND / "xiaohashu-gateway/src/main/resources/application.yaml")
    routes = dict((prefix, app) for app, prefix in re.findall(
        r"uri:\s*lb://([\w-]+)\s+predicates:\s+- Path=/([\w-]+)/\*\*\s+filters:\s+- StripPrefix=1", gateway
    ))
    assert not {"kv", "count"}.intersection(routes), "Internal storage endpoints must stay private"
    endpoints = set()
    for controller in BACKEND.glob("**/src/main/java/**/*Controller.java"):
        endpoints.update(controller_routes(controller.relative_to(BACKEND).parts[0], read(controller)))
    calls = set()
    for api in (ROOT / "frontend/src/api").glob("*.js"):
        calls.update(api_calls(read(api), api.name))
    for full in calls:
        _, prefix, path = full.split("/", 2)
        assert (routes.get(prefix), "Post", "/" + path) in endpoints, full
    assert len(calls) >= 32
    assert {"/comment/comment/delete", "/relation/relation/unfollow"}.issubset(calls)
    assert ("xiaohashu-count", "Post", "/count/user/data") in endpoints
    assert ("xiaohashu-count", "Post", "/count/note/data") in endpoints
    kv = read(next(BACKEND.rglob("KeyValueFeignApi.java"))).replace('prefix + "/', '"/kv/')
    internal = MAPPING.findall(kv)
    assert len(internal) >= 6
    for verb, path in internal:
        assert ("xiaohashu-kv", verb, path) in endpoints, path
    for config in (gateway, read(BACKEND / "xiaohashu-auth/src/main/resources/config/application.yml")):
        assert "token-name: Authorization" in config and "token-prefix: Bearer" in config
    assert "headers.Authorization" in read(ROOT / "frontend/src/axios.js")
    print(f"PASS {len(calls)} frontend POST paths, {len(internal)} KV paths and Bearer header contract")
    if reference:
        compare_archive(reference, endpoints, calls)


def check_fixtures():
    mysql = ROOT / "database/mysql"
    content = read(ROOT / "database/cassandra/demo.cql")
    scripts = read(mysql / "03-demo.sql") + read(mysql / "06-campus-demo.sql")
    uuids = re.findall(r"'([0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12})'", scripts)
    assert len(set(uuids)) == 5 and all(content.count(key) == 1 for key in uuids)
    for item in (201, 202, 203, 204):
        assert (ROOT / f"frontend/public/campus/{item}.svg").is_file()
    for item in (301, 302):
        assert f"(201, '2026-12', bbbb0000-0000-4000-8000-{item:012}" in content
    print("PASS 3 note and 2 comment UUID references, comment partition keys and 4 covers")


if __name__ == "__main__":
    parser = ArgumentParser()
    parser.add_argument("--reference", type=Path, help="Optional outer Xiaohashu frontend/backend ZIP")
    check_routes(parser.parse_args().reference)
    check_fixtures()

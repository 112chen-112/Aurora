"""Static route and fixture checks. No network, environment variables or running services required."""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
BACKEND = ROOT / "backend"


def read(path):
    return path.read_text(encoding="utf-8-sig")


def check_routes():
    gateway = read(BACKEND / "xiaohashu-gateway/src/main/resources/application.yaml")
    routes = dict((prefix, app) for app, prefix in re.findall(
        r"uri:\s*lb://([\w-]+)\s+predicates:\s+- Path=/([\w-]+)/\*\*\s+filters:\s+- StripPrefix=1", gateway
    ))
    endpoints = set()
    for controller in BACKEND.glob("**/src/main/java/**/*Controller.java"):
        text = re.sub(r"(?m)^\s*//.*$", "", read(controller))
        prefix = re.search(r'@RequestMapping\(\s*(?:value\s*=\s*)?"([^"]+)"', text)
        for post in re.findall(r'@PostMapping\(\s*(?:value\s*=\s*)?"([^"]+)"', text):
            endpoints.add((controller.relative_to(BACKEND).parts[0], (prefix[1] if prefix else "") + post))

    calls = set()
    for api in (ROOT / "frontend/src/api").glob("*.js"):
        js = read(api)
        base = re.search(r"""const API_PREFIX = ['"]([^'"]+)['"]""", js)
        paths = re.findall(r"axios\.post\(\x60\$\{API_PREFIX\}([^\x60]+)\x60", js)
        assert len(paths) == js.count("axios.post("), f"Unrecognized request in {api.name}"
        for part in paths:
            full = base[1] + part
            _, prefix, path = full.split("/", 2)
            assert (routes.get(prefix), "/" + path) in endpoints, full
            calls.add(full)
    assert len(calls) >= 30
    for config in (gateway, read(BACKEND / "xiaohashu-auth/src/main/resources/config/application.yml")):
        assert "token-name: Authorization" in config and "token-prefix: Bearer" in config
    assert "headers.Authorization" in read(ROOT / "frontend/src/axios.js")
    print(f"PASS {len(calls)} frontend POST paths through gateway to controllers, Bearer header contract")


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
    check_routes()
    check_fixtures()

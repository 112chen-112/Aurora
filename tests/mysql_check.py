"""Run only the course tests against a new, short-lived local MySQL 8 instance."""
import os
from pathlib import Path
import secrets
import shutil
import socket
import subprocess
import tempfile
import time

ROOT = Path(__file__).resolve().parents[1]
SCRIPTS = ROOT / "database" / "mysql"


def find(command):
    path = shutil.which(command)
    if not path:
        raise SystemExit(f"Missing executable on PATH: {command}")
    return path


def main():
    server, client, maven = map(find, ("mysqld", "mysql", "mvn"))
    with tempfile.TemporaryDirectory(prefix="aurora-mysql-") as folder:
        work = Path(folder)
        datadir = work / "data"
        datadir.mkdir()
        with socket.socket() as probe:
            probe.bind(("127.0.0.1", 0))
            port = str(probe.getsockname()[1])
        root_password = secrets.token_hex(20)
        password = secrets.token_hex(20)
        init = work / "init.sql"
        init.write_text(
            f"ALTER USER 'root'@'localhost' IDENTIFIED BY '{root_password}';\n"
            f"CREATE USER 'campus_test'@'127.0.0.1' IDENTIFIED BY '{password}';\n"
            "GRANT SELECT,INSERT,UPDATE,DELETE ON xiaohashu.* TO 'campus_test'@'127.0.0.1';\n",
            encoding="ascii",
        )
        args = [server, "--no-defaults", f"--datadir={datadir}", "--mysqlx=0", "--skip-log-bin"]
        subprocess.run([*args, "--initialize-insecure"], check=True, cwd=work)
        server_args = [*args, "--bind-address=127.0.0.1", f"--port={port}", f"--init-file={init}",
                       "--innodb-flush-log-at-trx-commit=2"]
        if os.name != "nt":
            server_args += [f"--socket={work / 'mysql.sock'}", f"--pid-file={work / 'mysql.pid'}"]
        proc = subprocess.Popen(server_args, cwd=work)
        admin = [client, "--no-defaults", "--protocol=tcp", "--host=127.0.0.1", "--port=" + port,
                 "--user=root", "--default-character-set=utf8mb4", "--batch", "--skip-column-names"]
        env = dict(os.environ, MYSQL_PWD=root_password)
        ready = False
        try:
            for _ in range(120):
                if proc.poll() is not None:
                    raise RuntimeError("Test mysqld stopped during startup")
                result = subprocess.run([*admin, "--execute=SELECT @@datadir"], env=env, capture_output=True)
                if result.returncode == 0 and Path(result.stdout.decode().strip()).resolve() == datadir.resolve():
                    ready = True
                    break
                time.sleep(0.25)
            if not ready:
                raise RuntimeError("Could not confirm the temporary MySQL data directory")
            for number in range(1, 8):
                path, = SCRIPTS.glob(f"{number:02d}-*.sql")
                print("MySQL", path.name, flush=True)
                subprocess.run(admin, input=path.read_bytes(), env=env, check=True, stdout=subprocess.DEVNULL)
            command = [maven, "-B", "-ntp", "-f", "backend/pom.xml", "-pl",
                       ":xiaohashu-note-biz,:xiaohashu-comment-biz,:xiaohashu-count-biz,:xiaohashu-user-relation-biz", "-am",
                       "-Dtest=Campus*MySqlTest", "-Dsurefire.failIfNoSpecifiedTests=false", "test"]
            subprocess.run(command, cwd=ROOT, check=True,
                           env=dict(os.environ, AURORA_TEST_PORT=port, AURORA_TEST_PASSWORD=password))
            extra = SCRIPTS.parent / "optional" / "scale-demo.sql"
            subprocess.run(admin, input=extra.read_bytes(), env=env, check=True, stdout=subprocess.DEVNULL)
            check = """USE xiaohashu;
                SELECT (SELECT COUNT(*) FROM t_user), COUNT(*), SUM(result <> '一致'),
                       (SELECT COUNT(*) FROM information_schema.REFERENTIAL_CONSTRAINTS
                         WHERE CONSTRAINT_SCHEMA='xiaohashu') FROM v_note_interactions;"""
            result = subprocess.check_output(admin, input=check.encode(), env=env)
            if result.split() != [b"103", b"303", b"0", b"25"]:
                raise RuntimeError(f"Unexpected scale or consistency result: {result!r}")
            print("PASS 103 users, 303 public notes, 0 discrepancies, 25 foreign keys")
        finally:
            if ready and proc.poll() is None:
                subprocess.run([*admin, "--execute=SHUTDOWN"], env=env, check=False)
            if proc.poll() is None:
                try:
                    proc.wait(timeout=15)
                except subprocess.TimeoutExpired:
                    proc.terminate()
                    proc.wait(timeout=15)


if __name__ == "__main__":
    main()

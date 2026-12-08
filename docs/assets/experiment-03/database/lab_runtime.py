"""Optional workspace-only lab runtime. No system service/config changes.

Two terminals:
  python database/lab_runtime.py db
  python database/lab_runtime.py app
After the app starts:
  python database/lab_runtime.py http-tests
Requires preinstalled MySQL8 and JDK17+. Random credentials stay outside outputs.
"""
from pathlib import Path
import argparse, json, os, re, secrets, socket, subprocess, sys, time

PROJECT=Path(__file__).resolve().parents[1]
WORKSPACE=Path(__file__).resolve().parents[3]
parser=argparse.ArgumentParser()
parser.add_argument('action',choices=['db','app','http-tests','status','stop-db'])
parser.add_argument('--runtime-dir',default=str(WORKSPACE/'work/mysql-exp03-repro'))
parser.add_argument('--mysql-bin',default=os.environ.get('MYSQL_BIN_DIR',r'D:\MySQL\MySQL Server 8.0\bin'))
parser.add_argument('--java-home',default=os.environ.get('JAVA_HOME',r'D:\develop\Java\jdk-21'))
args=parser.parse_args();runtime=Path(args.runtime_dir).resolve();binary=Path(args.mysql_bin)
state=runtime/'private-runtime.json'
def sql(text,password,user='root',database=None):
    command=[str(binary/'mysql.exe'),'--no-defaults','--protocol=TCP','--host=127.0.0.1','--port=13306','--user='+user,'--connect-expired-password','--default-character-set=utf8mb4','--batch','--raw']
    if database:command.append(database)
    result=subprocess.run(command,input=text.encode('utf-8'),capture_output=True,env=dict(os.environ,MYSQL_PWD=password),timeout=60)
    if result.returncode:raise RuntimeError(result.stderr.decode('utf-8','replace'))
    return result.stdout.decode('utf-8','replace')
def open_port():
    with socket.socket() as s:s.settimeout(1);return s.connect_ex(('127.0.0.1',13306))==0
if args.action=='db':
    runtime.mkdir(parents=True,exist_ok=True)
    if open_port():raise SystemExit('Port 13306 already in use. Refusing to initialize or change an unknown running instance.')
    if not state.exists():
        if (runtime/'data').exists():raise SystemExit('Unregistered datadir exists. Refusing to overwrite/delete it.')
        subprocess.run([str(binary/'mysqld.exe'),'--no-defaults','--initialize','--basedir='+str(binary.parent),'--datadir=./data','--log-error=../initialization-private.log'],cwd=runtime,check=True)
        text=(runtime/'initialization-private.log').read_text(encoding='utf-8',errors='replace')
        match=re.search(r'root@localhost: (\S+)',text)
        if not match:raise SystemExit('No temporary credential found; inspect private initialization log locally.')
        state.write_text(json.dumps({'initial_password':match.group(1),'root_password':secrets.token_urlsafe(30),'app_password':secrets.token_urlsafe(30)}),encoding='utf-8')
    info=json.loads(state.read_text())
    command=[str(binary/'mysqld.exe'),'--no-defaults','--basedir='+str(binary.parent),'--datadir=./data','--port=13306','--bind-address=127.0.0.1','--mysqlx=OFF','--local-infile=OFF','--log-error=../server-private.log']
    log=(runtime/'process-private.log').open('ab')
    process=subprocess.Popen(command,cwd=runtime,stdin=subprocess.DEVNULL,stdout=log,stderr=log,creationflags=getattr(subprocess,'CREATE_NO_WINDOW',0))
    try:
        for _ in range(150):
            if open_port():break
            if process.poll() is not None:raise SystemExit('MySQL exited; inspect server-private.log.')
            time.sleep(.2)
        if not open_port():raise SystemExit('MySQL startup timed out.')
        if 'initial_password' in info:
            sql("ALTER USER 'root'@'localhost' IDENTIFIED BY '"+info['root_password']+"';",info['initial_password'])
            del info['initial_password'];state.write_text(json.dumps(info),encoding='utf-8')
        sql("CREATE DATABASE IF NOT EXISTS mes_exp02 CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci; CREATE USER IF NOT EXISTS 'mes_app'@'127.0.0.1' IDENTIFIED BY '"+info['app_password']+"'; GRANT SELECT,INSERT,UPDATE,DELETE ON mes_exp02.* TO 'mes_app'@'127.0.0.1';",info['root_password'])
        for name in ['schema.sql','data.sql']:sql((PROJECT/'database'/name).read_text(encoding='utf-8'),info['root_password'],database='mes_exp02')
        print('Workspace MySQL8 ready on 127.0.0.1:13306; schema and demo data imported. Keep this terminal open.',flush=True)
        process.wait()
    except KeyboardInterrupt:pass
    finally:
        if process.poll() is None:
            try:sql('SHUTDOWN;',info['root_password'])
            except Exception:process.terminate()
            process.wait(timeout=30)
elif args.action=='status':
    print('MySQL13306 accepting:',open_port(),'private runtime exists:',state.exists())
else:
    if not state.exists():raise SystemExit('Start db first, or configure an external MySQL instance using the README.')
    info=json.loads(state.read_text())
    if args.action=='stop-db':sql('SHUTDOWN;',info['root_password']);print('Workspace MySQL shutdown requested.')
    elif args.action=='app':
        env=dict(os.environ,MES_DB_PASSWORD=info['app_password'],MES_DB_USER='mes_app',MES_DB_URL='jdbc:mysql://127.0.0.1:13306/mes_exp02?useUnicode=true&characterEncoding=UTF-8&serverTimezone=Asia/Shanghai')
        raise SystemExit(subprocess.call([str(Path(args.java_home)/'bin/java.exe'),'-jar','mes-scheduling-0.1.0.jar'],cwd=PROJECT/'mes-scheduling',env=env))
    elif args.action=='http-tests':
        raise SystemExit(subprocess.call([sys.executable,'-X','utf8',str(PROJECT/'evidence/run_integration.py')]))

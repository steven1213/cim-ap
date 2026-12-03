#!/usr/bin/env bash
# =============================================================================
# cim-ap 本地一键启动 / 停止 / 状态脚本（Windows Git Bash / macOS / Linux 通用）
#
# 用法：
#   ./scripts/dev.sh start             # 启动所有「默认启用」项目的后端+前端
#   ./scripts/dev.sh start iam mes     # 只启动指定项目
#   ./scripts/dev.sh start --be iam    # 只启动后端
#   ./scripts/dev.sh start --fe mes    # 只启动前端
#   ./scripts/dev.sh stop              # 停止所有（按端口杀进程）
#   ./scripts/dev.sh stop mes          # 只停 mes
#   ./scripts/dev.sh restart iam       # 重启指定项目
#   ./scripts/dev.sh status            # 查看全部端口状态
#   ./scripts/dev.sh logs mes be       # 跟踪 mes 后端日志（fe=前端）
#
# 禁用项目（两种方式，CLI 优先）：
#   1) 临时：./scripts/dev.sh start --disable=mes,approval
#   2) 持久：编辑 scripts/dev.conf 写 DISABLED="mes approval"（不存在则全启）
#
# 零注册表——项目按约定自动发现，新增项目无需改本脚本：
#   后端：business/<名>/server/，端口读 src/main/resources/application.yml 的
#         server.port，jar 取 target/ 下 *-server.jar（排除 sources/original）
#   前端：business/<名>/web/package.json 存在即启用，端口取 dev 脚本里的
#         --port（缺省回读 vite.config.ts 的 port）
# 服务以后台进程运行，日志在 scripts/dev-logs/<项目>-{be,fe}.log，停止用 stop。
# =============================================================================
set -u
cd "$(dirname "$0")/.."   # 始终以仓库根为工作目录（与手动启动保持一致）
LOG_DIR="$(dirname "$0")/dev-logs"
mkdir -p "$LOG_DIR"

# ------------------------- 项目自动发现 -------------------------
NAMES=(); JARS=(); BEPORTS=(); FEDIRS=(); FEPORTS=()

for srv in business/*/server; do
  [ -d "$srv" ] || continue
  name="$(basename "$(dirname "$srv")")"

  # 端口：application.yml 的 server.port
  yml="$srv/src/main/resources/application.yml"
  beport="$(awk '/^server:/{f=1;next} f&&/^[[:space:]]+port:/{print $2; exit}' "$yml" 2>/dev/null | tr -dc '0-9')"
  if [ -z "$beport" ]; then
    echo "⚠ 跳过 $name：未能从 $yml 解析到 server.port" >&2
    continue
  fi

  # jar：target 下 *-server.jar（可能有多个构建产物，取最新）
  jar="$(ls -t "$srv"/target/*-server.jar 2>/dev/null | grep -v sources | grep -v original | head -1 || true)"

  # 前端：web/package.json 存在即有前端，端口取 dev 脚本 --port，回读 vite.config.ts
  fedir="-"; feport=""
  web="$(dirname "$srv")/web"
  if [ -f "$web/package.json" ]; then
    fedir="$web"
    feport="$(sed -n 's/.*--port[[:space:]]\+\([0-9]\+\).*/\1/p' "$web/package.json" | head -1)"
    [ -z "$feport" ] && feport="$(grep -oE '(^|[[:space:]])port:[[:space:]]*[0-9]+' "$web/vite.config.ts" 2>/dev/null | grep -oE '[0-9]+' | head -1)"
  fi

  NAMES+=("$name"); JARS+=("$jar"); BEPORTS+=("$beport"); FEDIRS+=("$fedir"); FEPORTS+=("$feport")
done

idx() {  # $1=name $2=数组名前缀(JARS/BEPORTS/FEDIRS/FEPORTS)
  local i
  for i in "${!NAMES[@]}"; do
    [ "${NAMES[$i]}" = "$1" ] || continue
    case "$2" in
      JARS)    echo "${JARS[$i]}" ;;
      BEPORTS) echo "${BEPORTS[$i]}" ;;
      FEDIRS)  echo "${FEDIRS[$i]}" ;;
      FEPORTS) echo "${FEPORTS[$i]}" ;;
    esac
    return
  done
}

# 持久化禁用清单：把想默认不启动的名字写进 dev.conf（本文件不会被脚本改写）
CONF="$(dirname "$0")/dev.conf"
DISABLED=""
[ -f "$CONF" ] && . "$CONF"

# ------------------------- 解析参数 -------------------------
CMD="${1:-}"; shift || true
ONLY_BE=0; ONLY_FE=0
NAMES_ARG=""; DISABLE_CLI=""
for a in "$@"; do
  case "$a" in
    --be)         ONLY_BE=1 ;;
    --fe)         ONLY_FE=1 ;;
    --disable=*)  DISABLE_CLI="${a#--disable=}" ;;
    *)            NAMES_ARG="$NAMES_ARG $a" ;;
  esac
done
DISABLE_CLI="${DISABLE_CLI//,/ }"

target_enabled() {  # $1=name
  local d=" $DISABLE_CLI "
  [ "$d" = "  " ] && d=" $DISABLED "
  case "$d" in *" $1 "*) return 1 ;; esac
  return 0
}
all_names() { echo "${NAMES[*]}" | tr ' ' '\n' | paste -sd' ' -; }
pick_targets() {
  if [ -n "$(echo "$NAMES_ARG" | tr -d ' ')" ]; then
    for n in $NAMES_ARG; do
      found=0
      for e in "${NAMES[@]}"; do [ "$e" = "$n" ] && found=1 && break; done
      if [ $found -eq 0 ]; then echo "✗ 未知项目: $n（可选: $(all_names)）" >&2; exit 1; fi
      echo "$n"
    done
  else
    for n in "${NAMES[@]}"; do target_enabled "$n" && echo "$n"; done
  fi
}

# ------------------------- 端口工具 -------------------------
port_pid() {
  netstat -ano 2>/dev/null | grep "LISTENING" | grep -E ":$1[[:space:]]" | awk '{print $NF}' | head -1
}
is_up() { [ -n "$(port_pid "$1")" ]; }
be_up() { is_up "$(idx "$1" BEPORTS)"; }
fe_up() { [ "$(idx "$1" FEDIRS)" = "-" ] || is_up "$(idx "$1" FEPORTS)"; }

# ------------------------- 动作 -------------------------
start_one() {
  local n="$1" jar beport fedir feport log pid
  jar="$(idx "$n" JARS)"; beport="$(idx "$n" BEPORTS)"
  fedir="$(idx "$n" FEDIRS)"; feport="$(idx "$n" FEPORTS)"

  if [ $ONLY_FE -eq 0 ]; then
    log="$LOG_DIR/$n-be.log"
    if be_up "$n"; then echo "· $n 后端 :$beport 已在运行，跳过"
    elif [ -z "$jar" ]; then
      echo "✗ $n 未找到构建产物（business/$n/server/target/*-server.jar）"
      echo "  先构建: mvn -f business/$n/server/pom.xml clean package"
    else
      nohup java -jar "$jar" > "$log" 2>&1 &
      pid=$!
      echo "✓ $n 后端启动中 :$beport (pid $pid, 日志 $log)"
    fi
  fi

  if [ $ONLY_BE -eq 0 ] && [ "$fedir" != "-" ]; then
    log="$LOG_DIR/$n-fe.log"
    if fe_up "$n"; then echo "· $n 前端 :$feport 已在运行，跳过"
    elif [ ! -d "$fedir/node_modules" ]; then
      echo "✗ $n 前端缺 node_modules，先执行: npm --prefix $fedir install"
    else
      ( cd "$fedir" && nohup npm run dev > "$LOG_DIR/$n-fe.log" 2>&1 & )
      echo "✓ $n 前端启动中 :$feport (日志 $log)"
    fi
  fi
}

stop_one() {
  local n="$1" stopped=0 pid
  for p in "$(idx "$n" BEPORTS)" "$(idx "$n" FEPORTS)"; do
    [ -z "$p" ] && continue
    pid="$(port_pid "$p")"
    if [ -n "$pid" ]; then
      taskkill //PID "$pid" //F >/dev/null 2>&1 || kill -9 "$pid" >/dev/null 2>&1
      echo "✓ $n :$p 已停止 (pid $pid)"; stopped=1
    fi
  done
  [ $stopped -eq 0 ] && echo "· $n 无运行进程"
}

status_all() {
  printf "%-10s %-6s %-8s %-6s %-8s\n" "项目" "后端" "端口" "前端" "端口"
  printf -- "-------------------------------------------------\n"
  for n in "${NAMES[@]}"; do
    local be fe
    if be_up "$n"; then be="运行"; else be="停止"; fi
    if [ "$(idx "$n" FEDIRS)" = "-" ]; then fe="无"; elif fe_up "$n"; then fe="运行"; else fe="停止"; fi
    printf "%-10s %-6s %-8s %-6s %-8s\n" "$n" "$be" "$(idx "$n" BEPORTS)" "$fe" "$(idx "$n" FEPORTS)"
  done
  echo ""
  echo "禁用清单: ${DISABLE_CLI:-${DISABLED:-无}}（dev.conf 可持久配置；日志: $LOG_DIR）"
}

case "$CMD" in
  start)
    targets="$(pick_targets)"
    [ -z "$targets" ] && { echo "没有可启动的项目（全部被禁用）"; exit 0; }
    echo "启动: $(echo $targets)$( [ $ONLY_BE -eq 1 ] && echo ' （仅后端）' )$( [ $ONLY_FE -eq 1 ] && echo ' （仅前端）' )"
    for n in $targets; do start_one "$n"; done
    ;;
  stop)
    targets="$(pick_targets)"
    for n in $targets; do stop_one "$n"; done
    ;;
  restart)
    targets="$(pick_targets)"
    for n in $targets; do stop_one "$n"; done
    sleep 2
    for n in $targets; do start_one "$n"; done
    ;;
  status)
    status_all
    ;;
  logs)
    n="${2:-}"; side="${3:-be}"
    [ -z "$n" ] && { echo "用法: $0 logs <项目> [be|fe]"; exit 1; }
    f="$LOG_DIR/$n-$side.log"
    [ -f "$f" ] || { echo "日志不存在: $f"; exit 1; }
    tail -f "$f"
    ;;
  *)
    sed -n '2,36p' "$0"; exit 1
    ;;
esac

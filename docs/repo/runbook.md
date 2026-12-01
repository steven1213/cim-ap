# 运行手册（Runbook）

> 本文件是 cim-ap **本地开发 / 测试 / 冒烟操作细节的唯一权威来源**。
> `.workbuddy/memory/MEMORY.md` 只保留「铁律 + 指向本文件的索引」；操作命令、端口、故障对策一律查这里。
> 维护规则：踩到新坑 → 先落本文件对应小节，再决定是否值得在 MEMORY.md 留一行提醒。

## 1. 前置条件

| 依赖 | 说明 |
| --- | --- |
| Redis 6379 | **所有 ap 的硬前置**，未起则 ap 在 Tomcat 启动后因连接拒绝退出 |
| JDK 21 + Maven | 后端；平台模块与业务 ap 分开构建 |
| Node | 前端各 ap web（Vite）与 `pw-smoke/` 冒烟脚本 |

## 2. 服务与端口清单

| 服务 | 端口 | 备注 |
| --- | --- | --- |
| iam-ap server | 8081 | 统一登录页 / JWKS 签发方 |
| mds-ap server | 8082 | |
| mes-ap server | 8083 | |
| rms-ap server | 8084 | |
| approval-ap server | 8085 | Flowable 7 |
| iam-ap web (Vite) | 5171 | |
| mds-ap web (Vite) | 5172 | |
| rms-ap web (Vite) | 5174 | |
| approval-ap web (Vite) | 5175 | |

### 2.1 ⚠️ 多实例水平扩展部署检查项（架构原则评审 2026-12-01）

同库多实例部署（N+1 冗余 / 水平扩展）前逐项核对，任何一项不满足都会**静默不一致**而非报错：

| # | 检查项 | 不满足的后果 |
| --- | --- | --- |
| 1 | Redis 可达（本就硬前置） | 见 §1；以下 2–5 全部失效 |
| 2 | 种子互斥：`cim.seed.lock.enabled=true`（默认） | 两实例同时启动并发跑种子，CatalogSeed 竞争落败方启动中止；锁表 `cim_seed_lock` 由编排器幂等自建 |
| 3 | MQ 消费幂等走 `RedisIdempotencyStore`（Redis 缺席会静默降级 InMemory） | 跨实例重复消费 |
| 4 | 缓存 L1 配合 `CacheInvalidationBroadcaster`（Redis 广播失效） | 各实例读到本实例旧值 |
| 5 | SSE 通知走 `RedisSseFanout`（非 `LocalSseFanout`） | 连接在其他实例上的客户端收不到事件（丢消息） |
| 6 | 数据库层编辑锁（cim-jpa-starter EditLockSupport）本就 DB 实现，无需动作 | — |

> 平台约定：凡 `InMemory*/Local*` 前缀的平台默认实现都是**仅单实例正确**，javadoc 有 ⚠ 标注；多实例必须启用对应 Redis 实现。

## 3. 启动 / 停止服务

### 3.1 停止
- **按端口查 PID 再停**：`netstat -ano | findstr :8082` → `taskkill /PID <pid> /F`。
- 重打包（`mvn package`）前**必须先停旧 JVM**：运行中的进程锁住 target jar，repackage rename 会抛 `PluginExecutionException`（文件锁，实踩多次）。

### 3.2 启动（推荐：直跑 jar，省内存）
```bash
# 先打包（跳测试）
cd <ap绝对路径> && mvn package -DskipTests
# 托管后台直跑（限堆，省 launcher ~650MB/个）
java -Xmx384m -jar target/*.jar --server.port=8082
```
- **必须用工具的托管后台能力（run_in_background）**：`(cmd &)` / `nohup` 脱管进程会随 Bash 会话退出被杀（8081/8082 实踩）。
- Bash 工作目录每条命令重置 → `mvn` 类命令必须整条内联 `cd <绝对路径> && ...`，否则 `NoPluginFoundForPrefixException` 静默退。

### 3.3 启动（备选：spring-boot:run）
```bash
cd <ap绝对路径> && export SERVER__PORT=8082 && mvn spring-boot:run
```

### 3.4 ⚠️ SERVER__PORT 环境变量劫持（三踩级）
宿主环境存在 `SERVER__PORT=<随机端口>`（WorkBuddy 宿主进程自用，数字每次会话都变），Spring relaxed binding 会把它认成 `server.port` → 启动即 `Port xxxxx was already in use`，与项目 yml 无关。**必须显式 `export SERVER__PORT=<目标端口>` 或 `--server.port=<目标端口>` 覆盖**（命令行参数优先级高于环境变量）。

### 3.5 重启联动
- **IAM 重启后 MDS 必跟重启**：MDS 缓存 JWKS 旧钥，IAM 换钥后 MDS 一律 401。
- 改认证态（准入/权限/种子）后必须真起服务验证，不能只跑单测。

## 4. 构建与测试

### 4.1 构建纪律
- 业务 ap 独立构建；**改平台模块后必须 `mvn install`**，依赖它的 ap 才能编译到新代码。
- **同模块禁止并发 mvn**（两个会话同时跑会撞 target）。

### 4.2 测试命令
```bash
# 平台（13 模块）
cd <repo>/platform/server && mvn -o test
# 业务 ap（关 notify 集群，rms/approval 需要）
cd <repo>/business/rms-ap/server && mvn -o test -Dcim.notify.cluster.enabled=false
# 单测类 + SQL 日志
mvn -o test -Dtest=XxxTest -Dlogging.level.cim.jpa.sql=DEBUG
# surefire fork 挂时限 fork 堆
mvn -o test -DargLine="-Xmx512m -XX:MaxMetaspaceSize=256m"
```

### 4.3 测试工程约定（详见各 ap 测试基类）
- 关认证三连：`enabled=false` + exclude 三件套；自建 app/admin 须 `bootstrap.enabled=false`。
- 各测试类用不同 H2 库名 + `@DirtiesContext(AFTER_CLASS)`；H2 重启清数据，种子 Runner 幂等 ensure。
- Flow assign 必传 `recipeRule: GENERATE`；JUnit5 跨 `@Test` 共享状态须 **static** 字段。

### 4.4 ⚠️ Windows commit limit 连锁坑
系统 commit 配额满缸（任务管理器可见）会引发：surefire fork JVM malloc 失败 = **假 BUILD FAILURE**（dumpstream 有 `Chunk::new`）、node OOM、JVM 起不来。对策链：
1. 停掉闲置 JVM / node 进程（8081–8085、5171–5175 逐个查）；
2. 起服务改走「`mvn package -DskipTests` + `java -Xmx384m -jar` 直跑」；
3. 跑测试加 `-DargLine` 限 fork 堆（见 4.2）。

## 5. 冒烟与端到端

### 5.1 HTTP 冒烟
- curl 一律 `--noproxy '*'`：环境代理会拦 127.0.0.1，假报 502/000。
- ap 启动种子窗口期（~3s）内操作会 1404/键回落——起服务后先等种子日志再冒烟。
- 种子日志中文在 GBK 控制台乱码，grep 锚点改用 `mds-console` 等 ASCII 串。
- IAM i18n 远端包正确前缀是 `/api/v1/i18n/messages`（`/api/i18n` 不存在）。

### 5.2 前端 UI 冒烟（Playwright）
- **一律用 `pw-smoke/` 下的 Playwright 脚本**，不用 agent-browser：跨 Bash 调用 ref 必失效（Unknown ref），整页 open 会丢 SPA 会话（SSO 中继往返）。
- 脚本模式：`localStorage['mds-auth']` 取 token 注入；`goto` 全页导航会话不丢；幂等可重跑。
- 行数断言排除 `.ant-table-measure-row`；主从页先等「新建」再等 `#f-*`。
- FormGrid 查看态是 disabled `<input>`，**持久化断言必须 `inputValue()`**，innerText 只能看到表格单元格与标题。
- select 是 antd：点 `.ant-select:has(#f-key)` + `:has-text()`；antd message 3s 消失，连续 toast 先等旧条消失。

## 6. 常见故障速查

| 症状 | 根因 | 对策 |
| --- | --- | --- |
| 启动即 `Port xxxxx already in use`，端口数字每次不同 | 宿主 `SERVER__PORT` 环境变量被 relaxed binding 认作 server.port | 显式 `export SERVER__PORT=<端口>` 或 `--server.port`（§3.4） |
| Tomcat started 后上下文关闭，日志 Redis connection refused | Redis 未起 | 先起 Redis（§1） |
| 测试假 BUILD FAILURE，dumpstream 有 `Chunk::new` | Windows commit limit 满缸 → surefire fork malloc 失败 | 停闲置 JVM + `-DargLine` 限堆（§4.4） |
| `mvn package` 抛 PluginExecutionException（repackage rename） | 旧进程锁 target jar | 先 taskkill 旧 JVM（§3.1） |
| MDS 全接口 401 而 IAM 正常 | IAM 重启换了 JWKS 钥匙，MDS 缓存旧钥 | MDS 跟着重启（§3.5） |
| curl 报 502/000 但服务在线 | 环境代理拦 127.0.0.1 | `curl --noproxy '*'`（§5.1） |
| 冒烟 1404 / 错误文案回落 code 默认值 | ap 启动种子窗口期未过，消息表键未就绪 | 等种子完成再冒烟（§5.1） |

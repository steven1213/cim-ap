package com.cim.spring.support.seed;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import javax.sql.DataSource;

import lombok.extern.slf4j.Slf4j;

/**
 * 基于 JDBC 的种子互斥租约——同一数据库内多实例互斥，崩溃自愈靠到期接管。
 *
 * <p>设计取舍：</p>
 * <ul>
 *   <li>只用宿主已有 {@link DataSource}（JDK 接口）＋裸 JDBC：spring-support 主代码
 *       不引入 spring-jdbc（该传递依赖由 cim-jpa-starter 携带，见 EditLockSupport 教训）；</li>
 *   <li>锁表 {@code cim_seed_lock} 启动期幂等 DDL 自建（CREATE TABLE IF NOT EXISTS，
 *       H2/MySQL/PostgreSQL 方言一致）——平台级基础设施不要求每个 AP 追加 Flyway 迁移；
 *       若运行账号无 DDL 权限则启动失败并明确提示退出开关；</li>
 *   <li>过期时间存 epoch millis（BIGINT 比较），跨方言零时区歧义；</li>
 *   <li>互斥语义：先清本锁名的过期行，探测无有效租约后 INSERT；与并发方竞速落败
 *       （主键冲突或探测到未过期行）则等待重试，直到成功或超时；</li>
 *   <li>TTL 只需大于一次完整种子编排耗时（种子短平快，默认 5 分钟）；
 *       编排正常结束主动释放，异常路径靠 TTL 兜底。</li>
 * </ul>
 */
@Slf4j
public class DataSourceSeedLock implements SeedLock {

    /** 锁表 DDL（幂等；epoch millis 过期时间，方言无关）。 */
    static final String TABLE_DDL = """
            CREATE TABLE IF NOT EXISTS cim_seed_lock (
                lock_name  VARCHAR(64)  NOT NULL,
                owner      VARCHAR(128) NOT NULL,
                expires_at BIGINT       NOT NULL,
                PRIMARY KEY (lock_name)
            )""";

    private static final String DELETE_EXPIRED =
            "DELETE FROM cim_seed_lock WHERE lock_name = ? AND expires_at < ?";
    private static final String SELECT_HOLDER =
            "SELECT owner, expires_at FROM cim_seed_lock WHERE lock_name = ?";
    private static final String INSERT_LEASE =
            "INSERT INTO cim_seed_lock (lock_name, owner, expires_at) VALUES (?, ?, ?)";
    private static final String RELEASE =
            "DELETE FROM cim_seed_lock WHERE lock_name = ? AND owner = ?";

    private final DataSource dataSource;
    /** 持有者标识：随机 UUID 保证跨进程唯一（不做 hostname/PID 推断，容器环境不可靠）。 */
    private final String owner = UUID.randomUUID().toString();
    private final long ttlMillis;
    private final long maxWaitMillis;
    private final long pollIntervalMillis;
    private volatile boolean tableReady;

    public DataSourceSeedLock(DataSource dataSource, long ttlMillis, long maxWaitMillis) {
        this(dataSource, ttlMillis, maxWaitMillis, 200L);
    }

    /** pollIntervalMillis 仅供测试注入（加速轮询）。 */
    DataSourceSeedLock(DataSource dataSource, long ttlMillis, long maxWaitMillis, long pollIntervalMillis) {
        if (ttlMillis <= 0 || maxWaitMillis <= 0) {
            throw new IllegalArgumentException("ttlMillis/maxWaitMillis 必须为正数");
        }
        this.dataSource = dataSource;
        this.ttlMillis = ttlMillis;
        this.maxWaitMillis = maxWaitMillis;
        this.pollIntervalMillis = pollIntervalMillis;
    }

    @Override
    public void acquire() {
        ensureTable();
        long deadline = System.currentTimeMillis() + maxWaitMillis;
        long now = System.currentTimeMillis();
        while (true) {
            cleanExpired(now);
            if (tryInsert(now)) {
                log.info("[cim-seed] 取得种子互斥锁 owner={} ttl={}ms", owner, ttlMillis);
                return;
            }
            if (now >= deadline) {
                throw new IllegalStateException(
                        "获取种子互斥锁超时（" + maxWaitMillis + " ms）：另一实例可能正在编排种子；"
                                + "若为单实例部署可设置 cim.seed.lock.enabled=false 退出互斥");
            }
            sleepBeforeRetry();
            now = System.currentTimeMillis();
        }
    }

    @Override
    public void release() {
        try (Connection conn = dataSource.getConnection();
                PreparedStatement ps = conn.prepareStatement(RELEASE)) {
            ps.setString(1, SeedOrchestrator.LOCK_NAME);
            ps.setString(2, owner);
            int deleted = ps.executeUpdate();
            if (deleted > 0) {
                log.info("[cim-seed] 释放种子互斥锁 owner={}", owner);
            }
        } catch (SQLException e) {
            // 释放失败由 TTL 到期兜底（其他实例在过期后可接管），不阻断启动流程
            log.warn("[cim-seed] 释放种子互斥锁失败（TTL 到期后其他实例可接管）：{}", e.getMessage());
        }
    }

    /** 清理本锁名已过期的租约行（崩溃自愈的接管入口）。 */
    private void cleanExpired(long now) throws IllegalStateException {
        try (Connection conn = dataSource.getConnection();
                PreparedStatement ps = conn.prepareStatement(DELETE_EXPIRED)) {
            ps.setString(1, SeedOrchestrator.LOCK_NAME);
            ps.setLong(2, now);
            int expired = ps.executeUpdate();
            if (expired > 0) {
                log.warn("[cim-seed] 清理过期种子租约 {} 行（原持有者可能已崩溃）", expired);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("清理过期种子租约失败: " + e.getMessage(), e);
        }
    }

    /**
     * 竞速插入租约。返回 false 表示锁仍被他人有效持有（或与并发方竞速落败）；
     * 真 I/O 故障直接抛出（fail-fast），不当作「锁被占用」无限重试。
     */
    private boolean tryInsert(long now) throws IllegalStateException {
        try (Connection conn = dataSource.getConnection()) {
            if (hasValidLease(conn, now)) {
                return false;
            }
            try (PreparedStatement ps = conn.prepareStatement(INSERT_LEASE)) {
                ps.setString(1, SeedOrchestrator.LOCK_NAME);
                ps.setString(2, owner);
                ps.setLong(3, now + ttlMillis);
                ps.executeUpdate();
                return true;
            }
        } catch (SQLException e) {
            // SQLState 23xxx = 完整性约束违反（主键冲突）——与并发方竞速落败，按占用处理
            if (isDuplicateKey(e)) {
                return false;
            }
            // 其余 SQLException 可能是真 I/O 故障：再探测一次区分
            // 「他人持锁」与「数据库不可用」，绝不能静默当占用空等到超时
            // （否则 DB 断连时误导为「另一实例正在编排种子」，掩盖真实故障）。
            try (Connection conn = dataSource.getConnection()) {
                if (hasValidLease(conn, System.currentTimeMillis())) {
                    return false;
                }
            } catch (SQLException probeFailure) {
                throw new IllegalStateException("种子锁探测失败（数据库不可用）: "
                        + probeFailure.getMessage(), probeFailure);
            }
            throw new IllegalStateException("写入种子租约失败: " + e.getMessage(), e);
        }
    }

    /** SQLState 23xxx＝完整性约束违反（H2/MySQL/PostgreSQL 主键冲突均落此段）。 */
    private static boolean isDuplicateKey(SQLException e) {
        String state = e.getSQLState();
        return state != null && state.startsWith("23");
    }

    /** 是否存在未过期的有效租约（他人持有）。 */
    private boolean hasValidLease(Connection conn, long now) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(SELECT_HOLDER)) {
            ps.setString(1, SeedOrchestrator.LOCK_NAME);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getLong("expires_at") >= now;
            }
        }
    }

    /** 锁表幂等自建；失败即启动失败并给出退出开关提示。 */
    private void ensureTable() {
        if (tableReady) {
            return;
        }
        try (Connection conn = dataSource.getConnection();
                Statement st = conn.createStatement()) {
            st.execute(TABLE_DDL);
            tableReady = true;
        } catch (SQLException e) {
            throw new IllegalStateException("种子锁表创建失败（运行账号可能无 DDL 权限；"
                    + "单实例部署可设置 cim.seed.lock.enabled=false 退出互斥）: " + e.getMessage(), e);
        }
    }

    private void sleepBeforeRetry() throws IllegalStateException {
        try {
            Thread.sleep(pollIntervalMillis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("等待种子互斥锁被中断", e);
        }
    }
}

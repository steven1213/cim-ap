package com.cim.spring.support.seed;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import javax.sql.DataSource;

import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * DataSourceSeedLock 互斥语义测试（H2 内存库）——互斥、超时 fail-fast、
 * 崩溃自愈（过期接管）、只释放本持有者、编排器集成（取锁→种子→释放，异常也释放）。
 */
class DataSourceSeedLockTest {

    private DataSource dataSource;

    @BeforeEach
    void setUp() throws SQLException {
        JdbcDataSource ds = new JdbcDataSource();
        ds.setURL("jdbc:h2:mem:seedlock-" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        dataSource = ds;
        resetTable();
    }

    /** 重建空锁表（部分用例需在 acquire 之前手工插入租约行）。 */
    private void resetTable() throws SQLException {
        try (Connection conn = dataSource.getConnection();
                Statement st = conn.createStatement()) {
            st.execute("DROP TABLE IF EXISTS cim_seed_lock");
            st.execute(DataSourceSeedLock.TABLE_DDL);
        }
    }

    private DataSourceSeedLock lock(long ttl, long maxWait, long poll) {
        return new DataSourceSeedLock(dataSource, ttl, maxWait, poll);
    }

    private int countRows() throws SQLException {
        try (Connection conn = dataSource.getConnection();
                Statement st = conn.createStatement();
                ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM cim_seed_lock")) {
            rs.next();
            return rs.getInt(1);
        }
    }

    /** 直接插入一条租约（模拟他方持有 / 已崩溃残留）。 */
    private void insertLease(String owner, long expiresAt) throws SQLException {
        try (Connection conn = dataSource.getConnection();
                PreparedStatement ps = conn.prepareStatement(
                        "INSERT INTO cim_seed_lock (lock_name, owner, expires_at) VALUES (?, ?, ?)")) {
            ps.setString(1, SeedOrchestrator.LOCK_NAME);
            ps.setString(2, owner);
            ps.setLong(3, expiresAt);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------ 基本语义

    @Test
    void acquireThenReleaseAllowsReacquire() {
        DataSourceSeedLock lock = lock(60_000, 2_000, 20);
        lock.acquire();
        lock.release();
        // 释放后可再次获取（表还在，幂等 DDL 不重建）
        DataSourceSeedLock again = lock(60_000, 2_000, 20);
        again.acquire();
        again.release();
    }

    @Test
    void secondInstanceTimesOutFailFast() {
        DataSourceSeedLock first = lock(60_000, 2_000, 20);
        first.acquire();
        DataSourceSeedLock second = lock(60_000, 200, 20);
        assertThatThrownBy(second::acquire)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("超时")
                .hasMessageContaining("cim.seed.lock.enabled=false");
    }

    @Test
    void dbOutageFailsFastInsteadOfWaitingForTimeout() throws SQLException {
        // 前两次连接正常（ensureTable + cleanExpired），第三次起模拟 DB 断连
        DataSource flaky = mock(DataSource.class);
        when(flaky.getConnection())
                .thenAnswer(inv -> dataSource.getConnection())
                .thenAnswer(inv -> dataSource.getConnection())
                .thenThrow(new SQLException("simulated DB outage"));
        DataSourceSeedLock lock = new DataSourceSeedLock(flaky, 60_000, 5_000, 20);
        long start = System.currentTimeMillis();
        assertThatThrownBy(lock::acquire)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("探测失败")
                .hasMessageNotContaining("超时");
        assertThat(System.currentTimeMillis() - start)
                .as("真 I/O 故障应 fail-fast，不空等 5s 租约超时（旧实现静默按占用处理）")
                .isLessThan(1_000);
    }

    @Test
    void expiredLeaseIsTakenOver() throws SQLException {
        // 崩溃自愈：残留已过期租约，新实例最迟 TTL 后可接管
        insertLease("dead-instance", System.currentTimeMillis() - 1);
        DataSourceSeedLock lock = lock(60_000, 2_000, 20);
        lock.acquire();
        assertThat(countRows()).isEqualTo(1);
        lock.release();
    }

    @Test
    void releaseOnlyOwnLease() throws SQLException {
        DataSourceSeedLock lock = lock(60_000, 2_000, 20);
        lock.acquire();
        assertThat(countRows()).isEqualTo(1);
        lock.release();
        assertThat(countRows()).isZero();
    }

    // ------------------------------------------------------------------ 编排器集成

    @Test
    void orchestratorRunsSeedsWhileHoldingLock() {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(catalog("dict", journal));
        new SeedOrchestrator(units, recordingLock(journal, 60_000, 2_000), null).run(null);
        assertThat(journal).containsExactly("acquire", "dict", "release");
    }

    @Test
    void lockReleasedEvenWhenCatalogSeedFails() throws SQLException {
        List<String> journal = new ArrayList<>();
        List<SeedUnit> units = List.of(new SeedUnit() {
            @Override
            public String id() {
                return "broken";
            }

            @Override
            public Set<String> dependsOn() {
                return Set.of();
            }

            @Override
            public void seed() {
                journal.add("broken");
                throw new IllegalStateException("库不可用");
            }
        });
        assertThatThrownBy(() ->
                new SeedOrchestrator(units, recordingLock(journal, 60_000, 2_000), null).run(null))
                .isInstanceOf(IllegalStateException.class);
        // 异常路径锁也必须释放（否则要等 TTL 才能接管）
        assertThat(journal).containsExactly("acquire", "broken", "release");
        assertThat(countRows()).as("编排失败后锁表应已清空").isZero();
    }

    @Test
    void secondOrchestratorBlockedByFirstInstance() throws SQLException {
        // 模拟两实例先后启动：先手动占锁（第一实例），第二实例编排器超时失败
        DataSourceSeedLock first = lock(60_000, 2_000, 20);
        first.acquire();
        try {
            List<String> journal = new ArrayList<>();
            List<SeedUnit> units = List.of(catalog("dict", journal));
            DataSourceSeedLock second = lock(60_000, 200, 20);
            assertThatThrownBy(() -> new SeedOrchestrator(units, second, null).run(null))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("超时");
            // 种子未执行，锁也未误清
            assertThat(journal).isEmpty();
            assertThat(countRows()).isEqualTo(1);
        } finally {
            first.release();
        }
    }

    private static SeedUnit catalog(String id, List<String> journal) {
        return new SeedUnit() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public Set<String> dependsOn() {
                return Set.of();
            }

            @Override
            public void seed() {
                journal.add(id);
            }
        };
    }

    /** 录制型包装锁：acquire/release 动作记入 journal，便于断言编排时序。 */
    private SeedLock recordingLock(List<String> journal, long ttl, long maxWait) {
        DataSourceSeedLock delegate = lock(ttl, maxWait, 20);
        return new SeedLock() {
            @Override
            public void acquire() {
                delegate.acquire();
                journal.add("acquire");
            }

            @Override
            public void release() {
                delegate.release();
                journal.add("release");
            }
        };
    }
}

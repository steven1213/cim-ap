package com.cim.jpa.editlock;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Map;

/**
 * 业务行编辑锁的原子抢锁 / 释放（「人 vs 人」编辑互斥，非引用保护）。
 *
 * <p>用 {@link JdbcTemplate} 对声明了锁列的表统一实现（表名白名单由宿主注入），
 * 不必在每域仓储里各写一遍 @Modifying JPQL。批量 UPDATE 天然绕过 Hibernate
 * {@code @Filter}（租户过滤）——写路径本就不依赖 @Filter。</p>
 *
 * <p>抢锁条件 {@code (is_occupied = FALSE OR occupied_by = :user OR occupied_at < :expire)}
 * 一次 UPDATE 同时覆盖「空闲可抢 / 本人续锁 / 残留锁超时过期」三种情形；
 * 影响行数 = 0 即「被他人持有且未过期」。锁列 DDL（{@code is_occupied/occupied_by/occupied_at}）
 * 由宿主的 Flyway 迁移负责，本类只做行级操作。</p>
 *
 * <p>宿主按业务命名空间继承或组装本类并注入「类型 → 表名」白名单
 * （如 MDS 由各域 Module 的 {@code editLockTables()} 合并），配合
 * {@code EditLockProperties} 式的 {@code Duration} 超时配置使用。</p>
 */
public class EditLockSupport {

    /** 类型 → 表名白名单（宿主注入；未声明的 type 一律拒绝——防 SQL 注入面）。 */
    private final Map<String, String> tables;

    private final JdbcTemplate jdbc;
    private final Duration timeout;

    public EditLockSupport(JdbcTemplate jdbc, Map<String, String> tables, Duration timeout) {
        this.jdbc = jdbc;
        this.tables = Map.copyOf(tables);
        this.timeout = timeout;
    }

    /** 生效类型集合（含宿主全部贡献）。 */
    public java.util.Set<String> types() {
        return tables.keySet();
    }

    /** 锁状态视图（{@code mine} 由调用方按当前用户判定，这里只给原始态）。 */
    public record LockState(boolean occupied, String occupiedBy, LocalDateTime occupiedAt) {
    }

    /** 当前编辑者由宿主解析（认证体系各异），本类只接收显式 user 参数。 */

    /** 锁状态查询（不落写）。 */
    public LockState state(String type, String id) {
        String table = table(type);
        return jdbc.query(
                "SELECT is_occupied, occupied_by, occupied_at FROM " + table
                        + " WHERE id = ? AND deleted = FALSE",
                rs -> {
                    if (!rs.next()) {
                        return new LockState(false, null, null);
                    }
                    return new LockState(rs.getBoolean(1), rs.getString(2),
                            rs.getObject(3, LocalDateTime.class));
                }, id);
    }

    /**
     * 原子抢锁。成功返回 {@code claimed=true}（此时锁必为本持有者——本人续锁或抢到过期锁）；
     * 失败返回 {@code claimed=false} 并带当前占用者状态，供前端提示「谁正在编辑」。
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public ClaimResult claim(String type, String id, String user) {
        String table = table(type);
        LocalDateTime now = LocalDateTime.now();
        LocalDateTime expire = now.minus(timeout);
        int updated = jdbc.update(
                "UPDATE " + table
                        + " SET is_occupied = TRUE, occupied_by = ?, occupied_at = ?"
                        + " WHERE id = ? AND deleted = FALSE"
                        + "   AND (is_occupied = FALSE OR occupied_by = ? OR occupied_at < ?)",
                user, now, id, user, expire);
        if (updated == 1) {
            return new ClaimResult(true, user, now);
        }
        LockState state = state(type, id);
        return new ClaimResult(false, state.occupiedBy(), state.occupiedAt());
    }

    /**
     * 释放锁。非 force 只清自己的锁（{@code occupied_by = user} 条件）；
     * force 供管理员强制解锁（仍要求具备该域 update 权限，由控制器把关）。
     */
    @Transactional(propagation = Propagation.REQUIRED)
    public boolean release(String type, String id, String user, boolean force) {
        String table = table(type);
        String sql = "UPDATE " + table
                + " SET is_occupied = FALSE, occupied_by = NULL, occupied_at = NULL"
                + " WHERE id = ? AND deleted = FALSE";
        if (!force) {
            sql += " AND occupied_by = ?";
            return jdbc.update(sql, id, user) == 1;
        }
        return jdbc.update(sql, id) == 1;
    }

    protected String table(String type) {
        String table = tables.get(type);
        if (table == null) {
            throw new IllegalArgumentException("未知编辑锁类型: " + type);
        }
        return table;
    }

    /** 抢锁结果：claimed=true 时 occupiedBy 即本人（续锁/抢到过期锁）；false 时为当前占用者。 */
    public record ClaimResult(boolean claimed, String occupiedBy, LocalDateTime occupiedAt) {
    }
}

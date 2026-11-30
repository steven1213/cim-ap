package com.cim.mds.server.editlock;

import com.cim.auth.principal.CimUserPrincipal;
import com.cim.mds.server.meta.MdsDomainModule;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MDS 编辑锁门面——机制在平台 {@link EditLockSupport}（原子抢锁/释放/状态查询），
 * 本类只做 MDS 特有装配：把各域 {@link MdsDomainModule#editLockTables()} 声明的
 * 「类型 → 表名」合并成白名单后委托平台实现（加域不再改本文件）。
 *
 * <p>当前编辑者解析依赖 {@code cim-auth-starter} 的 {@link CimUserPrincipal}，
 * 保留在本类（平台机制层只接收显式 user 参数）。</p>
 */
@Component
public class EditLockSupport extends com.cim.jpa.editlock.EditLockSupport {

    /** URL 上的位置层类型集合（供控制器校验；随模块合并）。 */
    public final Set<String> TYPES;

    public EditLockSupport(JdbcTemplate jdbc,
                           EditLockProperties props,
                           List<MdsDomainModule> modules) {
        super(jdbc, mergedTables(modules), props.getEditLockTimeout());
        this.TYPES = Set.copyOf(types());
    }

    private static Map<String, String> mergedTables(List<MdsDomainModule> modules) {
        Map<String, String> merged = new LinkedHashMap<>();
        if (modules != null) {
            for (MdsDomainModule m : modules) {
                m.editLockTables().forEach((type, table) -> {
                    if (merged.put(type, table) != null) {
                        throw new IllegalStateException("编辑锁 type 重复: " + type + " (module=" + m.key() + ")");
                    }
                });
            }
        }
        return merged;
    }

    /** 当前编辑者（无认证态——测试/开发——回落 anonymous，保证锁语义闭环可测）。 */
    public static String currentUser() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof CimUserPrincipal p && p.username() != null) {
            return p.username();
        }
        return "anonymous";
    }
}

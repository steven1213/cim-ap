package com.cim.mds.server.arch;

import java.util.Set;
import java.util.regex.Pattern;

import org.junit.jupiter.api.Test;

import com.cim.spring.support.testsupport.PackageBoundaryRatchet;

/**
 * MDS 包边界棘轮——规则引擎在平台 test-jar（{@link PackageBoundaryRatchet}），
 * 本类只承载 MDS 的边界口径：
 *
 * <ul>
 *   <li><b>跨域直引</b>：业务域包之间不得引用其它域的 {@code Cim*} 类（实体/Repository），
 *       扫描全限定名任意出现（import 外内联引用是盲区——堵漏口径）；</li>
 *   <li><b>装配层</b>：{@code console} 只许被 {@code *Seed} 种子类引用；</li>
 *   <li><b>基础设施</b>：{@code support}/{@code editlock}/{@code console}/{@code security}
 *       全域可依赖、不受约束。</li>
 * </ul>
 *
 * <p>ALLOWED_EDGES 在 R2（2026-11-30）收敛后清零——棘轮只减不增。</p>
 */
class MdsPackageBoundaryTest {

    /** 基础设施/装配包：全域可依赖，自身不受规则约束。 */
    private static final Set<String> INFRA = Set.of("support", "editlock", "console", "security");

    /** 实体/仓储命名口径：Cim 开头；group(1)=域包、group(2)=类名。 */
    private static final Pattern CIM_CLASS = Pattern.compile("com\\.cim\\.mds\\.server\\.(\\w+)\\.(Cim\\w+)");

    /** 跨域直引边白名单——R2 收敛后清零（pkg -> tgt.Class，仅业务类，种子豁免）。 */
    private static final Set<String> ALLOWED_EDGES = Set.of();

    @Test
    void crossDomainEntityRepositoryImportsAreRatcheted() throws Exception {
        PackageBoundaryRatchet.assertNoNewEdges(
                PackageBoundaryRatchet.locateMainJava("com.cim.mds.server"),
                200, CIM_CLASS, INFRA, ALLOWED_EDGES, "console");
    }
}

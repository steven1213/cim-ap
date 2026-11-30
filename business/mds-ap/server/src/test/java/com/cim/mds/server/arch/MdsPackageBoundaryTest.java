package com.cim.mds.server.arch;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 包边界棘轮测试——「跨域只准依赖对方服务层门面，禁直引实体/仓储」的守门。
 *
 * <p><b>规则</b>：业务域包之间不得 import 其它域的 {@code Cim*} 类（实体 / Repository）；
 * console（装配层）只允许被 {@code *Seed} 种子类引用。基础设施包
 * {@code support} / {@code editlock} / {@code security} 对全域开放。</p>
 *
 * <p><b>棘轮语义</b>：下方 ALLOWED_EDGES 是 2026-11-30 架构评审时的存量盘点
 * （跨域实体/仓储直引共 45 条边）——<b>只允许减少，不允许增加</b>。新增跨域引用
 * 会让本测试变红：请改走对方 AdminService 门面（如 {@code reticle} 删除守门经
 * {@code ReticleReferenceChecker} 防腐接口问 flow 域），或经评审把边录到这里并说明理由。
 * 存量边的收敛路线见 docs/business/mds-ap/server/arch-review-2026-11-30.md。</p>
 */
class MdsPackageBoundaryTest {

    /** 基础设施/装配包：全域可依赖，自身不受规则约束。 */
    private static final Set<String> INFRA = Set.of("support", "editlock", "console", "security");

    /** 实体/仓储命名口径：Cim 开头（业务实体与 Repository 均如此）。 */
    private static final Pattern CIM_CLASS = Pattern.compile("import com\\.cim\\.mds\\.server\\.(\\w+)\\.(Cim\\w+);");

    /** 存量跨域直引边（pkg -> tgt.Class），评审时快照——只减不增。 */
    private static final Set<String> ALLOWED_EDGES = Set.of(
        "flow -> equipment.CimEquipmentClassRepository",
        "flow -> equipment.CimEquipmentRepository",
        "flow -> equipment.CimToolGroupRepository",
        "flow -> equipment.CimToolGroupMemberRepository",
        "flow -> equipment.CimEquipment",
        "flow -> equipment.CimCapabilityRepository",
        "flow -> site.CimTechnologyRepository",
        "flow -> site.CimProduct",
        "flow -> site.CimProductRepository",
        "edc -> flow.CimParamDef",
        "edc -> flow.CimParamDefRepository",
        "edc -> flow.CimFlow",
        "edc -> flow.CimFlowRepository",
        "edc -> flow.CimOperationRepository",
        "edc -> site.CimProductRepository",
        "consumable -> equipment.CimEquipment",
        "consumable -> equipment.CimEquipmentRepository",
        "consumable -> flow.CimFlow",
        "consumable -> flow.CimFlowRepository",
        "consumable -> flow.CimOperation",
        "consumable -> flow.CimOperationRepository",
        "consumable -> flow.CimParamDef",
        "consumable -> flow.CimParamDefRepository",
        "consumable -> site.CimProduct",
        "consumable -> site.CimProductRepository",
        "wiprule -> site.CimProduct",
        "wiprule -> site.CimProductRepository",
        "wiprule -> equipment.CimEquipmentRepository",
        "wiprule -> equipment.CimEquipment",
        "wiprule -> edc.CimEdcParamSetRepository",
        "wiprule -> edc.CimEdcParamSet",
        "wiprule -> inspection.CimInspectionStdRepository",
        "wiprule -> inspection.CimInspectionStd",
        "wiprule -> wafemap.CimWaferMapTemplate",
        "wiprule -> wafemap.CimWaferMapTemplateRepository",
        "carrier -> equipment.CimEquipment",
        "carrier -> equipment.CimEquipmentRepository",
        "equipment -> site.CimAreaRepository",
        "equipment -> site.CimBayRepository",
        "equipment -> site.CimFabRepository",
        "equipment -> site.CimStageRepository",
        "reticle -> equipment.CimEquipment",
        "reticle -> equipment.CimEquipmentRepository",
        "shift -> control.CimControlSwitch",
        "shift -> control.CimControlSwitchRepository"
    );

    private static final Pattern IMPORT = Pattern.compile("^import (?:com\\.cim\\.mds\\.server)\\.(\\w+)\\.\\w+;", Pattern.MULTILINE);

    @Test
    void crossDomainEntityRepositoryImportsAreRatcheted() throws IOException {
        Path root = locateMainJava();
        Map<String, Set<String>> violations = new TreeMap<>();
        Map<String, Set<String>> consoleViolations = new TreeMap<>();

        try (Stream<Path> files = Files.walk(root)) {
            List<Path> java = files.filter(f -> f.toString().endsWith(".java")).toList();
            assertTrue(java.size() > 200, "源码扫描为空? root=" + root);

            for (Path f : java) {
                String rel = root.relativize(f).toString().replace('\\', '/');
                int slash = rel.indexOf('/');
                if (slash < 0) {
                    continue; // 根包下的主应用类，不属任何业务域
                }
                String pkg = rel.substring(0, slash);
                String fileName = f.getFileName().toString();
                if (INFRA.contains(pkg)) {
                    continue;
                }
                String src = Files.readString(f);
                // R1: 跨域 Cim* 实体/仓储直引（棘轮）
                Matcher m = CIM_CLASS.matcher(src);
                while (m.find()) {
                    String edge = pkg + " -> " + m.group(1) + "." + m.group(2);
                    if (!ALLOWED_EDGES.contains(edge)) {
                        violations.computeIfAbsent(edge, k -> new TreeSet<>()).add(rel);
                    }
                }
                // R2: console（装配层）只许种子类引用
                Matcher im = IMPORT.matcher(src);
                while (im.find()) {
                    if (im.group(1).equals("console") && !fileName.matches(".*Seed\\w*\\.java")) {
                        consoleViolations.computeIfAbsent(pkg + " -> console", k -> new TreeSet<>()).add(rel);
                    }
                }
            }
        }

        assertTrue(violations.isEmpty(), () -> "新增跨域实体/仓储直引（棘轮只减不增）:\n  "
                + format(violations) + "\n  改法：走对方 AdminService 门面或防腐接口，评审后可把边录入 ALLOWED_EDGES");
        assertTrue(consoleViolations.isEmpty(), () -> "console 只许被种子类引用:\n  " + format(consoleViolations));
    }

    /** 从 user.dir 向上找 src/main/java/com/cim/mds/server（测试工作目录 = 模块根）。 */
    private static Path locateMainJava() {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve("src/main/java/com/cim/mds/server");
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("找不到 src/main/java/com/cim/mds/server（从 " + Path.of("").toAbsolutePath() + " 向上）");
    }

    private static String format(Map<String, Set<String>> v) {
        List<String> out = new ArrayList<>();
        v.forEach((edge, files) -> out.add(edge + "  <-  " + String.join(", ", files)));
        return String.join("\n  ", out);
    }
}

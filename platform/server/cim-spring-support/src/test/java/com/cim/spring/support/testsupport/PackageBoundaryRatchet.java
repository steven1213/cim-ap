package com.cim.spring.support.testsupport;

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

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 包边界棘轮引擎（测试工具，随 test-jar 发布）——「跨域只准依赖对方门面，
 * 禁直引实体/仓储」的守门实现，供各业务 ap 的 *PackageBoundaryTest 以一行配置复用。
 *
 * <p><b>两条规则</b>：</p>
 * <ul>
 *   <li><b>跨域实体/仓储直引</b>：业务域包内不得出现其它域的受管类（宿主用
 *       「基础包根.域包.类名前缀」正则声明，扫描<b>全限定名任意出现</b>——
 *       import 之外的内联字段/常量引用同样命中，堵盲区）；</li>
 *   <li><b>装配层保护</b>：装配包（如 {@code console}）只许被 {@code *Seed} 种子类引用
 *       （种子/console 同属装配层）。</li>
 * </ul>
 *
 * <p><b>棘轮语义</b>：ALLOWED_EDGES 只允许减少、不允许增加——新增跨域引用即红，
 * 提示改走对方域门面或经评审录边。</p>
 */
public final class PackageBoundaryRatchet {

    private PackageBoundaryRatchet() {
    }

    /**
     * 执行棘轮断言。
     *
     * @param mainJavaRoot   宿主 src/main/java 下的业务根包目录（如 …/com/cim/mds/server）
     * @param minFileCount   源码文件数下限（防「扫到空目录静默通过」）
     * @param foreignClass   外域受管类正则：group(1)=目标域包、group(2)=类名
     *                       （如 {@code com\.cim\.mds\.server\.(\w+)\.(Cim\w+)}）
     * @param infraPackages  基础设施/装配包：全域可依赖，自身不受规则约束
     * @param allowedEdges   存量边白名单（{@code "pkg -> tgt.Class"}），棘轮只减不增
     * @param assemblyPkg    装配包名（只许 *Seed 引用）；null 则跳过该规则
     */
    public static void assertNoNewEdges(Path mainJavaRoot, int minFileCount,
                                        Pattern foreignClass, Set<String> infraPackages,
                                        Set<String> allowedEdges, String assemblyPkg) throws IOException {
        Map<String, Set<String>> violations = new TreeMap<>();
        Map<String, Set<String>> assemblyViolations = new TreeMap<>();
        Pattern importOfAssembly = assemblyPkg == null ? null : Pattern.compile(
                "^import (?:[\\w.]+)\\." + Pattern.quote(assemblyPkg) + "\\.\\w+;", Pattern.MULTILINE);

        try (Stream<Path> files = Files.walk(mainJavaRoot)) {
            List<Path> java = files.filter(f -> f.toString().endsWith(".java")).toList();
            assertTrue(java.size() > minFileCount, "源码扫描为空? root=" + mainJavaRoot);

            for (Path f : java) {
                String rel = mainJavaRoot.relativize(f).toString().replace('\\', '/');
                int slash = rel.indexOf('/');
                if (slash < 0) {
                    continue; // 根包下的主应用类，不属任何业务域
                }
                String pkg = rel.substring(0, slash);
                String fileName = f.getFileName().toString();
                if (infraPackages.contains(pkg)) {
                    continue;
                }
                String src = Files.readString(f);
                boolean isSeed = fileName.matches(".*Seed\\w*\\.java");
                // R1: 跨域受管类直引（棘轮；种子装配器豁免）
                if (!isSeed) {
                    Matcher m = foreignClass.matcher(src);
                    while (m.find()) {
                        String edge = pkg + " -> " + m.group(1) + "." + m.group(2);
                        if (!allowedEdges.contains(edge)) {
                            violations.computeIfAbsent(edge, k -> new TreeSet<>()).add(rel);
                        }
                    }
                }
                // R2: 装配层只许种子类引用
                if (importOfAssembly != null && !isSeed) {
                    Matcher im = importOfAssembly.matcher(src);
                    while (im.find()) {
                        assemblyViolations.computeIfAbsent(pkg + " -> " + assemblyPkg, k -> new TreeSet<>()).add(rel);
                    }
                }
            }
        }

        assertTrue(violations.isEmpty(), () -> "新增跨域实体/仓储直引（棘轮只减不增）:\n  "
                + format(violations) + "\n  改法：走对方域门面或防腐接口，评审后可把边录入 ALLOWED_EDGES");
        assertTrue(assemblyViolations.isEmpty(), () -> assemblyPkg + " 只许被种子类引用:\n  "
                + format(assemblyViolations));
    }

    /** 从 user.dir 向上找宿主业务根包目录（测试工作目录 = 模块根）。 */
    public static Path locateMainJava(String businessRootPackagePath) {
        Path dir = Path.of("").toAbsolutePath();
        for (int i = 0; i < 6 && dir != null; i++, dir = dir.getParent()) {
            Path candidate = dir.resolve("src/main/java/" + businessRootPackagePath.replace('.', '/'));
            if (Files.isDirectory(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("找不到 src/main/java/" + businessRootPackagePath.replace('.', '/')
                + "（从 " + Path.of("").toAbsolutePath() + " 向上）");
    }

    private static String format(Map<String, Set<String>> v) {
        List<String> out = new ArrayList<>();
        v.forEach((edge, files) -> out.add(edge + "  <-  " + String.join(", ", files)));
        return String.join("\n  ", out);
    }
}

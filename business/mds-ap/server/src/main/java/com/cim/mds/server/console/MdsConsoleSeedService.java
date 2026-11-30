package com.cim.mds.server.console;

import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.MdsRoles;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.RoleDef;
import com.cim.spring.support.seed.CatalogSeed;
import com.cim.i18n.model.I18nScope;
import com.cim.i18n.model.LocaleStatus;
import com.cim.i18n.model.SysLocale;
import com.cim.i18n.model.SysLocaleRepository;
import com.cim.i18n.service.I18nService;
import com.cim.system.menu.MenuType;
import com.cim.system.menu.SysMenu;
import com.cim.system.menu.SysMenuRepository;
import com.cim.system.permission.SysPermission;
import com.cim.system.permission.SysPermissionRepository;
import com.cim.system.role.SysRole;
import com.cim.system.role.SysRoleMenu;
import com.cim.system.role.SysRoleMenuRepository;
import com.cim.system.role.SysRolePerm;
import com.cim.system.role.SysRolePermRepository;
import com.cim.system.role.SysRoleRepository;
import com.cim.system.role.SysUserRole;
import com.cim.system.role.SysUserRoleRepository;
import com.cim.system.support.EnableStatus;
import com.cim.system.user.SysUser;
import com.cim.system.user.SysUserRepository;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * MDS 控制台种子服务：把控制台目录（菜单树 / 权限码 / 角色 / 授权 / 译文）幂等写入本 ap 的库
 * （{@code sys_menu} / {@code sys_permission} / {@code sys_role*} / {@code sys_user} / {@code sys_i18n}）。
 *
 * <p><b>目录来源 = 装配层静态部分 + 域模块贡献</b>（R1 SPI）：各域的
 * {@link MdsDomainModule} 由 Spring 收集，其 perms/menus/texts/bizMessages/roleGrants
 * 在此与 {@link MdsConsoleCatalog} 的平台级静态部分合并——加域只写模块，不再改本文件。</p>
 *
 * <p><b>幂等口径：已存在即跳过</b>——管理端在线维护过的菜单/权限/译文不被重启冲掉；仅「首次出现」时写入。
 * 授权同理：某角色「尚无授权」时才写，避免覆盖管理端调整。</p>
 *
 * <p><b>为什么用 Java 而非 Flyway 种子 SQL</b>：与平台 {@code I18nSeedLoader} / IAM
 * {@code IamConsoleSeedService} / RMS 同源做法。走 SQL 需为每种方言各写一份且无法复用实体校验；
 * 菜单父子关系里父 ID 由 {@code IdGenerator} 生成，<b>只有运行期才拿得到</b>，SQL 种子无法表达。
 * Java 侧按唯一键查找即天然幂等。</p>
 *
 * <p><b>直接调仓储而非服务</b>：{@code cim-system} 的 {@code SysRbacService.assignXxx} 带
 * {@code @PreAuthorize}（ROLE_GRANT/USER_GRANT），启动期无 {@code SecurityContext}，
 * 调用会抛 {@code AccessDeniedException}；故授权写入直接落关联表仓储。</p>
 *
 * <p>实现 {@link CatalogSeed}（R3）：种子没跑成 = 管理员没有任何 MDS 权限，属
 * 「启动即故障」，失败让应用启动失败比带病运行更容易被发现与修复。幂等故重启安全；
 * 如需临时跳过用 {@code cim.mds.console.seed-enabled=false}。</p>
 */
@Slf4j
@Service
public class MdsConsoleSeedService implements CatalogSeed {

    @Override
    public String id() {
        return "console";
    }

    /** 授权依赖平台权限码已落库（seedGrants 对缺失码静默跳过，时序错了角色会永久缺码）。 */
    @Override
    public java.util.Set<String> dependsOn() {
        return java.util.Set.of("platform-permission-catalog");
    }

    /** 译文命名空间（{@code sys_i18n.bundle}），与前端内置包 {@code lib/i18n/messages.ts} 对齐。 */
    private static final String BUNDLE = "mds";

    private final SysPermissionRepository permissionRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;
    private final SysRolePermRepository rolePermRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final SysUserRoleRepository userRoleRepository;
    private final SysUserRepository userRepository;
    private final SysLocaleRepository localeRepository;
    private final I18nService i18nService;
    private final MdsConsoleProperties properties;
    /** 域模块贡献（Spring 收集；R1 SPI）。 */
    private final List<MdsDomainModule> modules;

    public MdsConsoleSeedService(SysPermissionRepository permissionRepository,
                                 SysMenuRepository menuRepository,
                                 SysRoleRepository roleRepository,
                                 SysRolePermRepository rolePermRepository,
                                 SysRoleMenuRepository roleMenuRepository,
                                 SysUserRoleRepository userRoleRepository,
                                 SysUserRepository userRepository,
                                 SysLocaleRepository localeRepository,
                                 I18nService i18nService,
                                 MdsConsoleProperties properties,
                                 List<MdsDomainModule> modules) {
        this.permissionRepository = permissionRepository;
        this.menuRepository = menuRepository;
        this.roleRepository = roleRepository;
        this.rolePermRepository = rolePermRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.userRoleRepository = userRoleRepository;
        this.userRepository = userRepository;
        this.localeRepository = localeRepository;
        this.i18nService = i18nService;
        this.properties = properties;
        this.modules = modules;
    }

    /** 执行种子（幂等，全在一个事务内；目录种子，失败即启动失败）。 */
    @Transactional
    @Override
    public void seed() {
        if (!properties.isSeedEnabled()) {
            log.info("[mds-console] 控制台种子已禁用（cim.mds.console.seed-enabled=false）");
            return;
        }
        int permissions = seedPermissions();
        MenuSeed menus = seedMenus();
        Map<String, String> roleIdByCode = seedRoles();
        int grants = seedGrants(roleIdByCode, menus.idByKey());
        boolean adminCreated = properties.isSeedAdminProfile() && seedAdminProfile(roleIdByCode);
        int zhTexts = seedTranslationsZh();
        int enTexts = seedTranslationsEn();
        log.info("[mds-console] 种子完成：权限 +{} · 菜单 +{} · 角色 {} · 授权 +{} · 管理员档案 {} · 译文 zh +{}/en +{}",
                permissions, menus.created(), roleIdByCode.size(), grants,
                adminCreated ? "新建" : "已存在", zhTexts, enTexts);
    }

    /** 菜单种子中间结果。 */
    private record MenuSeed(Map<String, String> idByKey, int created) {
    }

    // ------------------------------------------------------------------ 模块合并（R1 SPI）

    /** 合并后的权限码定义：装配层静态 + 各域模块。 */
    private List<PermDef> allPerms() {
        List<PermDef> out = new java.util.ArrayList<>(MdsConsoleCatalog.permissions());
        modules.forEach(m -> out.addAll(m.perms()));
        return out;
    }

    /** 合并后的菜单树：装配层静态（含分组父节点）在前，域模块片段在后——父必先于子。 */
    private List<MenuDef> allMenus() {
        List<MenuDef> out = new java.util.ArrayList<>(MdsConsoleCatalog.menus());
        modules.forEach(m -> out.addAll(m.menus()));
        // fail-fast：menu key / i18nCode 全局唯一，撞键让启动失败而不是静默错挂父子
        Set<String> keys = new HashSet<>();
        Set<String> codes = new HashSet<>();
        for (MenuDef d : out) {
            if (!keys.add(d.key())) {
                throw new IllegalStateException("菜单 key 重复: " + d.key());
            }
            if (!codes.add(d.i18nCode())) {
                throw new IllegalStateException("菜单 i18nCode 重复: " + d.i18nCode());
            }
        }
        return out;
    }

    /** 合并后的角色定义：静态三个内置角色 + 各域模块 roleGrants 并入对应角色授权。 */
    private List<RoleDef> allRoles() {
        List<RoleDef> out = new java.util.ArrayList<>(MdsConsoleCatalog.roles());
        for (MdsDomainModule m : modules) {
            m.roleGrants().forEach((roleCode, grants) -> {
                for (int i = 0; i < out.size(); i++) {
                    RoleDef r = out.get(i);
                    if (r.code().equals(roleCode)) {
                        Set<String> merged = new java.util.LinkedHashSet<>(r.perms());
                        merged.addAll(grants);
                        out.set(i, new RoleDef(r.code(), r.name(), r.superRole(), List.copyOf(merged)));
                        return;
                    }
                }
                throw new IllegalStateException("模块 %s 的 roleGrants 引用未知角色: %s".formatted(m.key(), roleCode));
            });
        }
        // 超管显式清单补全：模块声明的权限码并入 ADMIN（授权界面回显完整性；
        // 实际鉴权走 isSuper 展开，此处清单只影响种子授权行）
        for (int i = 0; i < out.size(); i++) {
            RoleDef r = out.get(i);
            if (r.superRole()) {
                Set<String> merged = new java.util.LinkedHashSet<>(r.perms());
                modules.forEach(m -> m.perms().forEach(p -> merged.add(p.code())));
                out.set(i, new RoleDef(r.code(), r.name(), r.superRole(), List.copyOf(merged)));
            }
        }
        return out;
    }

    /** 合并后的译文（USER scope）：装配层静态 + 各域模块 texts。 */
    private Map<String, String> textMap(String lang) {
        Map<String, String> out = new LinkedHashMap<>(lang.startsWith("zh")
                ? MdsConsoleCatalog.zhMap() : MdsConsoleCatalog.enMap());
        for (MdsDomainModule m : modules) {
            for (var t : m.texts()) {
                out.put(t.code(), lang.startsWith("zh") ? t.zh() : t.en());
            }
        }
        return out;
    }

    /** 合并后的业务错误文案（SYSTEM scope）：MdsBizMessages 静态 + 各域模块。 */
    private Map<String, String> bizMap(String lang) {
        Map<String, String> out = new LinkedHashMap<>(lang.startsWith("zh") ? MdsBizMessages.ZH : MdsBizMessages.EN);
        for (MdsDomainModule m : modules) {
            out.putAll(lang.startsWith("zh") ? m.bizMessagesZh() : m.bizMessagesEn());
        }
        return out;
    }

    // ------------------------------------------------------------------ 权限

    private int seedPermissions() {
        int n = 0;
        for (PermDef def : allPerms()) {
            if (permissionRepository.findFirstByCodeOrderByCreateTimeAsc(def.code()).isPresent()) {
                continue;
            }
            SysPermission permission = new SysPermission();
            permission.applyCode(def.code());
            permission.setName(def.name());
            permission.setStatus(EnableStatus.ENABLED);
            permissionRepository.save(permission);
            n++;
        }
        return n;
    }

    // ------------------------------------------------------------------ 菜单

    private MenuSeed seedMenus() {
        Map<String, String> idByI18nCode = new HashMap<>();
        for (SysMenu existing : menuRepository.findByOrderBySortNoAsc()) {
            if (existing.getI18nCode() != null) {
                idByI18nCode.put(existing.getI18nCode(), existing.getId());
            }
        }
        Map<String, String> idByKey = new LinkedHashMap<>();
        int created = 0;
        for (MenuDef def : allMenus()) {
            String id = idByI18nCode.get(def.i18nCode());
            if (id == null) {
                SysMenu menu = new SysMenu();
                menu.setI18nCode(def.i18nCode());
                menu.setType(def.type());
                menu.setPath(def.path());
                menu.setComponent(def.component());
                menu.setIcon(def.icon());
                menu.setPermCode(def.permCode());
                menu.setSortNo(def.sortNo());
                menu.setVisible(def.type() != MenuType.BUTTON);
                menu.setStatus(EnableStatus.ENABLED);
                menu.setParentId(def.parentKey() == null ? null : idByKey.get(def.parentKey()));
                id = menuRepository.save(menu).getId();
                idByI18nCode.put(def.i18nCode(), id);
                created++;
            }
            idByKey.put(def.key(), id);
        }
        return new MenuSeed(idByKey, created);
    }

    // ------------------------------------------------------------------ 角色

    private Map<String, String> seedRoles() {
        Map<String, String> idByCode = new LinkedHashMap<>();
        for (RoleDef def : allRoles()) {
            SysRole role = roleRepository.findFirstByCodeOrderByCreateTimeAsc(def.code()).orElse(null);
            if (role == null) {
                role = new SysRole();
                role.setCode(def.code());
                role.setName(def.name());
                role.setIsSuper(def.superRole());
                role.setSortNo(def.superRole() ? 0 : 10);
                role.setStatus(EnableStatus.ENABLED);
                role = roleRepository.save(role);
            }
            idByCode.put(def.code(), role.getId());
        }
        return idByCode;
    }

    // ------------------------------------------------------------------ 授权

    private int seedGrants(Map<String, String> roleIdByCode, Map<String, String> menuIdByKey) {
        Map<String, String> permIdByCode = new HashMap<>();
        for (SysPermission p : permissionRepository.findAll()) {
            if (p.getCode() != null) {
                permIdByCode.putIfAbsent(p.getCode(), p.getId());
            }
        }
        int n = 0;
        for (RoleDef def : allRoles()) {
            String roleId = roleIdByCode.get(def.code());
            if (roleId == null) {
                continue;
            }
            // 权限授权：仅在该角色「尚无授权」时写入，避免覆盖管理端调整
            if (rolePermRepository.findByRoleId(roleId).isEmpty()) {
                for (String code : def.perms()) {
                    String permId = permIdByCode.get(code);
                    if (permId != null) {
                        rolePermRepository.save(SysRolePerm.of(roleId, permId));
                        n++;
                    }
                }
            }
            // 菜单可见性：超管全量（含按钮节点）；非超管仅导航节点（DIR/MENU）
            if (roleMenuRepository.findByRoleId(roleId).isEmpty()) {
                for (MenuDef menuDef : allMenus()) {
                    if (!def.superRole() && menuDef.type() == MenuType.BUTTON) {
                        continue;
                    }
                    String menuId = menuIdByKey.get(menuDef.key());
                    if (menuId != null) {
                        roleMenuRepository.save(SysRoleMenu.of(roleId, menuId));
                        n++;
                    }
                }
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ 管理员档案

    private boolean seedAdminProfile(Map<String, String> roleIdByCode) {
        String username = properties.adminUsername();
        SysUser user = userRepository.findFirstByUsernameOrderByCreateTimeAsc(username).orElse(null);
        boolean created = false;
        if (user == null) {
            user = new SysUser();
            user.setUsername(username);
            user.setExternalId(username);
            user.setDisplayName(properties.getAdminDisplayName());
            user.setLang("zh-CN");
            user.setStatus(EnableStatus.ENABLED);
            user = userRepository.save(user);
            created = true;
        }
        String adminRoleId = roleIdByCode.get(MdsRoles.ADMIN);
        if (adminRoleId != null) {
            String userId = user.getId();
            boolean granted = userRoleRepository.findByUserId(userId).stream()
                    .anyMatch(ur -> adminRoleId.equals(ur.getRoleId()));
            if (!granted) {
                userRoleRepository.save(SysUserRole.of(userId, adminRoleId));
            }
        }
        return created;
    }

    // ------------------------------------------------------------------ 译文

    private int seedTranslationsZh() {
        ensureLocale("zh-CN", "简体中文", true, 0);
        int n = i18nService.seedMessages("zh-CN", textMap("zh-CN"), I18nScope.USER, BUNDLE);
        // 业务错误文案（BizException.of 的 mds.biz.* 键，scope=SYSTEM——与 BizCode 平台键同级）
        n += i18nService.seedMessages("zh-CN", bizMap("zh-CN"), I18nScope.SYSTEM, BUNDLE);
        return n;
    }

    private int seedTranslationsEn() {
        if (!properties.isSeedEnglish()) {
            return 0;
        }
        ensureLocale("en-US", "English", false, 10);
        int n = i18nService.seedMessages("en-US", textMap("en-US"), I18nScope.USER, BUNDLE);
        n += i18nService.seedMessages("en-US", bizMap("en-US"), I18nScope.SYSTEM, BUNDLE);
        return n;
    }

    private void ensureLocale(String code, String name, boolean asDefault, int sortNo) {
        if (localeRepository.findByCode(code).isPresent()) {
            return;
        }
        SysLocale locale = new SysLocale();
        locale.setCode(code);
        locale.setName(name);
        locale.setIsDefault(asDefault);
        locale.setSortNo(sortNo);
        locale.setStatus(LocaleStatus.ENABLED);
        i18nService.saveLocale(locale);
    }
}

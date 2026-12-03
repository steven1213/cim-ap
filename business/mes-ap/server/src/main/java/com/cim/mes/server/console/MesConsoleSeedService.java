package com.cim.mes.server.console;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import com.cim.i18n.model.I18nScope;
import com.cim.i18n.model.LocaleStatus;
import com.cim.i18n.model.SysLocale;
import com.cim.i18n.model.SysLocaleRepository;
import com.cim.i18n.service.I18nService;
import com.cim.spring.support.seed.CatalogSeed;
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

/**
 * MES 控制台种子服务——把 {@link MesConsoleCatalog} 的目录幂等写入本 ap 的库。
 *
 * <p><b>平台编排</b>：实现 {@link CatalogSeed}（非 ApplicationRunner），由 SeedOrchestrator
 * 统一排序、取 DB 租约后驱动；失败即启动中止。依赖平台权限目录
 * （{@code platform-permission-catalog}），确保 {@code sys_*} 表迁移先完成。</p>
 *
 * <p><b>幂等口径：已存在即跳过</b>——管理端在线维护过的菜单/权限/译文不被重启冲掉。</p>
 */
@Slf4j
@Service
public class MesConsoleSeedService implements CatalogSeed {

    /** 译文命名空间（{@code sys_i18n.bundle}），与前端内置包对齐。 */
    private static final String BUNDLE = "mes";

    private final SysPermissionRepository permissionRepository;
    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;
    private final SysRolePermRepository rolePermRepository;
    private final SysRoleMenuRepository roleMenuRepository;
    private final SysUserRepository userRepository;
    private final SysUserRoleRepository userRoleRepository;
    private final SysLocaleRepository localeRepository;
    private final I18nService i18nService;
    private final MesConsoleProperties properties;

    public MesConsoleSeedService(SysPermissionRepository permissionRepository,
                                 SysMenuRepository menuRepository,
                                 SysRoleRepository roleRepository,
                                 SysRolePermRepository rolePermRepository,
                                 SysRoleMenuRepository roleMenuRepository,
                                 SysUserRepository userRepository,
                                 SysUserRoleRepository userRoleRepository,
                                 SysLocaleRepository localeRepository,
                                 I18nService i18nService,
                                 MesConsoleProperties properties) {
        this.permissionRepository = permissionRepository;
        this.menuRepository = menuRepository;
        this.roleRepository = roleRepository;
        this.rolePermRepository = rolePermRepository;
        this.roleMenuRepository = roleMenuRepository;
        this.userRepository = userRepository;
        this.userRoleRepository = userRoleRepository;
        this.localeRepository = localeRepository;
        this.i18nService = i18nService;
        this.properties = properties;
    }

    private record MenuSeed(Map<String, String> idByKey, int created) {}

    @Override
    public String id() {
        return "mes-console";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("platform-permission-catalog");
    }

    /** 执行种子（幂等，全在一个事务内；CatalogSeed 失败即启动中止）。 */
    @Override
    @Transactional
    public void seed() {
        if (!properties.isSeedEnabled()) {
            log.info("[mes-console] 控制台种子已禁用（cim.mes.console.seed-enabled=false）");
            return;
        }
        int permissions = seedPermissions();
        MenuSeed menus = seedMenus();
        Map<String, String> roleIdByCode = seedRoles();
        int grants = seedGrants(roleIdByCode, menus.idByKey());
        boolean adminSeeded = seedAdminProfile(roleIdByCode);
        int zhTexts = seedTranslationsZh();
        int enTexts = seedTranslationsEn();
        log.info("[mes-console] 种子完成：权限 +{} · 菜单 +{} · 角色 {} · 授权 +{} · 管理员建档 {} · 译文 zh +{}/en +{}",
                permissions, menus.created(), roleIdByCode.size(), grants, adminSeeded, zhTexts, enTexts);
    }

    private int seedPermissions() {
        int n = 0;
        for (MesConsoleCatalog.PermDef def : MesConsoleCatalog.permissions()) {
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

    private MenuSeed seedMenus() {
        Map<String, String> idByI18nCode = new HashMap<>();
        for (SysMenu existing : menuRepository.findByOrderBySortNoAsc()) {
            if (existing.getI18nCode() != null) {
                idByI18nCode.put(existing.getI18nCode(), existing.getId());
            }
        }
        Map<String, String> idByKey = new LinkedHashMap<>();
        int created = 0;
        for (MesConsoleCatalog.MenuDef def : MesConsoleCatalog.menus()) {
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

    private Map<String, String> seedRoles() {
        Map<String, String> idByCode = new LinkedHashMap<>();
        for (MesConsoleCatalog.RoleDef def : MesConsoleCatalog.roles()) {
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

    private int seedGrants(Map<String, String> roleIdByCode, Map<String, String> menuIdByKey) {
        Map<String, String> permIdByCode = new HashMap<>();
        for (SysPermission p : permissionRepository.findAll()) {
            if (p.getCode() != null) {
                permIdByCode.putIfAbsent(p.getCode(), p.getId());
            }
        }
        int n = 0;
        for (MesConsoleCatalog.RoleDef def : MesConsoleCatalog.roles()) {
            String roleId = roleIdByCode.get(def.code());
            if (roleId == null) {
                continue;
            }
            if (rolePermRepository.findByRoleId(roleId).isEmpty()) {
                for (String code : def.perms()) {
                    String permId = permIdByCode.get(code);
                    if (permId != null) {
                        rolePermRepository.save(SysRolePerm.of(roleId, permId));
                        n++;
                    }
                }
            }
            if (roleMenuRepository.findByRoleId(roleId).isEmpty()) {
                for (MesConsoleCatalog.MenuDef menuDef : MesConsoleCatalog.menus()) {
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

    /**
     * 首管理员本地授权档案：{@code sys_user}（externalId=username="admin"，与 IAM 引导管理员
     * 一致）+ 授 {@link MesConsoleCatalog#ROLE_ADMIN}。SSO 令牌身份经
     * {@code LocalUserResolver} 按此建档映射，未建档则 /me/menus 为空。
     */
    private boolean seedAdminProfile(Map<String, String> roleIdByCode) {
        if (!properties.isSeedAdminProfile()) {
            return false;
        }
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
        String adminRoleId = roleIdByCode.get(MesConsoleCatalog.ROLE_ADMIN);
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

    private int seedTranslationsZh() {
        ensureLocale("zh-CN", "简体中文", true, 0);
        int n = i18nService.seedMessages("zh-CN", MesConsoleCatalog.zhMap(), I18nScope.USER, BUNDLE);
        // 业务错误文案（BizException.of 的 mes.biz.* 键，scope=SYSTEM）
        n += i18nService.seedMessages("zh-CN", MesBizMessages.ZH, I18nScope.SYSTEM, BUNDLE);
        return n;
    }

    private int seedTranslationsEn() {
        if (!properties.isSeedEnglish()) {
            return 0;
        }
        ensureLocale("en-US", "English", false, 10);
        int n = i18nService.seedMessages("en-US", MesConsoleCatalog.enMap(), I18nScope.USER, BUNDLE);
        n += i18nService.seedMessages("en-US", MesBizMessages.EN, I18nScope.SYSTEM, BUNDLE);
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

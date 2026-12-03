package com.cim.mes.server.controller;

import java.util.List;
import java.util.Set;

import com.cim.auth.principal.CimUserPrincipal;
import com.cim.spring.support.web.Result;
import com.cim.system.menu.MenuNode;
import com.cim.system.rbac.LocalUserResolver;
import com.cim.system.rbac.SysRbacService;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * MES 当前用户端点（对齐 IAM / MDS / approval 的 {@code /me} 形态）。
 *
 * <p>前端启动时打这一枪，据 {@code authEnabled} 决定身份通道：
 * JWT 态身份取自令牌；dev 态（本地关认证）无 principal，只回开关 + 全量菜单树。</p>
 */
@RestController
@RequestMapping("/api/v1/mes")
public class MesMeController {

    @Value("${cim.auth.enabled:false}")
    private boolean authEnabled;

    private final LocalUserResolver userResolver;
    private final SysRbacService rbacService;

    public MesMeController(LocalUserResolver userResolver, SysRbacService rbacService) {
        this.userResolver = userResolver;
        this.rbacService = rbacService;
    }

    /** GET /api/v1/mes/me —— 当前用户档案 + 认证开关。 */
    @GetMapping("/me")
    public Result<MeDto> me() {
        CimUserPrincipal p = principal();
        if (p == null) {
            return Result.ok(new MeDto(null, null, null, List.of(), Set.of(), authEnabled));
        }
        return Result.ok(new MeDto(
                p.userId(), p.username(), p.tenantId(),
                p.roles() == null ? List.of() : List.copyOf(p.roles()),
                p.authoritiesSet() == null ? Set.of() : Set.copyOf(p.authoritiesSet()),
                authEnabled));
    }

    /** GET /api/v1/mes/me/menus —— 当前用户可见菜单（dev 态回全量树）。 */
    @GetMapping("/me/menus")
    public Result<List<MenuNode>> myMenus() {
        CimUserPrincipal p = principal();
        if (p == null) {
            return Result.ok(rbacService.fullMenuTree(false));
        }
        return userResolver.resolve(p.userId(), p.username())
                .map(user -> Result.ok(rbacService.menuTree(user.getId(), false)))
                .orElseGet(() -> Result.ok(List.of()));
    }

    private CimUserPrincipal principal() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof CimUserPrincipal p)) {
            return null;
        }
        return p;
    }

    /** 当前用户档案传输对象。 */
    public record MeDto(
            String userId,
            String username,
            String tenantId,
            List<String> roles,
            Set<String> permissions,
            boolean authEnabled) {
    }
}

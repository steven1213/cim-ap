package com.cim.mes.server.console;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * MES 控制台种子配置（{@code cim.mes.console.*}）。
 *
 * <p>权限码 / 菜单 / 角色 / 授权由 {@link MesConsoleSeedService} 启动时幂等写入本 ap 的库；
 * 幂等口径：<b>已存在即跳过</b>——管理端在线改动不被重启冲掉。</p>
 */
@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "cim.mes.console")
public class MesConsoleProperties {

    /** 是否种子权限码 / 菜单 / 角色 / 授权。默认 true。 */
    private boolean seedEnabled = true;

    /** 是否种子首管理员的本地授权档案（{@code sys_user} + {@code MES_ADMIN}）。默认 true。 */
    private boolean seedAdminProfile = true;

    /** 是否同时种子英文译文（{@code sys_i18n}）。默认 true；纯中文环境可关。 */
    private boolean seedEnglish = true;

    /** 控制台管理员的显示名（种子 {@code sys_user.display_name}）。 */
    private String adminDisplayName = "MES 管理员";

    /** 首管理员用户名（与 IAM 引导管理员一致：externalId=username="admin"）。 */
    public String adminUsername() {
        return "admin";
    }
}

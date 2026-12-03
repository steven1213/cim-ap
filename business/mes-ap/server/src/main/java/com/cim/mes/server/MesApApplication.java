package com.cim.mes.server;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * MES 制造执行系统服务（业务层 ap）。
 *
 * <p>基于 platform 后端底座实现；业务内部的 RBAC 权限由本 ap 自行控制，
 * 跨系统的「准入」由 IAM 统一管控（详见 docs/business/iam-ap）。</p>
 *
 * <p><b>组件扫描范围</b>：本 ap 自身包 + 域模块 {@code com.cim.system}（菜单/RBAC/
 * i18n 管理端点依赖它的仓储与服务）。域模块自带 {@code @EntityScan}/
 * {@code @EnableJpaRepositories}，与本 ap 声明互不重叠——重叠会重复注册仓储 Bean。</p>
 *
 * <p><b>实体/仓储扫描</b>：只声明本 ap 包；漏掉会让
 * {@link com.cim.mes.server.projection.MesMdProjectionRepository} 无 Bean → 启动失败。</p>
 */
@SpringBootApplication(scanBasePackages = {"com.cim.mes.server", "com.cim.system"})
@EntityScan("com.cim.mes.server")
@EnableJpaRepositories("com.cim.mes.server")
public class MesApApplication {

    public static void main(String[] args) {
        SpringApplication.run(MesApApplication.class, args);
    }
}

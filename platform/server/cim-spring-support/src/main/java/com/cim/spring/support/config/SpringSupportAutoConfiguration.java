package com.cim.spring.support.config;

import com.cim.core.port.CurrentUserPort;
import com.cim.core.port.EventPublisher;
import com.cim.core.port.TenantPort;
import com.cim.spring.support.event.SpringEventPublisher;
import com.cim.spring.support.i18n.DefaultMessageResolver;
import com.cim.spring.support.i18n.MessageResolver;
import com.cim.spring.support.metrics.MetricsPort;
import com.cim.spring.support.metrics.NoOpMetricsPort;
import com.cim.spring.support.security.AnonymousCurrentUserPort;
import com.cim.spring.support.seed.DataSourceSeedLock;
import com.cim.spring.support.seed.SeedLock;
import com.cim.spring.support.seed.SeedLockProperties;
import com.cim.spring.support.seed.SeedOrchestrator;
import com.cim.spring.support.seed.SeedUnit;
import com.cim.spring.support.tenant.HeaderTenantResolver;
import com.cim.spring.support.tenant.TenantContext;
import com.cim.spring.support.tenant.TenantFilter;
import com.cim.spring.support.tenant.TenantProperties;
import com.cim.spring.support.tenant.TenantResolver;
import com.cim.spring.support.trace.TraceIdFilter;
import com.cim.spring.support.web.ApiContractVerifier;
import com.cim.spring.support.web.ApiResponseProperties;
import com.cim.spring.support.web.GlobalExceptionHandler;
import java.util.List;

import javax.sql.DataSource;

import org.springframework.beans.factory.ListableBeanFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * cim-spring-support 自动装配（见 design.md §5）。
 *
 * <p>提供统一响应/异常、链路、租户上下文的默认实现；均以
 * {@code @ConditionalOnMissingBean} 允许业务覆盖（可插拔，见 README §8）。</p>
 */
@AutoConfiguration(after = DataSourceAutoConfiguration.class)
@EnableConfigurationProperties({TenantProperties.class, ApiResponseProperties.class,
        SeedLockProperties.class})
public class SpringSupportAutoConfiguration {

    /**
     * 统一响应契约校验器：启动收尾时扫描所有 {@code @RestController} 的映射方法，
     * 返回类型必须是 {@code Result} 或标注 {@code @RawResponse}（见 {@code api-convention.md §6}）。
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnProperty(prefix = "cim.api.response", name = "verify", matchIfMissing = true)
    public ApiContractVerifier apiContractVerifier(ListableBeanFactory beanFactory,
                                                   ApiResponseProperties properties) {
        return new ApiContractVerifier(beanFactory, properties);
    }

    /**
     * 种子编排器：宿主存在 {@link SeedUnit} Bean 时装配为唯一种子 ApplicationRunner，
     * 拓扑排序驱动全部种子（见 {@code seed} 包 javadoc）；无种子的宿主不装配。
     *
     * <p>多实例互斥：宿主有 DataSource 且 {@code cim.seed.lock.enabled}（默认）时
     * 装配 DB 租约锁，编排先取锁再执行——同库多实例同时启动只跑一方。</p>
     */
    @Bean
    @ConditionalOnMissingBean
    @ConditionalOnBean(SeedUnit.class)
    public SeedOrchestrator seedOrchestrator(List<SeedUnit> units,
            ObjectProvider<SeedLock> lock, ObjectProvider<MetricsPort> metrics) {
        return new SeedOrchestrator(units, lock.getIfAvailable(),
                metrics.getIfAvailable(NoOpMetricsPort::new));
    }

    /** 种子互斥锁（DB 租约）：宿主有 DataSource 时装配；单实例部署可关（cim.seed.lock.enabled=false）。 */
    @Bean
    @ConditionalOnMissingBean(SeedLock.class)
    @ConditionalOnBean(DataSource.class)
    @ConditionalOnProperty(prefix = "cim.seed.lock", name = "enabled",
            havingValue = "true", matchIfMissing = true)
    public SeedLock seedLock(DataSource dataSource, SeedLockProperties properties) {
        return new DataSourceSeedLock(dataSource, properties.getTtl(), properties.getMaxWait());
    }

    /** 指标端口空实现；宿主装配 cim-obs-starter 时被 micrometer 实现覆盖。 */
    @Bean
    @ConditionalOnMissingBean(MetricsPort.class)
    public MetricsPort metricsPort() {
        return new NoOpMetricsPort();
    }

    /** 全局异常处理器（依赖 {@link MessageResolver}；错误指标经 {@link MetricsPort} 打点）。 */
    @Bean
    @ConditionalOnMissingBean
    public GlobalExceptionHandler globalExceptionHandler(MessageResolver messageResolver,
            MetricsPort metricsPort) {
        return new GlobalExceptionHandler(messageResolver, metricsPort);
    }

    /** 消息解析默认实现（被 {@code cim-i18n-starter} 的数据库实现覆盖）。 */
    @Bean
    @ConditionalOnMissingBean(MessageResolver.class)
    public MessageResolver messageResolver() {
        return new DefaultMessageResolver();
    }

    /** 租户端口：暴露 {@link TenantContext}（其内部为 ThreadLocal 静态上下文）。 */
    @Bean
    @ConditionalOnMissingBean(TenantPort.class)
    public TenantPort tenantPort() {
        return new TenantContext();
    }

    /** 当前操作人端口默认实现（匿名）；被 {@code cim-auth-starter} 覆盖。 */
    @Bean
    @ConditionalOnMissingBean(CurrentUserPort.class)
    public CurrentUserPort currentUserPort() {
        return new AnonymousCurrentUserPort();
    }

    /** 领域事件发布默认实现；被 {@code cim-mq-starter} 增强实现覆盖。 */
    @Bean
    @ConditionalOnMissingBean(EventPublisher.class)
    public EventPublisher eventPublisher(org.springframework.context.ApplicationEventPublisher publisher) {
        return new SpringEventPublisher(publisher);
    }

    /** 链路过滤器。 */
    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnMissingBean
    public TraceIdFilter traceIdFilter() {
        return new TraceIdFilter();
    }

    /** 默认租户解析策略（请求头）。 */
    @Bean
    @ConditionalOnMissingBean(TenantResolver.class)
    @ConditionalOnProperty(prefix = "cim.tenant", name = "enabled", havingValue = "true")
    public TenantResolver tenantResolver(TenantProperties properties) {
        return new HeaderTenantResolver(properties);
    }

    /** 租户过滤器（仅在启用多租户时装配）。 */
    @Bean
    @ConditionalOnWebApplication
    @ConditionalOnProperty(prefix = "cim.tenant", name = "enabled", havingValue = "true")
    public TenantFilter tenantFilter(TenantResolver tenantResolver) {
        return new TenantFilter(tenantResolver);
    }
}

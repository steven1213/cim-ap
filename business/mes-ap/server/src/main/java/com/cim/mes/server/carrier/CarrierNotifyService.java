package com.cim.mes.server.carrier;

import com.cim.notify.api.NotifyEvent;
import com.cim.notify.api.NotifyPublisher;
import com.cim.spring.support.tenant.TenantContext;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 载具阈值告警（接平台 cim-notify-starter 统一 SSE，载具管理设计 v2 §4）。
 *
 * <p><b>接收人口径</b>：按角色投递（TargetType.ROLE → MES_ADMIN），载具寿命阈值
 * 是厂级关注点而非单用户事务。starter 关闭（cim.notify.enabled=false，测试上下文
 * publisher 缺席）静默跳过；任何失败只告警不阻断主流程（阈值动作本身不受影响）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CarrierNotifyService {

    /** 宿主 ap app-code（与 NotifyProperties.appCode 同键；starter 关闭时兜底默认值）。 */
    @Value("${cim.notify.app-code:mes-ap}")
    private String appCode;

    /** MES 管理员角色码（MesConsoleCatalog.ROLE_ADMIN 同口径）。 */
    @Value("${cim.carrier.notify-role:MES_ADMIN}")
    private String adminRole;

    private final ObjectProvider<NotifyPublisher> publisherProvider;
    private final ObjectMapper objectMapper;

    /** 阈值告警：绑定被拒 / 清洗后达上限 HOLD。 */
    public void thresholdAlert(String carrierNo, String lotNo, String reason) {
        NotifyPublisher publisher = publisherProvider.getIfAvailable();
        if (publisher == null) {
            return;
        }
        try {
            publisher.publish(new NotifyEvent(TenantContext.get(), NotifyEvent.TargetType.ROLE,
                    List.of(adminRole), appCode, "carrier.threshold",
                    objectMapper.writeValueAsString(Map.of(
                            "carrierNo", carrierNo,
                            "lotNo", lotNo == null ? "" : lotNo,
                            "reason", reason))));
        } catch (Exception ex) {
            log.warn("carrier notify failed: carrierNo={}", carrierNo, ex);
        }
    }
}

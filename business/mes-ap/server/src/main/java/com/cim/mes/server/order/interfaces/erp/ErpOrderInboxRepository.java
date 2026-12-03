package com.cim.mes.server.order.interfaces.erp;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/** 待办箱仓储。 */
public interface ErpOrderInboxRepository extends JpaRepository<ErpOrderInbox, String> {

    Optional<ErpOrderInbox> findByCaseNoAndDeletedFalse(String caseNo);

    Optional<ErpOrderInbox> findBySourceSystemAndExternalOrderNoAndExternalLineNoAndExternalVersionAndDeletedFalse(
            String sourceSystem, String externalOrderNo, String externalLineNo, Long externalVersion);

    List<ErpOrderInbox> findByDeletedFalseOrderByCreateTimeDesc();
}

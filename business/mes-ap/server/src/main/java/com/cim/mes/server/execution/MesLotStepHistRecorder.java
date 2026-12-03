package com.cim.mes.server.execution;

import java.time.LocalDateTime;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.Lot;

import org.springframework.stereotype.Component;

import lombok.RequiredArgsConstructor;

/**
 * Move 事务链履历写入口——单点实现「只追加、不更新、不删除」
 * （照 MesCarrierEventRecorder / LotEventRecorder 模式，路线执行设计 §2.1）。
 *
 * <p>履历五要素（步骤/设备腔体/Recipe/操作员/良废数量）在写入口一次性收齐，
 * 缺失即追溯不完整——调用方按事务语义填充，不做事后补录。</p>
 */
@Component
@RequiredArgsConstructor
public class MesLotStepHistRecorder {

    private final MesLotStepHistRepository repository;
    private final IdGenerator idGenerator;

    /** 追加一条 Move 事务履历。 */
    public void append(Lot lot, MesFlowStep step, StepEventType type, String userId,
                       String eqpId, String chamberId, String recipeId, String recipeVersion,
                       String paramJson, java.math.BigDecimal qtyGood,
                       java.math.BigDecimal qtyScrap, String scrapReason) {
        MesLotStepHist row = new MesLotStepHist();
        row.setId(idGenerator.nextId());
        row.setLotId(lot.getId());
        row.setLotNo(lot.getLotNo());
        if (step != null) {
            row.setStepNo(step.getStepNo());
            row.setOperationCode(step.getOperationCode());
            row.setStepName(step.getStepName());
        }
        row.setEventType(type);
        row.setEqpId(eqpId);
        row.setChamberId(chamberId);
        row.setRecipeId(recipeId);
        row.setRecipeVersion(recipeVersion);
        row.setUserId(userId);
        row.setParamJson(paramJson);
        row.setQtyGood(qtyGood);
        row.setQtyScrap(qtyScrap);
        row.setScrapReason(scrapReason);
        row.setOccurredAt(LocalDateTime.now());
        repository.save(row);
    }

    /** 正序履历（执行顺序）。 */
    public java.util.List<MesLotStepHist> events(String lotNo) {
        return repository.findByLotNoAndDeletedFalseOrderByOccurredAtAscIdAsc(lotNo);
    }

    /** 倒序履历（时间线展示）。 */
    public java.util.List<MesLotStepHist> eventsDesc(String lotNo) {
        return repository.findByLotNoAndDeletedFalseOrderByOccurredAtDescIdDesc(lotNo);
    }
}

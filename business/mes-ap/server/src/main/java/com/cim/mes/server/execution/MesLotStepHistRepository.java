package com.cim.mes.server.execution;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

/** Move 事务链履历仓储（append-only，读侧查询）。 */
public interface MesLotStepHistRepository extends JpaRepository<MesLotStepHist, String> {

    /** 履历时间线（正序=执行顺序；时间线展示可倒排）。 */
    List<MesLotStepHist> findByLotNoAndDeletedFalseOrderByOccurredAtAscIdAsc(String lotNo);

    List<MesLotStepHist> findByLotNoAndDeletedFalseOrderByOccurredAtDescIdDesc(String lotNo);

    /** 本步是否已有 TRACK_OUT（防跳报守门）。 */
    boolean existsByLotNoAndOperationCodeAndEventTypeAndDeletedFalse(
            String lotNo, String operationCode, StepEventType eventType);
}

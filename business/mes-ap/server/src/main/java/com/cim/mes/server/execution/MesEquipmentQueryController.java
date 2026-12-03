package com.cim.mes.server.execution;

import java.util.List;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.cim.spring.support.web.Result;

import lombok.RequiredArgsConstructor;

/**
 * 设备投影查询（设备执行域设计 §2.3）——设备执行页与 TrackIn 下拉的数据源，只读本库投影。
 */
@RestController
@RequestMapping("/api/v1/mes/execution")
@RequiredArgsConstructor
public class MesEquipmentQueryController {

    private final MesEquipmentRepository equipmentRepository;
    private final MesEquipmentStateHistRepository histRepository;

    /** 设备投影列表（含当前执行态；按编码升序）。 */
    @GetMapping("/equipments")
    public Result<List<EquipmentView>> equipments() {
        return Result.ok(equipmentRepository.findByDeletedFalseOrderByEquipmentCodeAsc()
                .stream().map(EquipmentView::toView).toList());
    }

    /** 设备状态履历（append-only，时间升序）。 */
    @GetMapping("/equipments/{code}/hist")
    public Result<List<HistView>> hist(@PathVariable String code) {
        return Result.ok(histRepository
                .findByEquipmentCodeAndDeletedFalseOrderByOccurredAtAscIdAsc(code)
                .stream().map(h -> new HistView(
                        h.getEquipmentCode(), h.getFromState(), h.getToState(),
                        h.getReasonCode(), h.getRemark(), h.getSource(), h.getOccurredAt()))
                .toList());
    }

    /** 设备视图（TrackIn 下拉与列表共用）。 */
    public record EquipmentView(String equipmentCode, String equipmentName, String classCode,
                                String waferSizes, Integer batchMin, Integer batchMax,
                                String stateCode, String state, Long mdsVersion) {

        static EquipmentView toView(MesEquipment e) {
            return new EquipmentView(e.getEquipmentCode(), e.getEquipmentName(), e.getClassCode(),
                    e.getWaferSizes(), e.getBatchMin(), e.getBatchMax(),
                    e.getStateCode(), null, e.getMdsVersion());
        }
    }

    /** 履历视图。 */
    public record HistView(String equipmentCode, String fromState, String toState,
                           String reasonCode, String remark, String source,
                           java.time.LocalDateTime occurredAt) {
    }
}

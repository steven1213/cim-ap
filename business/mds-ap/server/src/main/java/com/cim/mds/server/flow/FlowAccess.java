package com.cim.mds.server.flow;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 流程域跨域查询门面——其它业务域（edc/consumable）依赖流程数据的唯一入口
 * （R2 边收敛，见 docs/business/mds-ap/server/arch-review-2026-11-30.md）。
 *
 * <p>规则：跨域<b>禁止</b>直接 import {@code CimFlow} 等实体/仓储
 * （{@code MdsPackageBoundaryTest} 棘轮守门）；统一经本门面查询，
 * 跨域只见标量与 {@link FlowBrief} / {@link OperationBrief} / {@link ParamDefBrief} 摘要投影。
 * 参数定义值类型契约常量（VT_*）宿主 {@link ParamDefAdminService}。</p>
 */
@Service
@RequiredArgsConstructor
public class FlowAccess {

    private final CimFlowRepository flowRepository;
    private final CimOperationRepository operationRepository;
    private final CimParamDefRepository paramDefRepository;
    private final CimEquipAssignRepository assignRepository;

    /** 流程摘要——跨域可见的最小流程投影。 */
    public record FlowBrief(String id, String flowCode) {
    }

    /** 工序摘要——跨域可见的最小工序投影（版本号供 BOM 锚定）。 */
    public record OperationBrief(String id, String opCode, Integer versionNo) {
    }

    /** 参数定义摘要——跨域可见的最小参数投影。 */
    public record ParamDefBrief(String id, String attrKey, String attrName,
                                String valueType, String unit, boolean enabled) {
    }

    // ------------------------------------------------------------------ 流程

    /** 按 id 判流程存在（未删）。 */
    @Transactional(readOnly = true)
    public boolean flowIdExists(String flowId) {
        return flowRepository.findById(flowId)
                .filter(f -> !Boolean.TRUE.equals(f.getDeleted()))
                .isPresent();
    }

    /** 按 id 取流程摘要（不判删——视图投影容错口径）。 */
    @Transactional(readOnly = true)
    public Optional<FlowBrief> flowById(String flowId) {
        return flowRepository.findById(flowId).map(f -> new FlowBrief(f.getId(), f.getFlowCode()));
    }

    /** 流程族+版本存在（EDC 方案绑定守门口径）。 */
    @Transactional(readOnly = true)
    public boolean flowFamilyVersionExists(String familyCode, Integer versionNo) {
        return flowRepository.findByFamilyCodeAndVersionNoAndDeletedFalse(familyCode, versionNo)
                .isPresent();
    }

    // ------------------------------------------------------------------ 工序

    /** 按 id 取工序摘要（未删）。 */
    @Transactional(readOnly = true)
    public Optional<OperationBrief> operationById(String operationId) {
        return operationRepository.findById(operationId)
                .filter(o -> !Boolean.TRUE.equals(o.getDeleted()))
                .map(o -> new OperationBrief(o.getId(), o.getOpCode(), o.getVersionNo()));
    }

    /** 工序码存在（EDC 方案绑定守门口径）。 */
    @Transactional(readOnly = true)
    public boolean operationCodeExists(String opCode) {
        return operationRepository.findByOpCodeAndDeletedFalse(opCode).isPresent();
    }

    // ------------------------------------------------------------------ 指派引用

    /** 该设备码是否被 EQUIP 型指派行引用（设备删除守门）。 */
    @Transactional(readOnly = true)
    public boolean equipmentCodeAssigned(String equipmentCode) {
        return assignRepository.existsByAssignTypeAndAssignRefAndDeletedFalse(
                CimEquipAssign.TYPE_EQUIP, equipmentCode);
    }

    // ------------------------------------------------------------------ 参数定义

    /** 按 attr_key 取参数定义摘要（未删；含启用态——消费方自行判 enabled 口径）。 */
    @Transactional(readOnly = true)
    public Optional<ParamDefBrief> paramDefByAttrKey(String attrKey) {
        return paramDefRepository.findByAttrKeyAndDeletedFalse(attrKey)
                .map(d -> new ParamDefBrief(d.getId(), d.getAttrKey(), d.getAttrName(),
                        d.getValueType(), d.getUnit(), Boolean.TRUE.equals(d.getEnabled())));
    }

    /** 参数定义存在且启用（BOM/数采参数引用守门口径）。 */
    @Transactional(readOnly = true)
    public boolean enabledParamExists(String attrKey) {
        return paramDefByAttrKey(attrKey).filter(ParamDefBrief::enabled).isPresent();
    }
}

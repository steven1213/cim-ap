package com.cim.mds.server.equipment;

import java.util.Optional;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;

/**
 * 设备域跨域查询门面——其它业务域（flow/edc/consumable/wiprule/carrier/reticle）
 * 依赖设备数据的唯一入口（R2 边收敛，见 docs/business/mds-ap/server/arch-review-2026-11-30.md）。
 *
 * <p>规则：跨域<b>禁止</b>直接 import {@code CimEquipment} 等实体/仓储
 * （{@code MdsPackageBoundaryTest} 棘轮守门）；统一经本门面按 code/id 查询，
 * 跨域只见标量与 {@link EquipmentBrief} 摘要，设备实体签名变更不再跨域雪崩。</p>
 */
@Service
@RequiredArgsConstructor
public class EquipmentAccess {

    private final CimEquipmentRepository equipmentRepository;
    private final CimEquipmentClassRepository equipmentClassRepository;
    private final CimCapabilityRepository capabilityRepository;
    private final CimToolGroupRepository toolGroupRepository;
    private final CimToolGroupMemberRepository toolGroupMemberRepository;

    /** 设备摘要——跨域可见的最小设备投影。 */
    public record EquipmentBrief(String id, String equipmentCode, String classCode, boolean enabled) {
    }

    // ------------------------------------------------------------------ 设备（按 code）

    /** 按 code 取未删设备摘要（不存在/已删返回空）。 */
    @Transactional(readOnly = true)
    public Optional<EquipmentBrief> byCode(String equipmentCode) {
        return equipmentRepository.findByEquipmentCodeAndDeletedFalse(equipmentCode)
                .map(EquipmentAccess::brief);
    }

    /** 设备存在且启用（指派/解算的「可指派」口径）。 */
    @Transactional(readOnly = true)
    public boolean enabledEquipmentExists(String equipmentCode) {
        return byCode(equipmentCode).filter(EquipmentBrief::enabled).isPresent();
    }

    // ------------------------------------------------------------------ 设备（按 id）

    /** 按 id 判存在（未删）——carrier/reticle/consumable/wiprule 归属校验口径。 */
    @Transactional(readOnly = true)
    public boolean equipmentIdExists(String equipmentId) {
        return equipmentRepository.findById(equipmentId)
                .filter(e -> !Boolean.TRUE.equals(e.getDeleted()))
                .isPresent();
    }

    /** 按 id 取设备码（视图投影 homeEquipmentId → equipmentCode；不存在/已删返回空）。 */
    @Transactional(readOnly = true)
    public Optional<String> equipmentCodeById(String equipmentId) {
        return equipmentRepository.findById(equipmentId)
                .filter(e -> !Boolean.TRUE.equals(e.getDeleted()))
                .map(CimEquipment::getEquipmentCode);
    }

    // ------------------------------------------------------------------ 机型 / 能力 / 工具组

    /** 设备分类存在（assign CLASS 引用与节点资格门 equip_type 校验）。 */
    @Transactional(readOnly = true)
    public boolean equipmentClassExists(String classCode) {
        return equipmentClassRepository.findByClassCodeAndDeletedFalse(classCode).isPresent();
    }

    /** 能力码存在（节点 capability 门）。 */
    @Transactional(readOnly = true)
    public boolean capabilityExists(String capabilityCode) {
        return capabilityRepository.findByCapabilityCodeAndDeletedFalse(capabilityCode).isPresent();
    }

    /** 工具组存在且启用（assign GROUP 引用口径）。 */
    @Transactional(readOnly = true)
    public boolean enabledToolGroupExists(String groupCode) {
        return toolGroupRepository.findByGroupCodeAndDeletedFalse(groupCode)
                .filter(g -> Boolean.TRUE.equals(g.getEnabled()))
                .isPresent();
    }

    /** 按 id 判工具组存在（未删；Q-time 设备组变体按 id 引用）。 */
    @Transactional(readOnly = true)
    public boolean toolGroupIdExists(String toolGroupId) {
        return toolGroupRepository.findById(toolGroupId)
                .filter(g -> !Boolean.TRUE.equals(g.getDeleted()))
                .isPresent();
    }

    /** 工具组是否包含指定设备（解算 GROUP 覆盖判定；组不存在返回 false）。 */
    @Transactional(readOnly = true)
    public boolean toolGroupHasMember(String groupCode, String equipmentId) {
        return toolGroupRepository.findByGroupCodeAndDeletedFalse(groupCode)
                .map(g -> toolGroupMemberRepository.findByGroupIdAndDeletedFalse(g.getId()).stream()
                        .anyMatch(m -> m.getEquipmentId().equals(equipmentId)))
                .orElse(false);
    }

    private static EquipmentBrief brief(CimEquipment e) {
        return new EquipmentBrief(e.getId(), e.getEquipmentCode(), e.getClassCode(),
                Boolean.TRUE.equals(e.getEnabled()));
    }
}

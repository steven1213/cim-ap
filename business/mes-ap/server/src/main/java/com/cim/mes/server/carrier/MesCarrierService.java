package com.cim.mes.server.carrier;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.cim.core.port.IdGenerator;
import com.cim.mes.server.order.domain.Lot;
import com.cim.mes.server.order.domain.LotRepository;
import com.cim.mes.server.order.domain.LotStatus;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 载具实例领域服务——批量创建 / 绑定 / 解绑 / 清洗闭环 / 停用恢复 / 报废 + 阈值守门
 * （载具管理设计 v2 §4-§6）。
 *
 * <p><b>写锁纪律</b>：一切会改计数账的入口（bind/unbind/clean/hold/release/scrap）
 * 一律经 {@code findForUpdateByCarrierNo}（PESSIMISTIC_WRITE）读实例——双事务并发
 * 绑定同一载具，一成功一拒绝。阈值检查在写锁事务内即时生效，无需定时器
 * （计数只在绑定/解绑/清洗变化）。</p>
 *
 * <p><b>阈值语义（双重触发取先到）</b>：绑定入口查本周期 use_count/usage_minutes
 * 达上限 → 拒绝绑定 + 置 DIRTY + THRESHOLD_ALERT；清洗完成查累计 clean_count
 * 达清洗上限 → 本次清洗后置 HOLD（非 AVAILABLE）+ 告警，人工评估处置。
 * 阈值实时读投影（无快照列），MDS 调整后立即生效。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class MesCarrierService {

    /** 单次批量创建上限（设计 §5）。 */
    public static final int BATCH_MAX = 500;
    /** 默认实例号前缀。 */
    public static final String DEFAULT_PREFIX = "CAR-";

    private final MesCarrierRepository carrierRepository;
    private final MesCarrierSpecRepository specRepository;
    private final MesCarrierEventRecorder eventRecorder;
    private final CarrierNotifyService notifyService;
    private final LotRepository lotRepository;
    private final ObjectMapper objectMapper;
    private final IdGenerator idGenerator;

    // ------------------------------------------------------------------ 视图 / 请求

    /** 实例视图（规格属性实时并自投影，供列表/详情一次取全）。 */
    public record CarrierView(String id, String carrierNo, String specCode, String specName,
                              String carrierType, String waferSize, Integer capacity,
                              String status, Integer cleanCount, Integer useCount,
                              Integer usageMinutes, String currentLotNo,
                              String holdReason, String scrappedReason,
                              LocalDateTime lastCleanedAt, LocalDateTime firstUseAt) {
    }

    public record BatchCreateReq(String specCode, Integer quantity, String prefix) {
    }

    public record BindReq(String lotNo) {
    }

    /**
     * 绑定结果：阈值命中时<b>不抛异常</b>——置脏/告警必须随事务落库，抛 BizException
     * 会把 DIRTY 与告警履历一起回滚（同一事务硬约束）；rejectedReason 非空 = 绑定被拒。
     */
    public record BindResult(CarrierView view, String rejectedReason) {
    }

    public record ReasonReq(String reason) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<CarrierView> list(String specCode, String status, String keyword) {
        List<MesCarrier> rows = carrierRepository.search(
                blankToNull(specCode), blankToNull(status), blankToNull(keyword));
        Map<String, MesCarrierSpec> specs = specRepository.findAll().stream()
                .filter(s -> !Boolean.TRUE.equals(s.getDeleted()))
                .collect(Collectors.toMap(MesCarrierSpec::getSpecCode, Function.identity(), (a, b) -> a));
        return rows.stream().map(c -> toView(c, specs.get(c.getSpecCode()))).toList();
    }

    @Transactional(readOnly = true)
    public CarrierView detail(String carrierNo) {
        MesCarrier carrier = requireCarrier(carrierNo);
        MesCarrierSpec spec = specRepository.findBySpecCodeAndDeletedFalse(carrier.getSpecCode()).orElse(null);
        return toView(carrier, spec);
    }

    @Transactional(readOnly = true)
    public List<MesCarrierEvent> events(String carrierNo) {
        MesCarrier carrier = requireCarrier(carrierNo);
        return eventRecorder.events(carrier.getCarrierNo());
    }

    // ------------------------------------------------------------------ 批量创建（设计 §5）

    @Transactional
    public List<CarrierView> batchCreate(BatchCreateReq req) {
        String specCode = req.specCode() == null ? "" : req.specCode().trim();
        int qty = req.quantity() == null ? 0 : req.quantity();
        if (qty <= 0) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.carrier.batchInvalid");
        }
        if (qty > BATCH_MAX) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.carrier.batchTooMany", BATCH_MAX);
        }
        MesCarrierSpec spec = specRepository.findBySpecCodeAndDeletedFalse(specCode)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.specNotFound", specCode));
        if (!MesCarrierSpecProjectionService.STATE_ACTIVE.equals(spec.getState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.specDisabled", specCode);
        }
        String prefix = (req.prefix() == null || req.prefix().isBlank())
                ? DEFAULT_PREFIX : req.prefix().trim();
        if (!prefix.matches("[A-Za-z0-9-]{1,16}")) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.carrier.prefixInvalid", prefix);
        }

        // 流水锚点：该规格现有最大实例号 +1 顺序生成（5 位定宽，字符串 max 即数值 max）
        String max = carrierRepository.findMaxCarrierNo(prefix, specCode);
        long seq = 1;
        if (max != null && max.lastIndexOf('-') >= 0) {
            try {
                seq = Long.parseLong(max.substring(max.lastIndexOf('-') + 1)) + 1;
            } catch (NumberFormatException ignored) {
                seq = 1; // 脏数据兜底：从 1 起步由 UK 撞码守门
            }
        }

        LocalDateTime now = LocalDateTime.now();
        List<MesCarrier> created = new ArrayList<>(qty);
        for (int i = 0; i < qty; i++) {
            String carrierNo = "%s%s-%05d".formatted(prefix, specCode, seq + i);
            if (carrierRepository.existsByCarrierNoAndDeletedFalse(carrierNo)) {
                throw BizException.of(BizCode.DATA_DUPLICATE, "mes.biz.carrier.noDuplicate", carrierNo);
            }
            MesCarrier carrier = new MesCarrier();
            carrier.setId(idGenerator.nextId());
            carrier.setCarrierNo(carrierNo);
            carrier.setSpecCode(specCode);
            carrier.setStatus(CarrierStatus.AVAILABLE);
            carrier.setCleanCount(0);
            carrier.setUseCount(0);
            carrier.setUsageMinutes(0);
            carrierRepository.save(carrier);
            eventRecorder.append(carrierNo, CarrierEventType.CREATE, null, CarrierStatus.AVAILABLE,
                    null, json(Map.of("specCode", specCode)));
            created.add(carrier);
        }
        log.info("[mes-carrier] 批量创建: spec={} qty={} prefix={}", specCode, qty, prefix);
        return created.stream().map(c -> toView(c, spec)).toList();
    }

    // ------------------------------------------------------------------ 绑定 / 解绑（设计 §6）

    @Transactional
    public BindResult bind(String carrierNo, BindReq req) {
        String lotNo = req.lotNo() == null ? "" : req.lotNo().trim();
        // 全局锁序 Lot → Carrier（与执行域 Lot→Equipment 同构）：先锁批次账，
        // 并发双绑同一批次在这里串行化——后到者必然看到 carrierId 已被占用；
        // 载具侧计数账随后在同一事务内加锁，无反向环。
        Lot lot = lotRepository.findForUpdateByLotNo(lotNo)
                .filter(l -> l.getStatus() != LotStatus.CANCELLED)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.lotNotFound", lotNo));
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() != CarrierStatus.AVAILABLE) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.bindNotAllowed", carrierNo);
        }
        MesCarrierSpec spec = specRepository.findBySpecCodeAndDeletedFalse(carrier.getSpecCode())
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.specNotFound", carrier.getSpecCode()));
        if (!MesCarrierSpecProjectionService.STATE_ACTIVE.equals(spec.getState())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.specDisabled", spec.getSpecCode());
        }
        if (lot.getCarrierId() != null && !lot.getCarrierId().isBlank()
                && !lot.getCarrierId().equals(carrierNo)) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.lotBound",
                    lotNo, lot.getCarrierId());
        }
        if (spec.getCapacity() != null && lot.getQty() != null
                && lot.getQty().compareTo(java.math.BigDecimal.valueOf(spec.getCapacity())) > 0) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.qtyExceeded",
                    lotNo, spec.getCapacity());
        }

        // 阈值守门（绑定入口，双重触发取先到）：达上限 → 拒绝绑定 + 置脏 + 告警。
        // ⚠️ 不抛异常：置 DIRTY / THRESHOLD_ALERT / 告警必须随本事务提交（见 BindResult）。
        String threshold = thresholdHit(carrier, spec);
        if (threshold != null) {
            CarrierStatus before = carrier.getStatus();
            carrier.setStatus(CarrierStatus.DIRTY);
            carrierRepository.save(carrier);
            eventRecorder.append(carrierNo, CarrierEventType.THRESHOLD_ALERT, before, CarrierStatus.DIRTY,
                    lotNo, json(Map.of("reason", threshold,
                            "useCount", carrier.getUseCount(), "usageMinutes", carrier.getUsageMinutes())));
            notifyService.thresholdAlert(carrierNo, lotNo, threshold);
            log.info("[mes-carrier] 绑定被拒（阈值命中）: carrier={} lot={} reason={}", carrierNo, lotNo, threshold);
            return new BindResult(toView(carrier, spec), threshold);
        }

        // 绑定：双侧同事务互指（mes_carrier.current_lot_no ↔ mes_lot.carrier_id）
        CarrierStatus before = carrier.getStatus();
        LocalDateTime now = LocalDateTime.now();
        carrier.setCurrentLotNo(lotNo);
        carrier.setBoundAt(now);
        carrier.setStatus(CarrierStatus.IN_USE);
        carrier.setUseCount(carrier.getUseCount() + 1);
        if (carrier.getFirstUseAt() == null) {
            carrier.setFirstUseAt(now);
        }
        carrierRepository.save(carrier);
        lot.setCarrierId(carrierNo);
        lotRepository.save(lot);
        eventRecorder.append(carrierNo, CarrierEventType.BIND, before, CarrierStatus.IN_USE,
                lotNo, json(Map.of("useCount", carrier.getUseCount())));
        return new BindResult(toView(carrier, spec), null);
    }

    @Transactional
    public CarrierView unbind(String carrierNo) {
        // 预读定位批次号（不加锁），随后按 Lot→Carrier 全局锁序加锁——
        // 与批次终态自动解绑（unbindForLot，Lot→Carrier）成对互斥，无交叉死锁。
        MesCarrier peek = carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (peek.getStatus() != CarrierStatus.IN_USE || peek.getCurrentLotNo() == null) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.unbindNotAllowed", carrierNo);
        }
        String lotNo = peek.getCurrentLotNo();
        Lot lot = lotRepository.findForUpdateByLotNo(lotNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.lotNotFound", lotNo));
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        // 预读与加锁之间被并发改动（如自动解绑已跑过）：按最新账面重新守门
        if (carrier.getStatus() != CarrierStatus.IN_USE || !lotNo.equals(carrier.getCurrentLotNo())) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.unbindNotAllowed", carrierNo);
        }
        unbindLocked(carrier, lot);
        return toView(carrier, specRepository.findBySpecCodeAndDeletedFalse(carrier.getSpecCode()).orElse(null));
    }

    /**
     * 批次终态自动解绑（A3 收口联动）：批次完工/作废时由订单域同事务调用，载具回 DIRTY
     * 进入清洗闭环，不再依赖人工解绑。调用方已持批次写锁，此处重入无害。
     * 载具投影缺失或双侧账不一致时只清批次侧孤儿引用——终态流转不被载具脏账阻塞。
     */
    @Transactional
    public void unbindForLot(String lotNo) {
        Lot lot = lotRepository.findForUpdateByLotNo(lotNo).orElse(null);
        if (lot == null || lot.getCarrierId() == null || lot.getCarrierId().isBlank()) {
            return;
        }
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(lot.getCarrierId()).orElse(null);
        if (carrier == null || carrier.getStatus() != CarrierStatus.IN_USE
                || !lotNo.equals(carrier.getCurrentLotNo())) {
            String orphan = lot.getCarrierId();
            lot.setCarrierId(null);
            lotRepository.save(lot);
            log.warn("[mes-carrier] 自动解绑：载具账不一致，仅清批次孤儿引用 lot={} carrierId={}", lotNo, orphan);
            return;
        }
        unbindLocked(carrier, lot);
    }

    /** 解绑核心（Lot/Carrier 双写锁已在手）：用过必脏 + 使用时长按绑定差值累计 + 双侧解指。 */
    private void unbindLocked(MesCarrier carrier, Lot lot) {
        String lotNo = lot.getLotNo();
        CarrierStatus before = carrier.getStatus();
        if (carrier.getBoundAt() != null) {
            long minutes = Math.max(0, Duration.between(carrier.getBoundAt(), LocalDateTime.now()).toMinutes());
            carrier.setUsageMinutes(carrier.getUsageMinutes() + (int) minutes);
        }
        carrier.setCurrentLotNo(null);
        carrier.setBoundAt(null);
        carrier.setStatus(CarrierStatus.DIRTY);
        carrierRepository.save(carrier);
        lot.setCarrierId(null);
        lotRepository.save(lot);
        eventRecorder.append(carrier.getCarrierNo(), CarrierEventType.UNBIND, before, CarrierStatus.DIRTY,
                lotNo, null);
    }

    // ------------------------------------------------------------------ 清洗闭环（设计 §4）

    @Transactional
    public CarrierView cleanStart(String carrierNo) {
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() != CarrierStatus.DIRTY) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.cleanNotAllowed", carrierNo);
        }
        CarrierStatus before = carrier.getStatus();
        carrier.setStatus(CarrierStatus.IN_CLEANING);
        carrierRepository.save(carrier);
        eventRecorder.append(carrierNo, CarrierEventType.CLEAN_START, before, CarrierStatus.IN_CLEANING,
                null, null);
        return toView(carrier, null);
    }

    @Transactional
    public CarrierView cleanDone(String carrierNo) {
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() != CarrierStatus.IN_CLEANING) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.cleanNotAllowed", carrierNo);
        }
        MesCarrierSpec spec = specRepository.findBySpecCodeAndDeletedFalse(carrier.getSpecCode()).orElse(null);
        CarrierStatus before = carrier.getStatus();
        carrier.setCleanCount(carrier.getCleanCount() + 1);
        carrier.setUseCount(0);
        carrier.setUsageMinutes(0);
        carrier.setLastCleanedAt(LocalDateTime.now());

        // 达清洗上限（寿命轴）：本次清洗后置 HOLD（非 AVAILABLE）+ 告警，人工评估处置
        if (spec != null && spec.getCleanLimit() != null && carrier.getCleanCount() >= spec.getCleanLimit()) {
            carrier.setStatus(CarrierStatus.HOLD);
            carrier.setHoldReason("清洗上限（" + carrier.getCleanCount() + " 次）");
            carrierRepository.save(carrier);
            eventRecorder.append(carrierNo, CarrierEventType.THRESHOLD_ALERT, before, CarrierStatus.HOLD,
                    null, json(Map.of("reason", "清洗上限", "cleanCount", carrier.getCleanCount(),
                            "cleanLimit", spec.getCleanLimit())));
            eventRecorder.append(carrierNo, CarrierEventType.CLEAN_DONE, before, CarrierStatus.HOLD,
                    null, json(Map.of("cleanCount", carrier.getCleanCount(), "held", true)));
            notifyService.thresholdAlert(carrierNo, null, "清洗上限");
            return toView(carrier, spec);
        }

        carrier.setStatus(CarrierStatus.AVAILABLE);
        carrierRepository.save(carrier);
        eventRecorder.append(carrierNo, CarrierEventType.CLEAN_DONE, before, CarrierStatus.AVAILABLE,
                null, json(Map.of("cleanCount", carrier.getCleanCount())));
        return toView(carrier, spec);
    }

    // ------------------------------------------------------------------ 停用 / 恢复 / 报废

    /** 人工停用：AVAILABLE/DIRTY 可停（使用中请先解绑；清洗中/终态不允许）。 */
    @Transactional
    public CarrierView hold(String carrierNo, ReasonReq req) {
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() != CarrierStatus.AVAILABLE && carrier.getStatus() != CarrierStatus.DIRTY) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.holdNotAllowed", carrierNo);
        }
        CarrierStatus before = carrier.getStatus();
        carrier.setStatus(CarrierStatus.HOLD);
        carrier.setHoldReason(req == null ? null : trimToNull(req.reason()));
        carrierRepository.save(carrier);
        eventRecorder.append(carrierNo, CarrierEventType.HOLD, before, CarrierStatus.HOLD,
                null, json(Map.of("reason", carrier.getHoldReason() == null ? "" : carrier.getHoldReason())));
        return toView(carrier, null);
    }

    /** 人工恢复：HOLD → AVAILABLE（需载具管理权限，Controller 层守门）。 */
    @Transactional
    public CarrierView release(String carrierNo) {
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() != CarrierStatus.HOLD) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.releaseNotAllowed", carrierNo);
        }
        CarrierStatus before = carrier.getStatus();
        carrier.setStatus(CarrierStatus.AVAILABLE);
        carrier.setHoldReason(null);
        carrierRepository.save(carrier);
        eventRecorder.append(carrierNo, CarrierEventType.RELEASE, before, CarrierStatus.AVAILABLE,
                null, null);
        return toView(carrier, null);
    }

    /** 报废（终态）：使用中先解绑；原因必填；履历保留。 */
    @Transactional
    public CarrierView scrap(String carrierNo, ReasonReq req) {
        String reason = req == null ? null : trimToNull(req.reason());
        if (reason == null) {
            throw BizException.of(BizCode.PARAM_INVALID, "mes.biz.carrier.scrapReasonRequired");
        }
        MesCarrier carrier = carrierRepository.findForUpdateByCarrierNo(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
        if (carrier.getStatus() == CarrierStatus.SCRAPPED) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.alreadyScrapped", carrierNo);
        }
        if (carrier.getStatus() == CarrierStatus.IN_USE) {
            throw BizException.of(BizCode.OPERATION_NOT_ALLOWED, "mes.biz.carrier.scrapNotAllowed", carrierNo);
        }
        CarrierStatus before = carrier.getStatus();
        carrier.setStatus(CarrierStatus.SCRAPPED);
        carrier.setScrappedReason(reason);
        carrier.setHoldReason(null);
        carrierRepository.save(carrier);
        eventRecorder.append(carrierNo, CarrierEventType.SCRAP, before, CarrierStatus.SCRAPPED,
                null, json(Map.of("reason", reason)));
        return toView(carrier, null);
    }

    // ------------------------------------------------------------------ 内部

    /**
     * 阈值命中判定（本周期轴，绑定入口）：use_count 达次数上限 / usage_minutes 达时长上限，
     * 双重触发取先到；两者都为 null = 不按阈值触发。返回命中原因，未命中返回 null。
     */
    private static String thresholdHit(MesCarrier carrier, MesCarrierSpec spec) {
        if (spec.getUseCountLimit() != null && carrier.getUseCount() >= spec.getUseCountLimit()) {
            return "绑定次数上限";
        }
        if (spec.getUsageTimeLimitMinutes() != null
                && carrier.getUsageMinutes() >= spec.getUsageTimeLimitMinutes()) {
            return "使用时长上限";
        }
        return null;
    }

    private MesCarrier requireCarrier(String carrierNo) {
        return carrierRepository.findByCarrierNoAndDeletedFalse(carrierNo)
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mes.biz.carrier.notFound", carrierNo));
    }

    private CarrierView toView(MesCarrier c, MesCarrierSpec spec) {
        return new CarrierView(c.getId(), c.getCarrierNo(), c.getSpecCode(),
                spec == null ? null : spec.getSpecName(),
                spec == null ? null : spec.getCarrierType(),
                spec == null ? null : spec.getWaferSize(),
                spec == null ? null : spec.getCapacity(),
                c.getStatus() == null ? null : c.getStatus().name(),
                c.getCleanCount(), c.getUseCount(), c.getUsageMinutes(),
                c.getCurrentLotNo(), c.getHoldReason(), c.getScrappedReason(),
                c.getLastCleanedAt(), c.getFirstUseAt());
    }

    private String json(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            return null; // 履历 detail 序列化失败不阻断主流程
        }
    }

    private static String blankToNull(String v) {
        return v == null || v.isBlank() ? null : v;
    }

    private static String trimToNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}

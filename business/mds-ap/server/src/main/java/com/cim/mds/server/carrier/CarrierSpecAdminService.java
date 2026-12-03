package com.cim.mds.server.carrier;

import java.util.List;

import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;
import com.cim.system.dict.SysDictService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import com.cim.mds.server.editlock.EditLockDefData;
import com.cim.mds.server.editlock.EditLockSupport;
import com.cim.mds.server.support.Guards;

/**
 * 载具规格（Carrier Spec）管理——规格层主数据 CRUD（V45 域重写）。
 *
 * <p>spec_code 全局唯一、建后不可改（参与 MES 载具号生成）；carrier_type/wafer_size
 * 挂业务字典（mds.carrier_type / mds.wafer_size，非空才校验，测试零字典依赖）；
 * 三大寿命阈值可空 = 不按该项触发。create/update/启停/删除同事务发布
 * {@code mds.carrier.spec.changed}（MQ 未装配 no-op）。无下游表引用（MES 投影
 * 按 spec_code 字符串取用），删除不做反向引用守门。</p>
 */
@Service
@RequiredArgsConstructor
public class CarrierSpecAdminService {

    /** 载具类型字典。 */
    public static final String DICT_CARRIER_TYPE = "mds.carrier_type";
    /** 晶圆尺寸（V35：英寸数字串，与产品/光罩/能力资格同词表）。 */
    public static final String DICT_WAFER_SIZE = "mds.wafer_size";

    private final CimCarrierSpecRepository specRepository;
    private final CarrierSpecEventPublisher eventPublisher;
    private final SysDictService dictService;

    // ------------------------------------------------------------------ 视图 / 请求

    public record CarrierSpecView(String id, String specCode, String specName,
                                  String carrierType, String waferSize, Integer capacity,
                                  Integer cleanLimit, Integer useCountLimit,
                                  Integer usageTimeLimitMinutes,
                                  Boolean enabled, Boolean occupied, String occupiedBy) {
    }

    public record CarrierSpecReq(String specCode, String specName, String carrierType,
                                 String waferSize, Integer capacity, Integer cleanLimit,
                                 Integer useCountLimit, Integer usageTimeLimitMinutes,
                                 Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<CarrierSpecView> list(String carrierType, String waferSize, String keyword) {
        return specRepository.search(Guards.blankToNull(carrierType), Guards.blankToNull(waferSize),
                        Guards.blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public CarrierSpecView create(CarrierSpecReq req) {
        Guards.requireText(req.specCode(), "specCode");
        Guards.requireText(req.specName(), "specName");
        String code = req.specCode().trim();
        if (specRepository.existsBySpecCodeAndDeletedFalse(code)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.carrierSpec.codeDuplicate", code);
        }
        CimCarrierSpec entity = new CimCarrierSpec();
        entity.setSpecCode(code);
        apply(entity, req);
        CarrierSpecView view = toView(specRepository.save(entity));
        eventPublisher.publish(entity, CarrierSpecEventPublisher.STATE_ACTIVE);
        return view;
    }

    @Transactional
    public CarrierSpecView update(String id, CarrierSpecReq req) {
        CimCarrierSpec entity = requireSpec(id);
        Guards.requireText(req.specName(), "specName");
        assertNotLockedByOther(entity);
        apply(entity, req);
        clearLock(entity);
        CarrierSpecView view = toView(specRepository.save(entity));
        eventPublisher.publish(entity, Boolean.TRUE.equals(entity.getEnabled())
                ? CarrierSpecEventPublisher.STATE_ACTIVE : CarrierSpecEventPublisher.STATE_DISABLED);
        return view;
    }

    @Transactional
    public void delete(String id) {
        CimCarrierSpec entity = requireSpec(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        specRepository.save(entity);
        // 删除 = 下发 DISABLED：MES 投影标记不可选（存量实例不受影响）
        eventPublisher.publish(entity, CarrierSpecEventPublisher.STATE_DISABLED);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimCarrierSpec entity, CarrierSpecReq req) {
        entity.setSpecName(req.specName().trim());
        entity.setCarrierType(requireDictItem(DICT_CARRIER_TYPE, req.carrierType()));
        entity.setWaferSize(requireDictItem(DICT_WAFER_SIZE, req.waferSize()));
        entity.setCapacity(req.capacity());
        entity.setCleanLimit(req.cleanLimit());
        entity.setUseCountLimit(req.useCountLimit());
        entity.setUsageTimeLimitMinutes(req.usageTimeLimitMinutes());
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    private CimCarrierSpec requireSpec(String id) {
        return specRepository.findById(id)
                .filter(s -> !Boolean.TRUE.equals(s.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.carrierSpec.notFound", id));
    }

    /** 字典值守门：非空值必须是该字典的启用 itemKey；返回归一化值（trim 后，空入空出）。 */
    private String requireDictItem(String dictCode, String value) {
        String v = Guards.trimToNull(value);
        if (v == null) {
            return null;
        }
        boolean hit = dictService.items(dictCode).stream().anyMatch(i -> v.equals(i.getItemKey()));
        if (!hit) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.carrierSpec.dictInvalid",
                    dictCode, v);
        }
        return v;
    }

    private CarrierSpecView toView(CimCarrierSpec s) {
        return new CarrierSpecView(s.getId(), s.getSpecCode(), s.getSpecName(),
                s.getCarrierType(), s.getWaferSize(), s.getCapacity(),
                s.getCleanLimit(), s.getUseCountLimit(), s.getUsageTimeLimitMinutes(),
                s.getEnabled(), s.getOccupied(), s.getOccupiedBy());
    }

    private static void assertNotLockedByOther(EditLockDefData entity) {
        if (Boolean.TRUE.equals(entity.getOccupied())
                && entity.getOccupiedBy() != null
                && !entity.getOccupiedBy().equals(EditLockSupport.currentUser())) {
            throw new BizException(BizCode.OPERATION_NOT_ALLOWED,
                    "该记录正在被 " + entity.getOccupiedBy() + " 编辑，暂不能修改或删除");
        }
    }

    private static void clearLock(EditLockDefData entity) {
        entity.setOccupied(Boolean.FALSE);
        entity.setOccupiedBy(null);
        entity.setOccupiedAt(null);
    }
}

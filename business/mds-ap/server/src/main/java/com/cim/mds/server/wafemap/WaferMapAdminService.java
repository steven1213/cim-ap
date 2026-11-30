package com.cim.mds.server.wafemap;

import java.util.List;

import com.cim.mds.server.site.EditLockDefData;
import com.cim.mds.server.site.EditLockSupport;
import com.cim.spring.support.web.BizCode;
import com.cim.spring.support.web.BizException;
import com.cim.system.dict.SysDictService;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

/**
 * Wafer Map 模板管理——E142/E85 最小集 CRUD（V44 收官轮）。
 *
 * <p>守门：template_code 全局唯一、建后不可改（运行域按 code 引用锚点）；
 * grid_rows/grid_cols 必填且 1–256（1 行/列 = 整片单 die 退化形态）；
 * wafer_size 挂字典 mds.wafer_size（非空才校验）；边缘方向 NOTCH/FLAT、
 * die 原点四角为固定枚举（非空才校验）；die 尺寸可空但填了必须为正。
 * 映射数据本体归运行域，本表无反向引用守门。</p>
 */
@Service
@RequiredArgsConstructor
public class WaferMapAdminService {

    /** 晶圆尺寸字典（与产品/光罩同款）。 */
    public static final String DICT_WAFER_SIZE = "mds.wafer_size";

    private final CimWaferMapTemplateRepository repository;
    private final SysDictService dictService;

    // ------------------------------------------------------------------ 视图 / 请求

    public record WaferMapView(String id, String templateCode, String templateName,
                               String waferSize, Integer gridRows, Integer gridCols,
                               Integer dieWidthUm, Integer dieHeightUm,
                               String notchOrFlat, String dieOrigin, Boolean enabled,
                               Boolean occupied, String occupiedBy) {
    }

    public record WaferMapReq(String templateCode, String templateName, String waferSize,
                              Integer gridRows, Integer gridCols,
                              Integer dieWidthUm, Integer dieHeightUm,
                              String notchOrFlat, String dieOrigin, Boolean enabled) {
    }

    // ------------------------------------------------------------------ 查询

    @Transactional(readOnly = true)
    public List<WaferMapView> list(String waferSize, String keyword) {
        return repository.search(blankToNull(waferSize), blankToNull(keyword)).stream()
                .map(this::toView)
                .toList();
    }

    // ------------------------------------------------------------------ 写

    @Transactional
    public WaferMapView create(WaferMapReq req) {
        requireText(req.templateCode(), "templateCode");
        requireText(req.templateName(), "templateName");
        String code = req.templateCode().trim();
        if (repository.existsByTemplateCodeAndDeletedFalse(code)) {
            throw BizException.of(BizCode.DATA_DUPLICATE, "mds.biz.waferMap.codeDuplicate", code);
        }
        validateGrid(req.gridRows(), req.gridCols());
        validateDieSize(req.dieWidthUm(), req.dieHeightUm());
        CimWaferMapTemplate entity = new CimWaferMapTemplate();
        entity.setTemplateCode(code);
        apply(entity, req);
        return toView(repository.save(entity));
    }

    @Transactional
    public WaferMapView update(String id, WaferMapReq req) {
        CimWaferMapTemplate entity = requireOne(id);
        requireText(req.templateName(), "templateName");
        validateGrid(req.gridRows(), req.gridCols());
        validateDieSize(req.dieWidthUm(), req.dieHeightUm());
        assertNotLockedByOther(entity);
        // template_code 建后不可改（运行域引用锚点），update 只动描述性字段
        apply(entity, req);
        clearLock(entity);
        return toView(repository.save(entity));
    }

    @Transactional
    public void delete(String id) {
        CimWaferMapTemplate entity = requireOne(id);
        assertNotLockedByOther(entity);
        entity.setDeleted(Boolean.TRUE);
        repository.save(entity);
    }

    // ------------------------------------------------------------------ 内部

    private void apply(CimWaferMapTemplate entity, WaferMapReq req) {
        entity.setTemplateName(req.templateName().trim());
        entity.setWaferSize(requireDictItem(DICT_WAFER_SIZE, req.waferSize()));
        entity.setGridRows(req.gridRows());
        entity.setGridCols(req.gridCols());
        entity.setDieWidthUm(req.dieWidthUm());
        entity.setDieHeightUm(req.dieHeightUm());
        entity.setNotchOrFlat(requireEnum(req.notchOrFlat(),
                List.of(CimWaferMapTemplate.NOTCH, CimWaferMapTemplate.FLAT),
                "mds.biz.waferMap.notchInvalid"));
        entity.setDieOrigin(requireEnum(req.dieOrigin(),
                List.of(CimWaferMapTemplate.ORIGIN_UPPER_LEFT, CimWaferMapTemplate.ORIGIN_UPPER_RIGHT,
                        CimWaferMapTemplate.ORIGIN_LOWER_LEFT, CimWaferMapTemplate.ORIGIN_LOWER_RIGHT),
                "mds.biz.waferMap.originInvalid"));
        entity.setEnabled(req.enabled() == null || req.enabled());
    }

    /** 网格口径：必填、1–256（6 寸整片 die 数量级远低于此上限，防误录洪泛）。 */
    private void validateGrid(Integer rows, Integer cols) {
        if (rows == null || cols == null || rows < 1 || cols < 1 || rows > 256 || cols > 256) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.waferMap.gridInvalid");
        }
    }

    /** die 尺寸：可空，填了必须为正。 */
    private void validateDieSize(Integer widthUm, Integer heightUm) {
        if ((widthUm != null && widthUm <= 0) || (heightUm != null && heightUm <= 0)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.waferMap.dieSizeInvalid");
        }
    }

    /** 固定枚举守门：非空值必须在枚举内（空入空出）。 */
    private String requireEnum(String value, List<String> allowed, String messageKey) {
        String v = trimToNull(value);
        if (v == null) {
            return null;
        }
        if (!allowed.contains(v)) {
            throw BizException.of(BizCode.PARAM_INVALID, messageKey, v);
        }
        return v;
    }

    /** 字典值守门：非空值必须是该字典的启用 itemKey；返回归一化值（空入空出）。 */
    private String requireDictItem(String dictCode, String value) {
        String v = trimToNull(value);
        if (v == null) {
            return null;
        }
        boolean hit = dictService.items(dictCode).stream()
                .anyMatch(i -> v.equals(i.getItemKey()));
        if (!hit) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.biz.waferMap.dictInvalid",
                    dictCode, v);
        }
        return v;
    }

    private CimWaferMapTemplate requireOne(String id) {
        return repository.findById(id)
                .filter(t -> !Boolean.TRUE.equals(t.getDeleted()))
                .orElseThrow(() -> BizException.of(BizCode.DATA_NOT_FOUND,
                        "mds.biz.waferMap.notFound", id));
    }

    private WaferMapView toView(CimWaferMapTemplate t) {
        return new WaferMapView(t.getId(), t.getTemplateCode(), t.getTemplateName(),
                t.getWaferSize(), t.getGridRows(), t.getGridCols(),
                t.getDieWidthUm(), t.getDieHeightUm(),
                t.getNotchOrFlat(), t.getDieOrigin(), t.getEnabled(),
                t.getOccupied(), t.getOccupiedBy());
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

    private static void requireText(String value, String field) {
        if (!StringUtils.hasText(value)) {
            throw BizException.of(BizCode.PARAM_INVALID, "mds.common.fieldRequired", field);
        }
    }

    private static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}

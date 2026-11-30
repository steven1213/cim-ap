package com.cim.mds.server.dynamicquery;

import java.util.List;
import java.util.Set;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import com.cim.spring.support.seed.DemoSeed;

/**
 * 动态查询演示种子（V39，幂等 ensure）——全链路演示「查询定义 + 视图模型」：
 * QRY-CONS-DEMO（cim_consumable 台账查询，DICT 参数按类别过滤）+
 * VM-CONS-DEMO（6 列：编码/名称/类别(字典)/单位/库存(数字右对齐)/生命周期）。
 *
 * <p>种子经由 QueryAdminService / ViewModelAdminService 创建——与页面保存走同一条
 * 三层验证链路（语法 + 参数一致 + dry-run），种子即验证用例。无工艺链依赖；
 * 字典依赖经 {@link DemoSeed#dependsOn()} 声明（VM 列格式化字典校验依赖
 * {@code mds.dq_format_type} 先行——R3 前靠 seed() 内显式先跑 workaround）。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DynamicQueryDemoSeed implements DemoSeed {

    @Override
    public String id() {
        return "dq-demo";
    }

    @Override
    public Set<String> dependsOn() {
        return Set.of("dict");
    }

    private final QueryAdminService queryAdminService;
    private final ViewModelAdminService viewModelAdminService;
    private final CimQueryDefRepository defRepository;
    private final CimViewModelRepository viewModelRepository;

    /** 方言中立演示 SQL：cim_consumable 直查，类别字典参数可选过滤。 */
    private static final String DEMO_SQL = """
            SELECT cons_code, cons_name, cons_type, unit, stock_qty, lifecycle
            FROM cim_consumable
            WHERE deleted = FALSE
              AND (:consType IS NULL OR cons_type = :consType)""";

    @Override
    public void seed() {
        if (defRepository.findByQueryCodeAndDeletedFalse("QRY-CONS-DEMO").isEmpty()) {
            queryAdminService.create(new QueryAdminService.QueryReq(
                    "QRY-CONS-DEMO", "耗材台账演示查询", DEMO_SQL, 500, true,
                    List.of(new QueryAdminService.ParamReq(
                            "consType", "耗材类别", "DICT", false, "mds.consumable_type", 10))));
            log.info("[mds-dq-seed] 演示查询 QRY-CONS-DEMO 已建");
        }
        if (viewModelRepository.findByViewCodeAndDeletedFalse("VM-CONS-DEMO").isEmpty()) {
            viewModelAdminService.create(new ViewModelAdminService.ViewModelReq(
                    "VM-CONS-DEMO", "耗材台账演示视图", "QRY-CONS-DEMO", null, true, 20, true,
                    List.of(
                            new ViewModelAdminService.ColReq("cons_code", "耗材编码", null, 140, "LEFT", true, "NONE", null, 10),
                            new ViewModelAdminService.ColReq("cons_name", "耗材名称", null, 220, "LEFT", true, "NONE", null, 20),
                            new ViewModelAdminService.ColReq("cons_type", "类别", null, 110, "LEFT", true, "DICT", "mds.consumable_type", 30),
                            new ViewModelAdminService.ColReq("unit", "单位", null, 80, "LEFT", true, "NONE", null, 40),
                            new ViewModelAdminService.ColReq("stock_qty", "当前库存", null, 110, "RIGHT", true, "NUMBER", null, 50),
                            new ViewModelAdminService.ColReq("lifecycle", "生命周期", null, 110, "LEFT", true, "NONE", null, 60))));
            log.info("[mds-dq-seed] 演示视图 VM-CONS-DEMO 已建");
        }
    }
}

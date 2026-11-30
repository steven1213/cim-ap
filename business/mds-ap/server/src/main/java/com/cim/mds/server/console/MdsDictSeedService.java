package com.cim.mds.server.console;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.cim.mds.server.meta.DictDef;
import com.cim.mds.server.meta.DictDef.ItemDef;
import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.system.dict.SysDict;
import com.cim.system.dict.SysDictItem;
import com.cim.system.dict.SysDictItemRepository;
import com.cim.system.dict.SysDictRepository;
import com.cim.system.support.EnableStatus;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * MDS 数据字典种子服务：把 MDS 业务字典（产品分组 / 晶圆类型）幂等写入平台
 * {@code sys_dict}/{@code sys_dict_item}。
 *
 * <p><b>为什么用 Java 而非 Flyway 种子 SQL</b>：sys_dict 表由 cim-system 的迁移
 * （V1000，独立 location）创建，MDS 自己的迁移（V1–999）排在它<b>之前</b>执行，
 * SQL 种子引用 sys_dict 会报「表不存在」。Java 种子随 ApplicationRunner 在全部
 * 迁移之后运行，天然规避时序问题。</p>
 *
 * <p><b>幂等口径：已存在即跳过</b>——字典按 code 查重、明细按 (dictId, itemKey) 查重，
 * 管理端在线维护过的字典不被重启冲掉。同时把 V6 产品种子里的中文晶圆类型
 * 对齐为字典 itemKey（一次性数据迁移，幂等）。</p>
 */
@Slf4j
@Service
public class MdsDictSeedService {

    /**
     * MDS 业务字典目录（R1 SPI 后平台级静态部分为空）——全部字典已随各域 XxModule
     * 声明：site → SiteModule、equipment+sorter → EquipmentModule、reticle → ReticleModule、
     * carrier → CarrierModule、inspection → InspectionModule、consumable → ConsumableModule、
     * dynamicquery → DynamicQueryModule。本服务只负责合并 + 写库 + 退役项清理。
     */
    static final List<DictDef> DICTS = List.of();

    private final SysDictRepository dictRepository;
    private final SysDictItemRepository itemRepository;
    private final com.cim.mds.server.site.CimProductRepository productRepository;
    /** 域模块贡献（R1 SPI）：模块声明的字典并入种子目录。 */
    private final List<MdsDomainModule> modules;

    public MdsDictSeedService(SysDictRepository dictRepository,
                              SysDictItemRepository itemRepository,
                              com.cim.mds.server.site.CimProductRepository productRepository,
                              List<MdsDomainModule> modules) {
        this.dictRepository = dictRepository;
        this.itemRepository = itemRepository;
        this.productRepository = productRepository;
        this.modules = modules;
    }

    /** 合并后的字典目录：装配层静态 + 各域模块（code 全局唯一，撞键 fail-fast）。 */
    List<DictDef> allDicts() {
        List<DictDef> out = new ArrayList<>(DICTS);
        Set<String> codes = new HashSet<>();
        DICTS.forEach(d -> codes.add(d.code()));
        for (MdsDomainModule m : modules) {
            for (DictDef d : m.dicts()) {
                if (!codes.add(d.code())) {
                    throw new IllegalStateException("字典 code 重复: " + d.code() + " (module=" + m.key() + ")");
                }
                out.add(d);
            }
        }
        return out;
    }

    /** 种子结果（供日志）。 */
    public record SeedReport(int dicts, int items, int alignedProducts) {
    }

    /** 执行种子（幂等，全在一个事务内）。 */
    @Transactional
    public SeedReport seed() {
        int dictCount = 0;
        int itemCount = 0;
        for (DictDef def : allDicts()) {
            SysDict dict = dictRepository.findFirstByCodeOrderByCreateTimeAsc(def.code()).orElse(null);
            if (dict == null) {
                dict = new SysDict();
                dict.setCode(def.code());
                dict.setName(def.name());
                dict.setStatus(EnableStatus.ENABLED);
                // MDS 种子字典是系统级：管理页不可删除（明细同理）
                dict.setIsSystem(true);
                dict = dictRepository.save(dict);
                dictCount++;
            } else if (!Boolean.TRUE.equals(dict.getIsSystem())) {
                // 幂等回填：早于系统级标记建出的存量字典补标（种子拥有权口径）
                dict.setIsSystem(true);
                dictRepository.save(dict);
            }
            for (SysDictItem item : itemRepository.findByDictIdOrderBySortNoAsc(dict.getId())) {
                if (!Boolean.TRUE.equals(item.getIsSystem())) {
                    item.setIsSystem(true);
                    itemRepository.save(item);
                }
            }
            List<String> existingKeys = itemRepository.findByDictIdOrderBySortNoAsc(dict.getId()).stream()
                    .map(SysDictItem::getItemKey)
                    .toList();
            for (ItemDef item : def.items()) {
                if (existingKeys.contains(item.itemKey())) {
                    continue;
                }
                SysDictItem entity = new SysDictItem();
                entity.setDictId(dict.getId());
                entity.setItemKey(item.itemKey());
                entity.setItemValue(item.itemValue());
                entity.setSortNo(item.sortNo());
                entity.setStatus(EnableStatus.ENABLED);
                entity.setIsSystem(true);
                itemRepository.save(entity);
                itemCount++;
            }
        }
        int aligned = alignProductSeedWaferTypes();
        int retired = retireConsumableToolItem();
        SeedReport report = new SeedReport(dictCount, itemCount, aligned);
        log.info("[mds-dict] 字典种子完成：字典 +{} · 明细 +{} · 产品晶圆类型对齐 {} · 退役项清除 {}",
                report.dicts(), report.items(), report.alignedProducts(), retired);
        return report;
    }

    /** V6 产品种子的中文晶圆类型 → 字典 itemKey（一次性对齐；幂等：找不到中文值即 0）。 */
    /**
     * 退役词表项清除（V37：TOOL 移出耗材类别——耐用工具归 equipment 域）。
     *
     * <p>种子只增不改，但退役项必须清——放在 Java 种子而非 Flyway 迁移：
     * {@code sys_dict_item} 是平台 cim-system 域的表，不在 MDS 迁移 schema 内。
     * 幂等：不存在即 0。</p>
     */
    private int retireConsumableToolItem() {
        SysDict dict = dictRepository.findFirstByCodeOrderByCreateTimeAsc("mds.consumable_type").orElse(null);
        if (dict == null) {
            return 0;
        }
        List<SysDictItem> retired = itemRepository.findByDictIdOrderBySortNoAsc(dict.getId()).stream()
                .filter(i -> "TOOL".equals(i.getItemKey()))
                .toList();
        itemRepository.deleteAll(retired);
        return retired.size();
    }

    private int alignProductSeedWaferTypes() {
        int n = 0;
        for (var p : productRepository.findAll()) {
            if (Boolean.TRUE.equals(p.getDeleted()) || p.getSubstrateType() == null) {
                continue;
            }
            String mapped = switch (p.getSubstrateType()) {
                case "外延片" -> "EPI";
                case "P 型衬底" -> "P_SUB";
                default -> null;
            };
            if (mapped != null) {
                p.setSubstrateType(mapped);
                productRepository.save(p);
                n++;
            }
        }
        return n;
    }
}

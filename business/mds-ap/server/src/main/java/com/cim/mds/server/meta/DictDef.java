package com.cim.mds.server.meta;

import java.util.List;

/**
 * 字典定义（契约类型）：sys_dict 按 code 幂等，明细按 (dictId, itemKey) 幂等。
 *
 * @param code  字典编码（{@code mds.*}）
 * @param name  字典名
 * @param items 明细（声明序即展示序）
 */
public record DictDef(String code, String name, List<ItemDef> items) {

    /**
     * 字典明细。
     *
     * @param itemKey   落库值
     * @param itemValue 显示文案（双语待平台 useDict 支持 i18n_code 后再补）
     * @param sortNo    排序
     */
    public record ItemDef(String itemKey, String itemValue, int sortNo) {
    }
}

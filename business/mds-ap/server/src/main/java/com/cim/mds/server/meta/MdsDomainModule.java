package com.cim.mds.server.meta;

/**
 * MDS 域模块 SPI——「加一个业务域只写自己的包」的接线契约。
 *
 * <p><b>解决什么</b>：此前加域要在 7 个中央文件各改一处（MdsPermissions.all() /
 * MdsConsoleCatalog 菜单+权限+角色+译文 / MdsBizMessages / MdsDictSeedService /
 * EditLockSupport.TABLES / LocationLockController.EDIT_PERM），漏一处即运行期缺陷。
 * 现在各域提供 {@code XxModule} 实现（@Component），装配层收集
 * {@code List<MdsDomainModule>} 并入种子与守门表——<b>加域 = 新包 + 一个 Module 类</b>。</p>
 *
 * <p><b>权限码常量仍在 {@code MdsPermissions}</b>：{@code @PreAuthorize} 是编译期引用，
 * 常量必须留在 security 包；SPI 只接管「种子与授权」侧。模块声明
 * {@link #perms()} 的 code 与常量保持一致（不一致会种子出孤儿码/鉴权 403，
 * 由 {@code allPermissionCodesSeeded} 测试与 ApiContractVerifier 兜底）。</p>
 *
 * <p><b>已迁移域</b>：R1 全量完成——wafemap / reticle / carrier / inspection / namingrule /
 * reason / statemodel / site / equipment / wiprule / edc / consumable / dynamicquery / shift /
 * flow 共 15 域（control 域无自有资产豁免）；本文件 javadoc 与
 * docs/business/mds-ap/server/arch-review-2026-11-30.md §5-R1 留档。</p>
 *
 * <p>全部方法有缺省空实现——域只声明自己有的部分。</p>
 */
public interface MdsDomainModule {

    /** 域标识（日志/校验用，域内唯一）。 */
    String key();

    /** 权限码定义（code + 中文名；code 须与 MdsPermissions 常量一致）。 */
    default java.util.List<PermDef> perms() {
        return java.util.List.of();
    }

    /** 角色授权：角色码 → 权限码列表（ADMIN 全量无需声明；operator 给 V/C/U，viewer 给 view）。 */
    default java.util.Map<String, java.util.List<String>> roleGrants() {
        return java.util.Map.of();
    }

    /** 菜单树片段（父先于子；{@code parentKey} 可引用装配层静态目录的分组键）。 */
    default java.util.List<MenuDef> menus() {
        return java.util.List.of();
    }

    /** 双语文案（菜单名/分组名/按钮动作；菜单 i18nCode 须成对出现）。 */
    default java.util.List<TextDef> texts() {
        return java.util.List.of();
    }

    /** 业务错误文案 zh（{@code mds.biz.<域>.*}，BizException.of 的 i18n 键）。 */
    default java.util.Map<String, String> bizMessagesZh() {
        return java.util.Map.of();
    }

    /** 业务错误文案 en（与 bizMessagesZh 键集合一致）。 */
    default java.util.Map<String, String> bizMessagesEn() {
        return java.util.Map.of();
    }

    /** 字典种子（mds.* 业务字典）。 */
    default java.util.List<DictDef> dicts() {
        return java.util.List.of();
    }

    /** 编辑锁：type → 表名（实体须继承 EditLockDefData）。 */
    default java.util.Map<String, String> editLockTables() {
        return java.util.Map.of();
    }

    /** 编辑锁：type → UPDATE 权限码（LocationLockController 准入）。 */
    default java.util.Map<String, String> editLockUpdatePerms() {
        return java.util.Map.of();
    }
}

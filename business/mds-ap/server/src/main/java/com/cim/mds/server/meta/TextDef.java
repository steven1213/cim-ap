package com.cim.mds.server.meta;

/**
 * 双语文案定义（契约类型）。
 *
 * @param code 键（与菜单 i18n_code / 前端 {@code t(key)} 对齐）
 * @param zh   简体中文（<b>强制兜底，必填</b>）
 * @param en   英文
 */
public record TextDef(String code, String zh, String en) {
}

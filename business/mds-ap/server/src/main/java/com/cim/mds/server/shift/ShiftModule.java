package com.cim.mds.server.shift;

import com.cim.mds.server.meta.MdsDomainModule;
import com.cim.mds.server.meta.MenuDef;
import com.cim.mds.server.meta.PermDef;
import com.cim.mds.server.meta.TextDef;
import com.cim.mds.server.security.MdsPermissions;
import com.cim.system.menu.MenuType;

import java.util.List;
import java.util.Map;

import org.springframework.stereotype.Component;

/**
 * 班组排班域模块（V17–V19/V44）——本域全部接线（权限种子/菜单/译文）的
 * <b>单一事实源</b>。班次/班制/排班 + 交接班记录 + 换班申请；
 * 无 roleGrants（班组码仅超管展开，不授予 operator/viewer）、无编辑锁与字典。
 */
@Component
public class ShiftModule implements MdsDomainModule {

    @Override
    public String key() {
        return "shift";
    }

    @Override
    public List<PermDef> perms() {
        return List.of(
                new PermDef(MdsPermissions.SHIFT_VIEW, "班次/班制/排班查看"),
                new PermDef(MdsPermissions.SHIFT_CREATE, "班次/班制新建"),
                new PermDef(MdsPermissions.SHIFT_UPDATE, "排班维护/班制铺排"),
                new PermDef(MdsPermissions.SHIFT_DELETE, "班次/班制删除"),
                new PermDef(MdsPermissions.SHIFTLOG_VIEW, "交接班记录查看"),
                new PermDef(MdsPermissions.SHIFTLOG_SAVE, "交接班记录提交/签收"),
                new PermDef(MdsPermissions.SHIFTSWAP_VIEW, "换班申请查看"),
                new PermDef(MdsPermissions.SHIFTSWAP_SAVE, "换班申请发起/确认/取消"));
    }

    @Override
    public List<MenuDef> menus() {
        List<MenuDef> m = new java.util.ArrayList<>();
        // —— 班组排班分组（本域独占，随模块走）——
        m.add(new MenuDef("grp.shift", null, MenuType.DIR, null, null, "mds.nav.group.shift", null, null, 37));
        m.add(new MenuDef("shiftDefs", "grp.shift", MenuType.MENU, "/shift-defs", "ShiftDefsPage",
                "mds.nav.shiftDefs", "clock", MdsPermissions.SHIFT_VIEW, 10));
        m.add(new MenuDef("btn.shiftDef.create", "shiftDefs", MenuType.BUTTON, null, null,
                "mds.nav.shiftDefs.action.create", null, MdsPermissions.SHIFT_CREATE, 10));
        m.add(new MenuDef("btn.shiftDef.save", "shiftDefs", MenuType.BUTTON, null, null,
                "mds.nav.shiftDefs.action.save", null, MdsPermissions.SHIFT_UPDATE, 20));
        m.add(new MenuDef("btn.shiftDef.delete", "shiftDefs", MenuType.BUTTON, null, null,
                "mds.nav.shiftDefs.action.delete", null, MdsPermissions.SHIFT_DELETE, 30));
        // V18 卡控开关启停（ShiftDefsPage 就地切换 chips；无独立管理页；卡控注册表在 control 包）
        m.add(new MenuDef("btn.shiftDef.control", "shiftDefs", MenuType.BUTTON, null, null,
                "mds.nav.shiftDefs.action.control", null, MdsPermissions.SHIFT_UPDATE, 40));
        m.add(new MenuDef("schedule", "grp.shift", MenuType.MENU, "/schedule", "SchedulePage",
                "mds.nav.schedule", "calendar", MdsPermissions.SHIFT_VIEW, 20));
        m.add(new MenuDef("btn.schedule.save", "schedule", MenuType.BUTTON, null, null,
                "mds.nav.schedule.action.save", null, MdsPermissions.SHIFT_UPDATE, 10));
        // 换班申请（V19）：员工自助动线，独立 shiftswap 码组（与交接记录同理全员可写）
        m.add(new MenuDef("shiftSwaps", "grp.shift", MenuType.MENU, "/shift-swaps", "ShiftSwapsPage",
                "mds.nav.shiftSwaps", "sync", MdsPermissions.SHIFTSWAP_VIEW, 25));
        m.add(new MenuDef("btn.shiftSwap.apply", "shiftSwaps", MenuType.BUTTON, null, null,
                "mds.nav.shiftSwaps.action.apply", null, MdsPermissions.SHIFTSWAP_SAVE, 10));
        m.add(new MenuDef("btn.shiftSwap.confirm", "shiftSwaps", MenuType.BUTTON, null, null,
                "mds.nav.shiftSwaps.action.confirm", null, MdsPermissions.SHIFTSWAP_SAVE, 20));
        m.add(new MenuDef("btn.shiftSwap.cancel", "shiftSwaps", MenuType.BUTTON, null, null,
                "mds.nav.shiftSwaps.action.cancel", null, MdsPermissions.SHIFTSWAP_SAVE, 30));
        m.add(new MenuDef("shiftLogs", "grp.shift", MenuType.MENU, "/shift-logs", "ShiftLogsPage",
                "mds.nav.shiftLogs", "file", MdsPermissions.SHIFTLOG_VIEW, 30));
        m.add(new MenuDef("btn.shiftLog.save", "shiftLogs", MenuType.BUTTON, null, null,
                "mds.nav.shiftLogs.action.save", null, MdsPermissions.SHIFTLOG_SAVE, 10));
        m.add(new MenuDef("btn.shiftLog.ack", "shiftLogs", MenuType.BUTTON, null, null,
                "mds.nav.shiftLogs.action.ack", null, MdsPermissions.SHIFTLOG_SAVE, 20));
        return m;
    }

    @Override
    public List<TextDef> texts() {
        return List.of(
                new TextDef("mds.nav.group.shift", "班组排班", "Shift Ops"),
                new TextDef("mds.nav.shiftDefs", "班次与班制", "Shifts & patterns"),
                new TextDef("mds.nav.shiftDefs.action.create", "班次·新建", "Shift · create"),
                new TextDef("mds.nav.shiftDefs.action.save", "班次·维护", "Shift · save"),
                new TextDef("mds.nav.shiftDefs.action.delete", "班次·删除", "Shift · delete"),
                new TextDef("mds.nav.shiftDefs.action.control", "班次·卡控", "Shift · control"),
                new TextDef("mds.nav.schedule", "排班安排", "Schedule"),
                new TextDef("mds.nav.schedule.action.save", "排班·维护", "Schedule · save"),
                new TextDef("mds.nav.shiftSwaps", "换班申请", "Shift swaps"),
                new TextDef("mds.nav.shiftSwaps.action.apply", "换班·申请", "Swap · apply"),
                new TextDef("mds.nav.shiftSwaps.action.confirm", "换班·确认", "Swap · confirm"),
                new TextDef("mds.nav.shiftSwaps.action.cancel", "换班·取消", "Swap · cancel"),
                new TextDef("mds.nav.shiftLogs", "交接班记录", "Shift logs"),
                new TextDef("mds.nav.shiftLogs.action.save", "交接班·提交", "Shift log · save"),
                new TextDef("mds.nav.shiftLogs.action.ack", "交接班·签收", "Shift log · ack"));
    }
}

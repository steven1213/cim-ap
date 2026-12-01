package com.cim.notify.fanout;

import com.cim.notify.api.NotifyEvent;
import com.cim.notify.transport.SseRegistry;

/**
 * 本地扇出（dev 兜底）：直接在本实例内投递，不经过 Redis。
 *
 * <p>⚠ 仅单实例语义：跨实例不投递——多实例水平扩展部署时，连接在实例 A 上的
 * 客户端收不到实例 B 发布的事件（静默丢消息）。<b>必须</b> 改用
 * {@link RedisSseFanout}。多实例部署检查项见 docs/repo/runbook.md。</p>
 */
public class LocalSseFanout implements SseFanout {

    private final SseRegistry registry;

    public LocalSseFanout(SseRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void fanout(NotifyEvent event) {
        registry.deliverLocal(event);
    }
}

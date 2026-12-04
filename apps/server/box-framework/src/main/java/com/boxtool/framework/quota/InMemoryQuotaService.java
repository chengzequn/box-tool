package com.boxtool.framework.quota;

import com.boxtool.common.enums.ErrorCode;
import com.boxtool.common.exception.ServiceException;
import com.boxtool.framework.auth.UserContext;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 基于 Caffeine 的进程内配额实现。
 *
 * <p>计数键按 {@code 身份 + 工具 + 自然日} 拆分，缓存 26 小时自动过期；仅适用于单实例部署，
 * 多实例/需要持久化时替换为 Redis 实现。</p>
 */
@Slf4j
@Component
public class InMemoryQuotaService implements QuotaService {

    private static final DateTimeFormatter DAY_FORMATTER = DateTimeFormatter.BASIC_ISO_DATE;

    private static final Duration CACHE_TTL = Duration.ofHours(26);

    private static final long CACHE_MAX_SIZE = 100_000L;

    private final QuotaProperties quotaProperties;

    private final Cache<String, AtomicInteger> counters;

    public InMemoryQuotaService(QuotaProperties quotaProperties) {
        this.quotaProperties = quotaProperties;
        this.counters = Caffeine.newBuilder()
                .expireAfterWrite(CACHE_TTL)
                .maximumSize(CACHE_MAX_SIZE)
                .build();
    }

    @Override
    public QuotaSnapshot snapshot(UserContext user, String toolCode) {
        int limit = quotaProperties.limitOf(user.isMember());
        AtomicInteger counter = counters.getIfPresent(buildKey(user, toolCode));
        int used = counter == null ? 0 : counter.get();
        return buildSnapshot(limit, used);
    }

    @Override
    public QuotaSnapshot tryConsume(UserContext user, String toolCode) {
        int limit = quotaProperties.limitOf(user.isMember());
        if (limit <= 0) {
            throw new ServiceException(ErrorCode.QUOTA_EXCEEDED);
        }
        String key = buildKey(user, toolCode);
        AtomicInteger counter = counters.get(key, k -> new AtomicInteger());
        int used = counter.incrementAndGet();
        if (used > limit) {
            counter.decrementAndGet();
            throw new ServiceException(ErrorCode.QUOTA_EXCEEDED);
        }
        log.debug("配额扣减成功 key:{}, used:{}, limit:{}", key, used, limit);
        return buildSnapshot(limit, used);
    }

    /**
     * 构造配额统计键。
     *
     * @param user     调用方上下文
     * @param toolCode 工具编码
     * @return 统计键
     */
    private String buildKey(UserContext user, String toolCode) {
        return user.ownerKey() + ":" + toolCode + ":" + LocalDate.now().format(DAY_FORMATTER);
    }

    /**
     * 构造配额快照，重置时间为次日零点。
     *
     * @param limit 每日上限
     * @param used  已用次数
     * @return 配额快照
     */
    private QuotaSnapshot buildSnapshot(int limit, int used) {
        int safeUsed = Math.min(used, limit);
        int remain = Math.max(limit - safeUsed, 0);
        LocalDateTime resetAt = LocalDate.now().plusDays(1).atStartOfDay();
        return new QuotaSnapshot(limit, safeUsed, remain, resetAt);
    }
}

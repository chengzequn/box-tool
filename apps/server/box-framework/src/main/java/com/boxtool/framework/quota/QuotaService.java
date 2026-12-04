package com.boxtool.framework.quota;

import com.boxtool.framework.auth.UserContext;

/**
 * 配额扩展点。
 *
 * <p>首期用内存实现（{@link InMemoryQuotaService}），重启清零；接入会员体系后替换为
 * Redis / 数据库实现即可，接口不变。</p>
 */
public interface QuotaService {

    /**
     * 查询配额快照，不产生消耗。
     *
     * @param user     调用方上下文
     * @param toolCode 工具编码
     * @return 配额快照
     */
    QuotaSnapshot snapshot(UserContext user, String toolCode);

    /**
     * 消耗一次配额，超出上限时抛出 QUOTA_EXCEEDED 业务异常。
     *
     * @param user     调用方上下文
     * @param toolCode 工具编码
     * @return 扣减后的配额快照
     */
    QuotaSnapshot tryConsume(UserContext user, String toolCode);
}

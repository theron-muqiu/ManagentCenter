package com.muqiu.managentcenter.finance.job;

import com.muqiu.managentcenter.finance.repository.FinanceTransactionRepository;
import com.muqiu.managentcenter.finance.service.FinanceSupport;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** 回收站到期清理，超过保留期的交易由系统物理清除。 */
@Component
public class FinanceRecycleBinJob {
    /** 业务节点日志。 */
    private static final Logger log = LoggerFactory.getLogger(FinanceRecycleBinJob.class);
    /** 单批处理条数。 */
    private static final int BATCH_SIZE = 200;
    /** 交易数据访问。 */
    private final FinanceTransactionRepository transactions;

    /** 注入交易数据访问。 */
    public FinanceRecycleBinJob(FinanceTransactionRepository transactions) { this.transactions = transactions; }

    /** 每日清理过期交易，单批一个事务，失败不影响业务并下轮重试。 */
    @Scheduled(cron = "0 0 3 * * *")
    @Transactional
    public void purgeExpired() {
        LocalDateTime expiredBefore = LocalDateTime.now(ZoneOffset.UTC).minusDays(FinanceSupport.RECYCLE_RETENTION_DAYS);
        int purged = 0;
        try {
            List<Long> ids = transactions.expiredIds(expiredBefore, BATCH_SIZE);
            while (!ids.isEmpty()) {
                transactions.deleteEntries(ids);
                purged += transactions.deleteByIds(ids);
                ids = transactions.expiredIds(expiredBefore, BATCH_SIZE);
            }
            if (purged > 0) log.info("[记账] 回收站清理完成 purgedCount={}", purged);
        } catch (RuntimeException failure) {
            log.error("[记账] 回收站清理失败 purgedCount={} reason={}", purged, failure.getClass().getSimpleName());
            throw failure;
        }
    }
}

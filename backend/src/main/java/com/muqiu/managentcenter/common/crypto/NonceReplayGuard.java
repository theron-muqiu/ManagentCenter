package com.muqiu.managentcenter.common.crypto;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.time.Clock;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 单实例判重；容量不足时拒绝新请求，不能提前逐出仍有效的 nonce。 */
@Component
public class NonceReplayGuard {
    private static final long WINDOW_MS = 60_000;
    private final Clock clock;
    private final int maxEntries;
    private final Map<UUID, Long> accepted = new HashMap<>();
    private final PriorityQueue<Expiry> expiry = new PriorityQueue<>(Comparator.comparingLong(Expiry::clearAt));
    private long highWaterNow = 0;

    /** 容器注入容量，生产使用 UTC 时钟。 */
    @Autowired
    public NonceReplayGuard(@Value("${api.crypto.replay-max-entries:10000}") int maxEntries) {
        this(Clock.systemUTC(), maxEntries);
    }

    /** 注入可控时钟以验证精确边界及回拨。 */
    NonceReplayGuard(Clock clock, int maxEntries) {
        if (maxEntries <= 0) throw new IllegalArgumentException("报文判重容量必须为正数");
        this.clock = clock;
        this.maxEntries = maxEntries;
    }

    /** 在 RSA 运算前检查窗口，但不消耗 nonce。 */
    synchronized void checkWindow(long timestamp) {
        highWaterNow = Math.max(highWaterNow, clock.millis());
        if (timestamp < 0 || timestamp > Long.MAX_VALUE - WINDOW_MS - 1
                || Math.abs(timestamp - highWaterNow) > WINDOW_MS) {
            throw new ApiException(ErrorCode.INVALID_INPUT);
        }
    }

    /** GCM 验证后在同一临界区重验、清理、判重并插入。 */
    synchronized void claim(UUID nonce, long timestamp) {
        checkWindow(timestamp);
        while (!expiry.isEmpty() && expiry.peek().clearAt() <= highWaterNow) {
            accepted.remove(expiry.remove().nonce());
        }
        if (accepted.containsKey(nonce)) throw new ApiException(ErrorCode.ENCRYPTED_REQUEST_REPLAY);
        if (accepted.size() >= maxEntries) throw new ApiException(ErrorCode.ENCRYPTED_REQUEST_CAPACITY);
        long clearAt = timestamp + WINDOW_MS + 1;
        accepted.put(nonce, clearAt);
        expiry.add(new Expiry(clearAt, nonce));
    }

    /** 数据仅用于判重，不保存任何请求载荷。 */
    private record Expiry(/** 清理时刻，毫秒。 */ long clearAt, /** 已受理的标识。 */ UUID nonce) {}
}

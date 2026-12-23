package com.muqiu.managentcenter.common.crypto;

import static org.junit.jupiter.api.Assertions.*;

import com.muqiu.managentcenter.common.ApiException;
import com.muqiu.managentcenter.common.ErrorCode;
import java.time.Clock;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import org.junit.jupiter.api.Test;

class NonceReplayGuardTest {
    /** 用时钟模拟边界、有效期内容量耗尽及回拨。 */
    @Test
    void retainsFutureNonceUntilInclusiveExpiryAndRejectsClockRollback() {
        Clock clock = org.mockito.Mockito.mock(Clock.class);
        org.mockito.Mockito.when(clock.millis()).thenReturn(100_000L);
        var guard = new NonceReplayGuard(clock, 1);
        assertDoesNotThrow(() -> guard.checkWindow(40_000));
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ApiException.class, () -> guard.checkWindow(39_999)).error());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ApiException.class, () -> guard.checkWindow(160_001)).error());
        UUID nonce = UUID.randomUUID();
        guard.claim(nonce, 160_000);
        org.mockito.Mockito.when(clock.millis()).thenReturn(220_000L);
        assertEquals(ErrorCode.ENCRYPTED_REQUEST_REPLAY, assertThrows(ApiException.class, () -> guard.claim(nonce, 160_000)).error());
        assertEquals(ErrorCode.ENCRYPTED_REQUEST_CAPACITY,
                assertThrows(ApiException.class, () -> guard.claim(UUID.randomUUID(), 220_000)).error());
        org.mockito.Mockito.when(clock.millis()).thenReturn(220_001L, 219_999L);
        guard.claim(UUID.randomUUID(), 220_001);
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ApiException.class, () -> guard.claim(nonce, 160_000)).error());
        assertEquals(ErrorCode.INVALID_INPUT, assertThrows(ApiException.class, () -> guard.checkWindow(Long.MAX_VALUE)).error());
    }

    /** 同一 nonce 并发到达，最多一份进入绑定阶段。 */
    @Test
    void admitsOnlyOneConcurrentClaim() throws Exception {
        var guard = new NonceReplayGuard(Clock.fixed(java.time.Instant.ofEpochMilli(100_000), java.time.ZoneOffset.UTC), 8);
        UUID nonce = UUID.randomUUID();
        var start = new CountDownLatch(1);
        try (var pool = Executors.newFixedThreadPool(8)) {
            var attempts = new java.util.ArrayList<java.util.concurrent.Future<Boolean>>();
            for (int i = 0; i < 8; i++) attempts.add(pool.submit(() -> {
                start.await();
                try { guard.claim(nonce, 100_000); return true; }
                catch (ApiException exception) { assertEquals(ErrorCode.ENCRYPTED_REQUEST_REPLAY, exception.error()); return false; }
            }));
            start.countDown();
            int accepted = 0;
            for (var attempt : attempts) if (attempt.get()) accepted++;
            assertEquals(1, accepted);
        }
    }
}

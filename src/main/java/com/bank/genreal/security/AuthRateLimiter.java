package com.bank.genreal.security;

import com.bank.genreal.exception.BankException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import java.time.Clock;
import java.util.HashMap;
import java.util.Map;

/** Limits authentication requests per source IP in one application process. */
@Component
public class AuthRateLimiter implements HandlerInterceptor {
    private final Clock clock;
    private final Map<String, Integer> attempts = new HashMap<>();
    private long window;

    /** Uses the supplied clock to delimit per-IP rate-limit windows. */
    public AuthRateLimiter(Clock clock) {
        this.clock = clock;
    }

    /** Counts authentication requests per source IP in the current one-minute window. */
    @Override
    public synchronized boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        long minute = clock.millis() / 60_000;
        if (window != minute) {
            window = minute;
            attempts.clear();
        }
        int count = attempts.merge(request.getRemoteAddr(), 1, Integer::sum);
        BankException.require(count <= 60, BankException.Code.RATE_LIMIT);
        return true;
    }
}

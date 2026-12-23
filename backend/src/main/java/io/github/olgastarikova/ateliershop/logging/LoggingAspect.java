package io.github.olgastarikova.ateliershop.logging;

import io.github.olgastarikova.ateliershop.exception.AppException;
import lombok.extern.slf4j.Slf4j;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.springframework.stereotype.Component;

/**
 * Logs public methods of service classes.
 * Arguments and results are never logged: they may contain passwords, tokens
 * and personal data (GDPR).
 */
@Slf4j
@Aspect
@Component
public class LoggingAspect {

    @Around("within(io.github.olgastarikova.ateliershop..service..*) && execution(public * *(..))")
    public Object logServiceCall(ProceedingJoinPoint joinPoint) throws Throwable {
        String method = joinPoint.getSignature().toShortString();
        log.debug("Enter {}", method);
        long start = System.nanoTime();
        try {
            Object result = joinPoint.proceed();
            log.debug("Exit {} ({} ms)", method, (System.nanoTime() - start) / 1_000_000);
            return result;
        } catch (AppException ex) {
            log.warn("{} failed: {}", method, ex.getMessage());
            throw ex;
        } catch (Throwable ex) {
            // the stack trace is logged once, by GlobalExceptionHandler
            log.error("{} failed: {}", method, ex.toString());
            throw ex;
        }
    }
}

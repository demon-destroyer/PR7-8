package app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.util.concurrent.Callable;

public class RetryExecutor {
    private static final Logger log = LoggerFactory.getLogger(RetryExecutor.class);

    public static <T> T execute(Callable<T> action, int maxAttempts, long delayMs) throws Exception {
        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            try {
                log.info("Спроба виконання {}/{}", attempt, maxAttempts);
                return action.call();
            } catch (OrderProcessingException e) {
                log.warn("Помилка на спробі {}/{} [code={}, data={}]: {}",
                        attempt, maxAttempts, e.getErrorCode(), e.getContextData(), e.getMessage());

                if (attempt == maxAttempts) {
                    log.error("Вичерпано всі {} спроб. Операція завершилась невдачею.", maxAttempts);
                    throw e;
                }

                // Пауза перед наступною спробою
                try {
                    Thread.sleep(delayMs);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw new RuntimeException("Потік перервано під час очікування retry", ie);
                }
            }
        }
        throw new IllegalStateException("Недосяжний стан retry");
    }
}

package app;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

public class Main {
    private static final Logger log = LoggerFactory.getLogger(Main.class);
    private static final AtomicInteger serverCalls = new AtomicInteger(0);

    public static void main(String[] args) throws IOException {
        Path tempFile = Files.createTempFile("order-", ".txt");
        Files.writeString(tempFile, "ORDER-101;250.0\nORDER-102;-50.0");

        // 1. Успішний сценарій (із тимчасовим збоєм, який долає retry)
        processOrderFile(tempFile);

        // 2. Checked-виключення (файл не існує)
        processOrderFile(Path.of("missing_file.txt"));

        Files.deleteIfExists(tempFile);
    }

    private static void processOrderFile(Path filePath) {
        // Кореляційний ID для відстеження всіх логів одного запиту
        String correlationId = UUID.randomUUID().toString().substring(0, 8);
        MDC.put("correlationId", correlationId);

        try (BufferedReader reader = Files.newBufferedReader(filePath)) {
            log.info("Початок обробки файлу: {}", filePath.getFileName());
            String line;

            while ((line = reader.readLine()) != null) {
                try {
                    processLine(line);
                } catch (IllegalArgumentException e) {
                    // Неперевірюване (unchecked) виключення: некоректні дані
                    log.error("Помилка валідації даних: {}", e.getMessage());
                    System.out.println("Повідомлення користувачу: Некоректний формат замовлення (" + e.getMessage() + ")");
                } catch (OrderProcessingException e) {
                    // Власне перевірюване (checked) виключення
                    log.error("Критична помилка обробки [code={}, data={}]", e.getErrorCode(), e.getContextData(), e);
                    System.out.println("Повідомлення користувачу: Сервіс тимчасово недоступний. Код помилки: " + e.getErrorCode());
                } catch (Exception e) {
                    log.error("Непередбачена помилка", e);
                    System.out.println("Повідомлення користувачу: Внутрішня помилка системи.");
                }
            }
        } catch (IOException e) {
            // Перевірюване (checked) виключення під час роботи з файлом
            log.error("Помилка читання файлу {}", filePath, e);
            System.out.println("Повідомлення користувачу: Не вдалося відкрити файл із замовленнями.");
        } finally {
            MDC.clear(); // Обов'язкове очищення контексту потоку
        }
    }

    private static void processLine(String line) throws Exception {
        String[] parts = line.split(";");
        if (parts.length != 2) {
            throw new IllegalArgumentException("Очікується формат ID;СУМА");
        }

        String orderId = parts[0];
        double amount = Double.parseDouble(parts[1]);
        if (amount <= 0) {
            throw new IllegalArgumentException("Сума має бути більшою за 0 для " + orderId);
        }

        String result = RetryExecutor.execute(() -> sendToExternalService(orderId, amount), 3, 500);
        log.info("Успішно оброблено: {}", result);
    }

    private static String sendToExternalService(String orderId, double amount) throws OrderProcessingException {
        // Імітація тимчасового збою на перших двох викликах
        if (serverCalls.incrementAndGet() < 3) {
            throw new OrderProcessingException(
                    "Таймаут з'єднання з платіжним шлюзом",
                    "ERR_GATEWAY_TIMEOUT",
                    Map.of("orderId", orderId, "amount", amount)
            );
        }
        return "Замовлення " + orderId + " підтверджено на суму " + amount;
    }
}

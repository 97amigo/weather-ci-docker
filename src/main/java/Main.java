import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.Strictness;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.Scanner;

public class Main {
    private static final Gson GSON = new GsonBuilder().setStrictness(Strictness.STRICT).create();

    static final String DEMO_FORECAST = """
            {
              "fact": {"temp": -1.5},
              "forecasts": [
                {"parts": {"day": {"temp_avg": -3}}},
                {"parts": {"day": {"temp_avg": 0}}},
                {"parts": {"day": {"temp_avg": 5}}}
              ]
            }
            """;

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--demo")) {
            System.out.println("Пример прогноза без запроса к Яндексу:");
            printForecast(DEMO_FORECAST, 3);
            return;
        }

        try (Scanner input = new Scanner(System.in, StandardCharsets.UTF_8);
             HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build()) {
            String key = readKey(input);
            double lat = readCoordinate(input, "Широта (lat, от -90 до 90): ", -90, 90);
            double lon = readCoordinate(input, "Долгота (lon, от -180 до 180): ", -180, 180);
            int limit = readLimit(input);
            String url = "https://api.weather.yandex.ru/v2/forecast?lat=" + lat + "&lon=" + lon + "&limit=" + limit;

            while (true) {
                HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                        .header("X-Yandex-Weather-Key", key)
                        .timeout(Duration.ofSeconds(30))
                        .GET()
                        .build();
                HttpResponse<String> response = client.send(request,
                        HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
                String json = response.body();

                System.out.println("\nПолный ответ сервиса:");
                System.out.print(json);
                System.out.println();
                if (response.statusCode() == 401 || response.statusCode() == 403) {
                    System.err.println("Ключ не принят или не имеет доступа к REST v2. Введите другой ключ.");
                    key = readKey(input);
                    continue;
                }
                if (response.statusCode() != 200) {
                    System.err.println("Ошибка HTTP: " + response.statusCode());
                    return;
                }

                printForecast(json, limit);
                return;
            }
        } catch (NoSuchElementException e) {
            System.err.println("Ввод завершён. Программа остановлена.");
        } catch (IOException e) {
            System.err.println("Не удалось получить ответ сервиса. Проверьте подключение к сети.");
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            System.err.println("Запрос прерван.");
        } catch (JsonParseException e) {
            System.err.println("Сервис вернул некорректный JSON.");
        } catch (IllegalArgumentException e) {
            System.err.println("Ошибка данных: " + e.getMessage());
        }
    }

    private static void printForecast(String json, int limit) {
        JsonObject weather = GSON.fromJson(json, JsonObject.class);
        if (weather == null) {
            throw new IllegalArgumentException("Получен пустой ответ сервиса.");
        }
        double current = temperature(weather, "fact", "temp");
        System.out.println("Текущая температура: " + current + " °C");
        double average = averageTemperature(weather, limit);
        System.out.printf(Locale.ROOT, "Средняя дневная температура за %d сут.: %.2f °C%n", limit, average);
    }

    static String readKey(Scanner input) {
        while (true) {
            String key = readLine(input, "API-ключ Яндекс Погоды: ");
            if (!key.isEmpty() && key.chars().allMatch(c -> c > 32 && c < 127)) {
                return key;
            }
            System.out.println("Введите непустой ключ без пробелов и кириллицы.");
        }
    }

    static double readCoordinate(Scanner input, String prompt, double minimum, double maximum) {
        while (true) {
            String text = readLine(input, prompt).replace(',', '.');
            try {
                double value = Double.parseDouble(text);
                if (Double.isFinite(value) && value >= minimum && value <= maximum) {
                    return value;
                }
            } catch (NumberFormatException e) {
                // После ошибки повторяем ввод этой координаты.
            }
            System.out.printf(Locale.ROOT, "Введите число от %.0f до %.0f.%n", minimum, maximum);
        }
    }

    static int readLimit(Scanner input) {
        while (true) {
            String text = readLine(input, "Количество суток (limit): ");
            try {
                int limit = Integer.parseInt(text);
                if (limit > 0) {
                    return limit;
                }
            } catch (NumberFormatException e) {
                // Дробные числа и слишком большие значения не подходят для limit.
            }
            System.out.println("Введите положительное целое количество суток.");
        }
    }

    private static String readLine(Scanner input, String prompt) {
        System.out.print(prompt);
        System.out.flush();
        return input.nextLine().trim();
    }

    static double temperature(JsonElement value, String... path) {
        for (String field : path) {
            if (value == null || !value.isJsonObject()) {
                throw new IllegalArgumentException("Некорректная структура ответа сервиса.");
            }
            value = value.getAsJsonObject().get(field);
        }
        if (value == null || !value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException("Нет числового поля " + String.join(".", path));
        }
        double result = value.getAsDouble();
        if (!Double.isFinite(result)) {
            throw new IllegalArgumentException("Некорректная температура в ответе сервиса.");
        }
        return result;
    }

    static double averageTemperature(JsonObject weather, int limit) {
        JsonElement value = weather.get("forecasts");
        if (limit <= 0 || value == null || !value.isJsonArray()) {
            throw new IllegalArgumentException("Некорректный прогноз или limit.");
        }
        JsonArray forecasts = value.getAsJsonArray();
        if (forecasts.size() < limit) {
            throw new IllegalArgumentException("В ответе меньше суток, чем запрошено.");
        }
        double sum = 0;
        for (int i = 0; i < limit; i++) {
            sum += temperature(forecasts.get(i), "parts", "day", "temp_avg");
        }
        double average = sum / limit;
        if (!Double.isFinite(average)) {
            throw new IllegalArgumentException("Не удалось вычислить среднюю температуру.");
        }
        return average;
    }
}

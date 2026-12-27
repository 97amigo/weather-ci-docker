import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.util.Scanner;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MainTest {
    private final JsonObject weather = JsonParser.parseString("""
            {
              "fact": {"temp": -1.5},
              "forecasts": [
                {"parts": {"day": {"temp_avg": -3}}},
                {"parts": {"day": {"temp_avg": 0}}},
                {"parts": {"day": {"temp_avg": 5}}}
              ]
            }
            """).getAsJsonObject();

    @Test
    void readsCurrentTemperature() {
        assertEquals(-1.5, Main.temperature(weather, "fact", "temp"));
    }

    @Test
    void averagesOnlyRequestedDays() {
        assertEquals(-1.5, Main.averageTemperature(weather, 2));
        assertEquals(2.0 / 3, Main.averageTemperature(weather, 3), 1e-9);
    }

    @Test
    void rejectsShortForecast() {
        assertThrows(IllegalArgumentException.class, () -> Main.averageTemperature(weather, 4));
    }

    @Test
    void rejectsNonNumericTemperature() {
        weather.getAsJsonObject("fact").addProperty("temp", "unknown");
        assertThrows(IllegalArgumentException.class, () -> Main.temperature(weather, "fact", "temp"));
    }

    @Test
    void retriesInvalidLatitudeAndAcceptsDecimalComma() {
        try (Scanner input = new Scanner("NaN\n91\n55,75\n")) {
            assertEquals(55.75, Main.readCoordinate(input, "", -90, 90));
        }
    }

    @Test
    void retriesUntilLimitIsPositiveInteger() {
        try (Scanner input = new Scanner("0\n-1\n2.5\n3\n")) {
            assertEquals(3, Main.readLimit(input));
        }
    }
}

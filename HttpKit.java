import com.sun.net.httpserver.HttpExchange;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Общие HTTP-утилиты: разбор формы, cookie сессии, отправка ответов.
 * Вынесено из Main, чтобы обработчики маршрутов оставались короткими.
 */
public final class HttpKit {
    public static final String SESSION_COOKIE = "session";
    private static final int MAX_BODY_BYTES = 64 * 1024;

    private HttpKit() {}

    public static boolean isPost(HttpExchange exchange) {
        return "POST".equalsIgnoreCase(exchange.getRequestMethod());
    }

    public static boolean isGet(HttpExchange exchange) {
        return "GET".equalsIgnoreCase(exchange.getRequestMethod());
    }

    /** Разбирает тело application/x-www-form-urlencoded в карту параметров. */
    public static Map<String, String> form(HttpExchange exchange) throws IOException {
        byte[] bytes = exchange.getRequestBody().readAllBytes();
        Map<String, String> params = new HashMap<>();
        if (bytes.length == 0) return params;
        if (bytes.length > MAX_BODY_BYTES) {
            throw new IllegalArgumentException("Слишком большой запрос");
        }
        String body = new String(bytes, StandardCharsets.UTF_8);
        for (String pair : body.split("&")) {
            if (pair.isEmpty()) continue;
            int eq = pair.indexOf('=');
            String rawKey = eq >= 0 ? pair.substring(0, eq) : pair;
            String rawValue = eq >= 0 ? pair.substring(eq + 1) : "";
            params.put(decode(rawKey), decode(rawValue));
        }
        return params;
    }

    private static String decode(String value) {
        try {
            return URLDecoder.decode(value, StandardCharsets.UTF_8);
        } catch (IllegalArgumentException e) {
            return value;
        }
    }

    public static String sessionToken(HttpExchange exchange) {
        List<String> headers = exchange.getRequestHeaders().get("Cookie");
        if (headers == null) return null;
        for (String header : headers) {
            for (String part : header.split(";")) {
                int eq = part.indexOf('=');
                if (eq > 0 && SESSION_COOKIE.equals(part.substring(0, eq).trim())) {
                    return part.substring(eq + 1).trim();
                }
            }
        }
        return null;
    }

    public static void setSessionCookie(HttpExchange exchange, String token) {
        String value = (token == null || token.isEmpty())
            ? SESSION_COOKIE + "=; Path=/; HttpOnly; SameSite=Lax; Max-Age=0"
            : SESSION_COOKIE + "=" + token + "; Path=/; HttpOnly; SameSite=Lax";
        exchange.getResponseHeaders().add("Set-Cookie", value);
    }

    public static void json(HttpExchange exchange, int code, String body) throws IOException {
        send(exchange, code, "application/json; charset=UTF-8",
            body.getBytes(StandardCharsets.UTF_8));
    }

    public static void text(HttpExchange exchange, int code, String body) throws IOException {
        send(exchange, code, "text/plain; charset=UTF-8",
            body.getBytes(StandardCharsets.UTF_8));
    }

    public static void send(HttpExchange exchange, int code, String contentType, byte[] data)
            throws IOException {
        exchange.getResponseHeaders().set("Content-Type", contentType);
        exchange.getResponseHeaders().set("X-Content-Type-Options", "nosniff");
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if (code == 204 || code == 304 || data.length == 0) {
            // для ответов без тела длина должна быть -1, иначе сервер пишет предупреждение в лог
            exchange.sendResponseHeaders(code, -1);
            exchange.close();
            return;
        }
        exchange.sendResponseHeaders(code, data.length);
        try (OutputStream out = exchange.getResponseBody()) {
            out.write(data);
        }
    }
}

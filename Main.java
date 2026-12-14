import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;

/**
 * HTTP-сервер TechStore: статика (index.html) и REST-API.
 *
 * Маршруты:
 *   POST /api/login | /api/register | /api/logout
 *   GET  /api/me | /api/data
 *   POST /api/product/add | update | delete      (только админ)
 *   POST /api/pickup/add  | update | delete      (только админ)
 *   POST /api/checkout
 */
public class Main {
    private static final int DEFAULT_PORT = 8081;
    private static final long SESSION_TTL_MS = 12L * 60 * 60 * 1000;

    private static final ShopService shop = ShopService.get();
    private static final Map<String, Session> sessions = new ConcurrentHashMap<>();

    private static volatile byte[] indexHtml = new byte[0];
    private static volatile FileTime indexStamp = FileTime.fromMillis(0);

    private static final class Session {
        final User user;
        final long created;

        Session(User user) {
            this.user = user;
            this.created = System.currentTimeMillis();
        }

        boolean expired() {
            return System.currentTimeMillis() - created > SESSION_TTL_MS;
        }
    }

    @FunctionalInterface
    private interface Handler {
        void handle(HttpExchange exchange) throws Exception;
    }

    public static void main(String[] args) throws IOException {
        shop.load();
        int port = resolvePort(args);

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.setExecutor(Executors.newFixedThreadPool(8));

        // статика
        server.createContext("/", Main::handleStatic);

        // сессии и данные
        server.createContext("/api/me", route(Main::handleMe));
        server.createContext("/api/login", route(Main::handleLogin));
        server.createContext("/api/register", route(Main::handleRegister));
        server.createContext("/api/logout", route(Main::handleLogout));
        server.createContext("/api/data", route(Main::handleData));

        // товары (админ)
        server.createContext("/api/product/add", route(Main::handleProductAdd));
        server.createContext("/api/product/update", route(Main::handleProductUpdate));
        server.createContext("/api/product/delete", route(Main::handleProductDelete));

        // пункты выдачи (админ)
        server.createContext("/api/pickup/add", route(Main::handlePickupAdd));
        server.createContext("/api/pickup/update", route(Main::handlePickupUpdate));
        server.createContext("/api/pickup/delete", route(Main::handlePickupDelete));

        // оформление заказа
        server.createContext("/api/checkout", route(Main::handleCheckout));

        Runtime.getRuntime().addShutdownHook(new Thread(() -> {
            try {
                shop.saveAll();
            } catch (RuntimeException ignored) {
                // данные уже сохранены после каждой операции
            }
        }));

        server.start();
        System.out.println("TechStore запущен: http://localhost:" + port);
        System.out.println("Админ:     admin / admin");
        System.out.println("Покупатель: user / user");
    }

    private static int resolvePort(String[] args) {
        String value = args.length > 0 ? args[0] : System.getenv("PORT");
        if (value == null || value.isBlank()) return DEFAULT_PORT;
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return DEFAULT_PORT;
        }
    }

    /** Оборачивает обработчик: ошибки превращаются в JSON, сервер не падает. */
    private static com.sun.net.httpserver.HttpHandler route(Handler handler) {
        return exchange -> {
            try {
                handler.handle(exchange);
            } catch (IllegalArgumentException e) {
                sendSafe(exchange, 400, Json.error(message(e)));
            } catch (Exception e) {
                System.err.println("Ошибка в " + exchange.getRequestURI().getPath() + ": " + e);
                sendSafe(exchange, 500, Json.error("Внутренняя ошибка сервера"));
            } finally {
                exchange.close();
            }
        };
    }

    private static String message(Exception e) {
        String m = e.getMessage();
        return (m == null || m.isBlank()) ? "Некорректный запрос" : m;
    }

    private static void sendSafe(HttpExchange exchange, int code, String body) {
        try {
            HttpKit.json(exchange, code, body);
        } catch (IOException ignored) {
            // соединение уже закрыто клиентом
        }
    }

    // ───────────── статика ─────────────

    private static void handleStatic(HttpExchange exchange) throws IOException {
        try {
            String path = exchange.getRequestURI().getPath();
            if ("/favicon.ico".equals(path)) {
                HttpKit.send(exchange, 204, "image/x-icon", new byte[0]);
                return;
            }
            if (!"/".equals(path) && !"/index.html".equals(path)) {
                HttpKit.text(exchange, 404, "Страница не найдена");
                return;
            }
            if (!HttpKit.isGet(exchange)) {
                HttpKit.text(exchange, 405, "Метод не поддерживается");
                return;
            }
            reloadIndexIfChanged();
            HttpKit.send(exchange, 200, "text/html; charset=UTF-8", indexHtml);
        } finally {
            exchange.close();
        }
    }

    /** index.html перечитывается с диска при изменении — правки видны без перезапуска. */
    private static void reloadIndexIfChanged() throws IOException {
        Path path = Path.of("index.html");
        if (!Files.exists(path)) {
            if (indexHtml.length == 0) {
                indexHtml = "<h1>index.html не найден</h1><p>Положите файл рядом с программой.</p>"
                    .getBytes(StandardCharsets.UTF_8);
            }
            return;
        }
        FileTime stamp = Files.getLastModifiedTime(path);
        if (!stamp.equals(indexStamp) || indexHtml.length == 0) {
            indexHtml = Files.readAllBytes(path);
            indexStamp = stamp;
        }
    }

    // ───────────── сессии ─────────────

    private static void handleMe(HttpExchange exchange) throws IOException {
        User user = currentUser(exchange);
        if (user == null) {
            HttpKit.json(exchange, 401, Json.error("Требуется вход"));
            return;
        }
        HttpKit.json(exchange, 200, userJson(user));
    }

    private static void handleLogin(HttpExchange exchange) throws IOException {
        requirePost(exchange);
        Map<String, String> params = HttpKit.form(exchange);
        User user = shop.login(params.get("username"), params.get("password"));
        if (user == null) {
            HttpKit.json(exchange, 401, Json.error("Неверный логин или пароль"));
            return;
        }
        HttpKit.json(exchange, 200, startSession(exchange, user));
    }

    private static void handleRegister(HttpExchange exchange) throws IOException {
        requirePost(exchange);
        Map<String, String> params = HttpKit.form(exchange);
        User user = shop.register(params.get("username"), params.get("password"));
        HttpKit.json(exchange, 200, startSession(exchange, user));
    }

    private static void handleLogout(HttpExchange exchange) throws IOException {
        String token = HttpKit.sessionToken(exchange);
        if (token != null) sessions.remove(token);
        HttpKit.setSessionCookie(exchange, null);
        HttpKit.json(exchange, 200, Json.ok());
    }

    private static String startSession(HttpExchange exchange, User user) {
        cleanupSessions();
        String token = UUID.randomUUID().toString();
        sessions.put(token, new Session(user));
        HttpKit.setSessionCookie(exchange, token);
        return userJson(user);
    }

    private static void cleanupSessions() {
        sessions.entrySet().removeIf(e -> e.getValue().expired());
    }

    private static User currentUser(HttpExchange exchange) {
        String token = HttpKit.sessionToken(exchange);
        if (token == null) return null;
        Session session = sessions.get(token);
        if (session == null) return null;
        if (session.expired()) {
            sessions.remove(token);
            return null;
        }
        return session.user;
    }

    private static String userJson(User user) {
        return Json.obj()
            .put("ok", true)
            .put("username", user.getUsername())
            .put("role", user.getRole())
            .put("admin", user.isAdmin())
            .endObject()
            .toString();
    }

    private static void requirePost(HttpExchange exchange) {
        if (!HttpKit.isPost(exchange)) {
            throw new IllegalArgumentException("Метод не поддерживается");
        }
    }

    /** Проверка прав администратора; при отказе ответ уже отправлен. */
    private static boolean requireAdmin(HttpExchange exchange) throws IOException {
        User user = currentUser(exchange);
        if (user == null) {
            HttpKit.json(exchange, 401, Json.error("Сначала войдите в аккаунт"));
            return false;
        }
        if (!user.isAdmin()) {
            HttpKit.json(exchange, 403, Json.error("Действие доступно только администратору"));
            return false;
        }
        requirePost(exchange);
        return true;
    }

    // ───────────── данные ─────────────

    private static void handleData(HttpExchange exchange) throws IOException {
        User user = currentUser(exchange);
        if (user == null) {
            HttpKit.json(exchange, 401, Json.error("Требуется вход"));
            return;
        }
        Store store = shop.store();
        boolean admin = user.isAdmin();

        Json json = Json.obj().put("ok", true);

        json.beginArray("products");
        for (Product p : store.getProducts()) {
            json.entry()
                .put("id", p.getId())
                .put("name", p.getName())
                .putMoney("price", p.getPrice())
                .put("quantity", p.getQuantity())
                .put("category", p.getCategory())
                .endObject();
        }
        json.endArray();

        json.beginArray("pickups");
        for (PickupPoint pp : store.getPickupPoints()) {
            json.entry()
                .put("id", pp.getId())
                .put("name", pp.getName())
                .put("address", pp.getAddress())
                .put("hours", pp.getWorkHours())
                .put("lat", pp.getLat())
                .put("lon", pp.getLon())
                .endObject();
        }
        json.endArray();

        json.beginArray("orders");
        {
            // админ видит все заказы, покупатель — только свои
            for (Order o : store.getOrders()) {
                if (!admin && !o.getCustomer().equalsIgnoreCase(user.getUsername())) continue;
                json.entry()
                    .put("id", o.getId())
                    .put("date", o.getDateText())
                    .put("customer", o.getCustomer())
                    .put("items", o.getItemsText())
                    .put("pickup", o.getPickupText())
                    .put("payment", o.getPaymentText())
                    .putMoney("total", o.getTotal())
                    .endObject();
            }
        }
        json.endArray();

        Store.Stats stats = store.getStats();
        json.object("stats");
        if (admin) {
            json.put("ordersCount", stats.ordersCount())
                .put("itemsSold", stats.itemsSold())
                .putMoney("revenue", stats.revenue())
                .put("pickupPointsCount", stats.pickupPointsCount())
                .put("lowStockCount", stats.lowStockCount());
        } else {
            json.put("ordersCount", 0).put("itemsSold", 0).putMoney("revenue", 0)
                .put("pickupPointsCount", stats.pickupPointsCount())
                .put("lowStockCount", 0);
        }
        json.endObject();

        HttpKit.json(exchange, 200, json.endObject().toString());
    }

    // ───────────── товары ─────────────

    private static void handleProductAdd(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        Product created = shop.store().addProduct(
            params.get("name"),
            parseDouble(params.get("price"), "цена"),
            parseInt(params.get("quantity"), "количество"),
            params.get("category"));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.obj()
            .put("ok", true).put("id", created.getId()).endObject().toString());
    }

    private static void handleProductUpdate(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        int id = parseInt(params.get("id"), "id товара");
        shop.store().updateProduct(id, params.get("field"), params.get("value"));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.ok());
    }

    private static void handleProductDelete(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        shop.store().removeProduct(parseInt(params.get("id"), "id товара"));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.ok());
    }

    // ───────────── пункты выдачи ─────────────

    private static void handlePickupAdd(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        PickupPoint point = shop.store().addPickupPoint(
            params.get("name"),
            params.get("address"),
            params.get("hours"),
            parseCoord(params.get("lat"), "широта", 90),
            parseCoord(params.get("lon"), "долгота", 180));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.obj()
            .put("ok", true).put("id", point.getId()).endObject().toString());
    }

    private static void handlePickupUpdate(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        shop.store().updatePickupPoint(
            parseInt(params.get("id"), "id пункта выдачи"),
            params.get("name"),
            params.get("address"),
            params.get("hours"),
            parseCoord(params.get("lat"), "широта", 90),
            parseCoord(params.get("lon"), "долгота", 180));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.ok());
    }

    private static void handlePickupDelete(HttpExchange exchange) throws IOException {
        if (!requireAdmin(exchange)) return;
        Map<String, String> params = HttpKit.form(exchange);
        shop.store().removePickupPoint(parseInt(params.get("id"), "id пункта выдачи"));
        shop.saveAll();
        HttpKit.json(exchange, 200, Json.ok());
    }

    // ───────────── оформление заказа ─────────────

    private static void handleCheckout(HttpExchange exchange) throws IOException {
        User user = currentUser(exchange);
        if (user == null) {
            HttpKit.json(exchange, 401, Json.error("Сначала войдите в аккаунт"));
            return;
        }
        requirePost(exchange);
        Map<String, String> params = HttpKit.form(exchange);

        Map<Integer, Integer> cart = parseCart(params.get("items"));
        int pickupId = parseInt(params.get("pickupId"), "пункт выдачи");

        // Проверка реквизитов на сервере: клиентским проверкам не доверяем.
        PaymentValidator.Result payment = PaymentValidator.validate(
            params.get("method"),
            params.get("card"),
            params.get("expiry"),
            params.get("cvc"),
            params.get("phone"),
            params.get("recipient"));

        Order order = shop.store().checkout(cart, user.getUsername(), pickupId,
            payment.describe(), "");
        shop.saveAll();

        HttpKit.json(exchange, 200, Json.obj()
            .put("ok", true)
            .put("orderId", order.getId())
            .putMoney("total", order.getTotal())
            .put("pickup", order.getPickupText())
            .put("payment", order.getPaymentText())
            .put("items", order.getItemsText())
            .endObject()
            .toString());
    }

    /** «1:2;5:1» → {1=2, 5=1} с проверкой корректности. */
    private static Map<Integer, Integer> parseCart(String raw) {
        Map<Integer, Integer> cart = new LinkedHashMap<>();
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("Корзина пуста");
        }
        String[] entries = raw.split(";");
        if (entries.length > 100) throw new IllegalArgumentException("Слишком много позиций в корзине");
        for (String entry : entries) {
            String[] pair = entry.split(":");
            if (pair.length != 2) throw new IllegalArgumentException("Некорректный формат корзины");
            try {
                int id = Integer.parseInt(pair[0].trim());
                int qty = Integer.parseInt(pair[1].trim());
                if (qty <= 0) throw new IllegalArgumentException("Некорректное количество товара");
                cart.merge(id, qty, Integer::sum);
            } catch (NumberFormatException e) {
                throw new IllegalArgumentException("Некорректный формат корзины");
            }
        }
        return cart;
    }

    private static int parseInt(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Не указано поле: " + fieldName);
        }
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некорректное значение поля: " + fieldName);
        }
    }

    private static double parseDouble(String value, String fieldName) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("Не указано поле: " + fieldName);
        }
        try {
            return Double.parseDouble(value.trim().replace(',', '.'));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некорректное значение поля: " + fieldName);
        }
    }

    private static double parseCoord(String value, String fieldName, double limit) {
        double coord = parseDouble(value, fieldName);
        if (Math.abs(coord) > limit) {
            throw new IllegalArgumentException("Некорректная " + fieldName);
        }
        return coord;
    }

}

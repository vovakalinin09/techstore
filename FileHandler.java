import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Хранилище данных в текстовых файлах.
 *
 * Оптимизации по сравнению с первой версией:
 *  • запись атомарная (temp-файл + move), файл не портится при сбое;
 *  • битые строки пропускаются, а не роняют загрузку;
 *  • дата заказа сохраняется и восстанавливается (раньше терялась);
 *  • служебные символы разделителя вычищаются при записи.
 */
public class FileHandler {
    private static final String PRODUCTS = "products.txt";
    private static final String ORDERS = "orders.txt";
    private static final String USERS = "users.txt";
    private static final String PICKUPS = "pickups.txt";

    private final Path baseDir;

    public FileHandler() {
        this(Path.of("."));
    }

    public FileHandler(Path baseDir) {
        this.baseDir = baseDir;
    }

    // ───────────── товары ─────────────

    public void saveProducts(List<Product> products) {
        List<String> lines = new ArrayList<>(products.size());
        for (Product p : products) {
            lines.add(p.getId() + "|" + clean(p.getName()) + "|" + p.getPrice() + "|"
                + p.getQuantity() + "|" + clean(p.getCategory()));
        }
        writeLines(PRODUCTS, lines);
    }

    public List<Product> loadProducts() {
        List<Product> products = new ArrayList<>();
        for (String line : readLines(PRODUCTS)) {
            String[] p = line.split("\\|", -1);
            if (p.length < 5) continue;
            try {
                products.add(new Product(Integer.parseInt(p[0].trim()), p[1],
                    Double.parseDouble(p[2].trim()), Integer.parseInt(p[3].trim()), p[4]));
            } catch (NumberFormatException ignored) {
                // повреждённая строка — пропускаем, остальные данные сохраняются
            }
        }
        return products;
    }

    // ───────────── заказы ─────────────

    public void saveOrders(List<Order> orders) {
        List<String> lines = new ArrayList<>();
        for (Order o : orders) {
            lines.add("ORDER|" + o.getId() + "|" + o.getDate() + "|" + clean(o.getCustomer())
                + "|" + clean(o.getPickupName()) + "|" + clean(o.getPickupAddress())
                + "|" + clean(o.getPaymentMethod()) + "|" + clean(o.getCardMask()));
            for (Order.OrderItem item : o.getItems()) {
                lines.add("ITEM|" + clean(item.productName) + "|" + item.quantity + "|" + item.price);
            }
        }
        writeLines(ORDERS, lines);
    }

    public List<Order> loadOrders() {
        List<Order> orders = new ArrayList<>();
        Order current = null;
        for (String line : readLines(ORDERS)) {
            String[] p = line.split("\\|", -1);
            if (line.startsWith("ORDER|") && p.length >= 4) {
                try {
                    LocalDateTime date = p.length >= 3 ? parseDate(p[2]) : LocalDateTime.now();
                    current = new Order(Integer.parseInt(p[1].trim()), date,
                        p[3],
                        p.length > 4 ? p[4] : "",
                        p.length > 5 ? p[5] : "",
                        p.length > 6 ? p[6] : "",
                        p.length > 7 ? p[7] : "");
                    orders.add(current);
                } catch (NumberFormatException ignored) {
                    current = null;
                }
            } else if (line.startsWith("ITEM|") && current != null && p.length >= 4) {
                try {
                    current.addItem(p[1], Integer.parseInt(p[2].trim()), Double.parseDouble(p[3].trim()));
                } catch (NumberFormatException ignored) {
                    // пропускаем позицию с битыми числами
                }
            }
        }
        return orders;
    }

    private LocalDateTime parseDate(String raw) {
        try {
            return LocalDateTime.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return LocalDateTime.now();
        }
    }

    // ───────────── пункты выдачи ─────────────

    public void savePickupPoints(List<PickupPoint> points) {
        List<String> lines = new ArrayList<>(points.size());
        for (PickupPoint pp : points) {
            lines.add(pp.getId() + "|" + clean(pp.getName()) + "|" + clean(pp.getAddress())
                + "|" + clean(pp.getWorkHours()) + "|" + pp.getLat() + "|" + pp.getLon());
        }
        writeLines(PICKUPS, lines);
    }

    public List<PickupPoint> loadPickupPoints() {
        List<PickupPoint> points = new ArrayList<>();
        for (String line : readLines(PICKUPS)) {
            String[] p = line.split("\\|", -1);
            if (p.length < 6) continue;
            try {
                points.add(new PickupPoint(Integer.parseInt(p[0].trim()), p[1], p[2], p[3],
                    Double.parseDouble(p[4].trim()), Double.parseDouble(p[5].trim())));
            } catch (NumberFormatException ignored) {
                // пропускаем строку с битыми координатами
            }
        }
        return points;
    }

    // ───────────── пользователи ─────────────

    public void saveUsers(List<User> users) {
        List<String> lines = new ArrayList<>(users.size());
        for (User u : users) {
            lines.add(clean(u.getUsername()) + "|" + u.getPassword() + "|" + clean(u.getRole()));
        }
        writeLines(USERS, lines);
    }

    public List<User> loadUsers() {
        List<User> users = new ArrayList<>();
        for (String line : readLines(USERS)) {
            String[] p = line.split("\\|", -1);
            if (p.length >= 3 && !p[0].isBlank()) {
                users.add(new User(p[0], p[1], p[2]));
            }
        }
        return users;
    }

    // ───────────── низкий уровень ─────────────

    /** Чистит поле от разделителя и переводов строк, чтобы не ломать формат. */
    private static String clean(String value) {
        if (value == null) return "";
        return value.replace('|', '/').replace('\n', ' ').replace('\r', ' ').trim();
    }

    private void writeLines(String fileName, List<String> lines) {
        Path target = baseDir.resolve(fileName);
        Path temp = baseDir.resolve(fileName + ".tmp");
        try {
            Files.write(temp, lines, StandardCharsets.UTF_8);
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING,
                    StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Не удалось сохранить " + fileName, e);
        }
    }

    private List<String> readLines(String fileName) {
        Path path = baseDir.resolve(fileName);
        if (!Files.exists(path)) return List.of();
        try {
            return Files.readAllLines(path, StandardCharsets.UTF_8);
        } catch (IOException e) {
            System.err.println("Не удалось прочитать " + fileName + ": " + e.getMessage());
            return List.of();
        }
    }
}

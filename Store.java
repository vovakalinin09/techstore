import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Доменная модель магазина: каталог, заказы, пункты выдачи.
 * Все изменяющие методы синхронизированы: сервер многопоточный.
 */
public class Store {
    private final List<Product> products = new ArrayList<>();
    private final Map<Integer, Product> productsById = new HashMap<>();
    private final List<Order> orders = new ArrayList<>();
    private final List<PickupPoint> pickupPoints = new ArrayList<>();
    private final Map<Integer, PickupPoint> pickupById = new HashMap<>();

    private int nextProductId = 1;
    private int nextOrderId = 1;
    private int nextPickupId = 1;

    /** Сводка для панели администратора. */
    public record Stats(int ordersCount, int itemsSold, double revenue,
                        int pickupPointsCount, int lowStockCount) {}

    // ───────────── каталог ─────────────

    public synchronized Product addProduct(String name, double price, int quantity, String category) {
        if (name == null || name.isBlank()) {
            throw new IllegalArgumentException("Название товара не может быть пустым");
        }
        if (price <= 0) throw new IllegalArgumentException("Цена должна быть больше нуля");
        if (quantity < 0) throw new IllegalArgumentException("Количество не может быть отрицательным");
        Product product = new Product(nextProductId++, name, price, quantity, category);
        products.add(product);
        productsById.put(product.getId(), product);
        return product;
    }

    public synchronized Product updateProduct(int id, String field, String value) {
        Product product = productsById.get(id);
        if (product == null) throw new IllegalArgumentException("Товар не найден");
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Значение не заполнено");
        String f = field == null ? "" : field.trim().toLowerCase();
        try {
            switch (f) {
                case "price" -> {
                    double price = Double.parseDouble(value.trim().replace(',', '.'));
                    if (price <= 0) throw new IllegalArgumentException("Цена должна быть больше нуля");
                    product.setPrice(price);
                }
                case "quantity" -> {
                    int quantity = Integer.parseInt(value.trim());
                    if (quantity < 0) throw new IllegalArgumentException("Количество не может быть отрицательным");
                    product.setQuantity(quantity);
                }
                case "name" -> product.setName(value);
                case "category" -> product.setCategory(value);
                default -> throw new IllegalArgumentException("Неизвестное поле: " + field);
            }
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Некорректное число: " + value);
        }
        return product;
    }

    public synchronized void removeProduct(int id) {
        Product product = productsById.remove(id);
        if (product == null) throw new IllegalArgumentException("Товар не найден");
        products.remove(product);
    }

    public synchronized Product findProductById(int id) { return productsById.get(id); }

    public synchronized List<Product> getProducts() { return new ArrayList<>(products); }

    /** Поиск по названию и категории. */
    public synchronized List<Product> searchProducts(String query) {
        List<Product> result = new ArrayList<>();
        for (Product p : products) {
            if (p.matches(query)) result.add(p);
        }
        return result;
    }

    // ───────────── пункты выдачи ─────────────

    public synchronized PickupPoint addPickupPoint(String name, String address, String workHours,
                                                   double lat, double lon) {
        validatePickup(name, address, lat, lon);
        PickupPoint point = new PickupPoint(nextPickupId++, name, address, workHours, lat, lon);
        pickupPoints.add(point);
        pickupById.put(point.getId(), point);
        return point;
    }

    public synchronized PickupPoint updatePickupPoint(int id, String name, String address,
                                                      String workHours, double lat, double lon) {
        PickupPoint point = pickupById.get(id);
        if (point == null) throw new IllegalArgumentException("Пункт выдачи не найден");
        validatePickup(name, address, lat, lon);
        point.setName(name);
        point.setAddress(address);
        point.setWorkHours(workHours);
        point.setLat(lat);
        point.setLon(lon);
        return point;
    }

    public synchronized void removePickupPoint(int id) {
        PickupPoint point = pickupById.remove(id);
        if (point == null) throw new IllegalArgumentException("Пункт выдачи не найден");
        pickupPoints.remove(point);
    }

    private void validatePickup(String name, String address, double lat, double lon) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("Название ПВЗ обязательно");
        if (address == null || address.isBlank()) throw new IllegalArgumentException("Адрес ПВЗ обязателен");
        if (lat < -90 || lat > 90) throw new IllegalArgumentException("Широта должна быть в диапазоне -90…90");
        if (lon < -180 || lon > 180) throw new IllegalArgumentException("Долгота должна быть в диапазоне -180…180");
        if (lat == 0 && lon == 0) throw new IllegalArgumentException("Укажите координаты ПВЗ на карте");
    }

    public synchronized PickupPoint findPickupPoint(int id) { return pickupById.get(id); }

    public synchronized List<PickupPoint> getPickupPoints() { return new ArrayList<>(pickupPoints); }

    /** Ближайшие ПВЗ к точке, отсортированные по расстоянию. */
    public synchronized List<PickupPoint> findNearestPickups(double lat, double lon, int limit) {
        List<PickupPoint> sorted = new ArrayList<>(pickupPoints);
        sorted.sort((a, b) -> Double.compare(a.distanceKmTo(lat, lon), b.distanceKmTo(lat, lon)));
        return sorted.size() > limit ? new ArrayList<>(sorted.subList(0, limit)) : sorted;
    }

    // ───────────── заказ ─────────────

    /**
     * Оформление заказа. Проверки выполняются до любых изменений склада,
     * поэтому при ошибке остатки не «портятся».
     *
     * @param cart         id товара → количество
     * @param paymentNote  подпись способа оплаты, например «Карта МИР •• 4242»
     * @param cardMask     маска карты для хранения (может быть пустой для СБП)
     */
    public synchronized Order checkout(Map<Integer, Integer> cart, String customer,
                                       int pickupId, String paymentNote, String cardMask) {
        if (cart == null || cart.isEmpty()) throw new IllegalArgumentException("Корзина пуста");

        PickupPoint point = pickupById.get(pickupId);
        if (point == null) throw new IllegalArgumentException("Выберите пункт выдачи заказа");

        // 1. Сводим позиции и проверяем остатки
        Map<Product, Integer> resolved = new LinkedHashMap<>();
        for (Map.Entry<Integer, Integer> entry : cart.entrySet()) {
            Product product = productsById.get(entry.getKey());
            if (product == null) throw new IllegalArgumentException("Товар #" + entry.getKey() + " не найден");
            int qty = entry.getValue() == null ? 0 : entry.getValue();
            if (qty <= 0) throw new IllegalArgumentException("Некорректное количество товара");
            resolved.merge(product, qty, Integer::sum);
        }
        for (Map.Entry<Product, Integer> entry : resolved.entrySet()) {
            Product p = entry.getKey();
            int qty = entry.getValue();
            if (qty > p.getQuantity()) {
                throw new IllegalArgumentException("Недостаточно на складе: " + p.getName()
                    + " (доступно " + p.getQuantity() + " шт.)");
            }
        }

        // 2. Формируем заказ
        Order order = new Order(nextOrderId++, LocalDateTime.now(), customer,
            point.getName(), point.getAddress(), paymentNote, cardMask);
        for (Map.Entry<Product, Integer> entry : resolved.entrySet()) {
            Product p = entry.getKey();
            int qty = entry.getValue();
            order.addItem(p.getName(), qty, p.getPrice());
        }

        // 3. Списываем остатки и сохраняем заказ
        for (Map.Entry<Product, Integer> entry : resolved.entrySet()) {
            Product p = entry.getKey();
            p.setQuantity(p.getQuantity() - entry.getValue());
        }
        orders.add(order);
        return order;
    }

    public synchronized List<Order> getOrders() { return new ArrayList<>(orders); }

    public synchronized Stats getStats() {
        int itemsSold = 0;
        double revenue = 0;
        for (Order o : orders) {
            revenue += o.getTotal();
            for (Order.OrderItem item : o.getItems()) itemsSold += item.quantity;
        }
        int lowStock = 0;
        for (Product p : products) if (p.getQuantity() <= 2) lowStock++;
        return new Stats(orders.size(), itemsSold, revenue, pickupPoints.size(), lowStock);
    }

    // ───────────── загрузка ─────────────

    public synchronized void setProducts(List<Product> loaded) {
        products.clear();
        productsById.clear();
        if (loaded != null) {
            for (Product p : loaded) {
                products.add(p);
                productsById.put(p.getId(), p);
            }
        }
        nextProductId = nextId(products.stream().mapToInt(Product::getId).max().orElse(0));
    }

    public synchronized void setOrders(List<Order> loaded) {
        orders.clear();
        if (loaded != null) orders.addAll(loaded);
        nextOrderId = nextId(orders.stream().mapToInt(Order::getId).max().orElse(0));
    }

    public synchronized void setPickupPoints(List<PickupPoint> loaded) {
        pickupPoints.clear();
        pickupById.clear();
        if (loaded != null) {
            for (PickupPoint pp : loaded) {
                pickupPoints.add(pp);
                pickupById.put(pp.getId(), pp);
            }
        }
        nextPickupId = nextId(pickupPoints.stream().mapToInt(PickupPoint::getId).max().orElse(0));
    }

    private static int nextId(int maxUsedId) {
        return maxUsedId + 1;
    }
}

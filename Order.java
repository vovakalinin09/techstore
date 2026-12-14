import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Заказ: состав, сумма, пункт выдачи и способ оплаты. */
public class Order {
    public static final DateTimeFormatter DATE_FORMAT = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm");

    private final int id;
    private final LocalDateTime date;
    private final List<OrderItem> items = new ArrayList<>();
    private final String customer;
    private final String pickupName;
    private final String pickupAddress;
    private final String paymentMethod;
    private final String cardMask;
    private double total;

    /** Позиция заказа: фиксируем название и цену на момент покупки. */
    public static class OrderItem {
        public final String productName;
        public final int quantity;
        public final double price;

        public OrderItem(String productName, int quantity, double price) {
            this.productName = productName;
            this.quantity = quantity;
            this.price = price;
        }

        public double getSum() { return price * quantity; }
    }

    public Order(int id, LocalDateTime date, String customer, String pickupName,
                 String pickupAddress, String paymentMethod, String cardMask) {
        this.id = id;
        this.date = date == null ? LocalDateTime.now() : date;
        this.customer = (customer == null || customer.isBlank()) ? "гость" : customer.trim();
        this.pickupName = pickupName == null ? "" : pickupName;
        this.pickupAddress = pickupAddress == null ? "" : pickupAddress;
        this.paymentMethod = paymentMethod == null ? "" : paymentMethod;
        this.cardMask = cardMask == null ? "" : cardMask;
    }

    public void addItem(String productName, int quantity, double price) {
        items.add(new OrderItem(productName, quantity, price));
        total += quantity * price;
    }

    public int getId() { return id; }
    public LocalDateTime getDate() { return date; }
    public String getDateText() { return date.format(DATE_FORMAT); }
    public List<OrderItem> getItems() { return Collections.unmodifiableList(items); }
    public double getTotal() { return total; }
    public String getCustomer() { return customer; }
    public String getPickupName() { return pickupName; }
    public String getPickupAddress() { return pickupAddress; }
    public String getPaymentMethod() { return paymentMethod; }
    public String getCardMask() { return cardMask; }

    public String getItemsText() {
        StringBuilder sb = new StringBuilder();
        for (OrderItem item : items) {
            if (sb.length() > 0) sb.append(", ");
            sb.append(item.productName).append(" × ").append(item.quantity);
        }
        return sb.toString();
    }

    public String getPickupText() {
        return pickupAddress.isEmpty() ? pickupName : pickupName + ", " + pickupAddress;
    }

    public String getPaymentText() {
        return cardMask.isEmpty() ? paymentMethod : paymentMethod + " " + cardMask;
    }
}

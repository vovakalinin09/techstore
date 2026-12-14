/** Товар каталога. */
public class Product {
    private final int id;
    private String name;
    private double price;
    private int quantity;
    private String category;

    public Product(int id, String name, double price, int quantity, String category) {
        this.id = id;
        this.name = name == null ? "" : name.trim();
        this.price = price;
        this.quantity = quantity;
        this.category = category == null ? "" : category.trim();
    }

    public int getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name == null ? "" : name.trim(); }

    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }

    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }

    public String getCategory() { return category; }
    public void setCategory(String category) { this.category = category == null ? "" : category.trim(); }

    public boolean isAvailable() { return quantity > 0; }

    /** Совпадение с поисковым запросом по названию или категории. */
    public boolean matches(String query) {
        if (query == null || query.isBlank()) return true;
        String q = query.toLowerCase().trim();
        return name.toLowerCase().contains(q) || category.toLowerCase().contains(q);
    }
}

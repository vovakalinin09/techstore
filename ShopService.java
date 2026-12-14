import java.util.ArrayList;
import java.util.List;

/**
 * Единая точка доступа к данным магазина (синглтон):
 * загрузка/сохранение файлов, аутентификация, регистрация.
 */
public class ShopService {
    private static final ShopService INSTANCE = new ShopService();

    private final Store store = new Store();
    private final FileHandler files = new FileHandler();
    private final List<User> users = new ArrayList<>();
    private final Object saveLock = new Object();
    private boolean loaded = false;

    private ShopService() {}

    public static ShopService get() { return INSTANCE; }

    public Store store() { return store; }

    /** Идемпотентная загрузка: повторный вызов не дублирует данные. */
    public synchronized void load() {
        if (loaded) return;

        store.setProducts(files.loadProducts());
        store.setOrders(files.loadOrders());
        store.setPickupPoints(files.loadPickupPoints());

        synchronized (users) {
            users.clear();
            users.addAll(files.loadUsers());
            if (findUser("admin") == null) {
                users.add(new User("admin", PasswordUtil.hash("admin"), User.ROLE_ADMIN));
            }
            if (findUser("user") == null) {
                users.add(new User("user", PasswordUtil.hash("user"), User.ROLE_CUSTOMER));
            }
        }

        seedDemoData();
        loaded = true;
        saveAll();
    }

    private void seedDemoData() {
        if (store.getProducts().isEmpty()) {
            store.addProduct("iPhone 15", 89990, 5, "Смартфоны");
            store.addProduct("Samsung Galaxy S24", 79990, 3, "Смартфоны");
            store.addProduct("MacBook Air M2", 129990, 2, "Ноутбуки");
            store.addProduct("AirPods Pro", 24990, 10, "Аксессуары");
            store.addProduct("iPad Mini", 54990, 4, "Планшеты");
            store.addProduct("Xiaomi 14", 64990, 6, "Смартфоны");
        }
        if (store.getPickupPoints().isEmpty()) {
            store.addPickupPoint("TechStore Тверская", "г. Москва, ул. Тверская, д. 12",
                "09:00 - 22:00", 55.7647, 37.6059);
            store.addPickupPoint("TechStore Арбат", "г. Москва, ул. Новый Арбат, д. 21",
                "10:00 - 21:00", 55.7522, 37.5878);
            store.addPickupPoint("TechStore Сити", "г. Москва, Пресненская наб., д. 8",
                "10:00 - 22:00", 55.7471, 37.5390);
            store.addPickupPoint("TechStore Сокол", "г. Москва, Ленинградский пр-т, д. 75",
                "10:00 - 20:00", 55.8048, 37.5155);
            store.addPickupPoint("TechStore Кузьминки", "г. Москва, ул. Юных Ленинцев, д. 52",
                "09:00 - 21:00", 55.7000, 37.7700);
        }
    }

    /** Сохраняет всё состояние на диск. Блокировка не даёт потокам писать одновременно. */
    public void saveAll() {
        synchronized (saveLock) {
            files.saveProducts(store.getProducts());
            files.saveOrders(store.getOrders());
            files.savePickupPoints(store.getPickupPoints());
            synchronized (users) {
                files.saveUsers(users);
            }
        }
    }

    public void saveCatalog() { saveAll(); }

    // ───────────── пользователи ─────────────

    public User findUser(String username) {
        if (username == null) return null;
        synchronized (users) {
            for (User u : users) {
                if (u.getUsername().equalsIgnoreCase(username.trim())) return u;
            }
            return null;
        }
    }

    public User login(String username, String password) {
        User found = findUser(username);
        if (found == null || !PasswordUtil.verify(password, found.getPassword())) return null;

        // Прозрачное обновление старых паролей, хранившихся открытым текстом.
        if (PasswordUtil.needsRehash(found.getPassword())) {
            found.setPassword(PasswordUtil.hash(password));
            saveAll();
        }
        return found;
    }

    public User register(String username, String password) {
        String login = username == null ? "" : username.trim();
        if (login.length() < 3 || login.length() > 24) {
            throw new IllegalArgumentException("Логин должен быть от 3 до 24 символов");
        }
        if (!login.matches("[\\p{L}\\p{N}_.-]+")) {
            throw new IllegalArgumentException("В логине допустимы буквы, цифры, точка, дефис и подчёркивание");
        }
        if (password == null || password.length() < 4) {
            throw new IllegalArgumentException("Пароль должен быть не короче 4 символов");
        }
        if (findUser(login) != null) {
            throw new IllegalArgumentException("Такой логин уже занят");
        }
        User created = new User(login, PasswordUtil.hash(password), User.ROLE_CUSTOMER);
        synchronized (users) {
            users.add(created);
        }
        saveAll();
        return created;
    }
}

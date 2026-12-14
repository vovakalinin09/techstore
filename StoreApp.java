import java.awt.BorderLayout;
import java.awt.CardLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagLayout;
import java.awt.GridLayout;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.DefaultListModel;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JPasswordField;
import javax.swing.JScrollPane;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.ListSelectionModel;
import javax.swing.SwingConstants;
import javax.swing.SwingUtilities;
import javax.swing.UIManager;
import javax.swing.table.DefaultTableCellRenderer;
import javax.swing.table.DefaultTableModel;

/**
 * Настольная версия TechStore (Swing).
 * Возможности: каталог и корзина, карта пунктов выдачи с поиском и выбором точки,
 * оформление заказа с проверкой реквизитов, админ-панель (товары и пункты выдачи).
 */
public class StoreApp extends JFrame {
    private static final long serialVersionUID = 1L;
    private static final Color BG = new Color(9, 10, 15);
    private static final Color PANEL = new Color(20, 25, 40);
    private static final Color CYAN = new Color(0, 243, 255);
    private static final Color PINK = new Color(255, 0, 127);
    private static final Color TEXT = new Color(224, 230, 237);
    private static final Color MUTED = new Color(139, 155, 180);
    private static final Color OK_GREEN = new Color(61, 220, 151);

    private final ShopService shop = ShopService.get();
    private final CardLayout cards = new CardLayout();
    private final JPanel root = new JPanel(cards);

    private User currentUser;
    private JTextField loginField;
    private JPasswordField passwordField;
    private JLabel loginError;
    private JLabel userLabel;
    private JTabbedPane tabs;
    private JTextField shopSearch;
    private JTextField adminSearch;
    private DefaultTableModel shopModel;
    private DefaultTableModel cartModel;
    private DefaultTableModel adminModel;
    private DefaultTableModel ordersModel;
    private DefaultTableModel pickupModel;
    private JTable shopTable;
    private JTable cartTable;
    private JTable adminTable;
    private JLabel cartTotalLabel;
    private JLabel statOrders;
    private JLabel statItems;
    private JLabel statRevenue;
    private JTextField addName;
    private JTextField addPrice;
    private JTextField addQty;
    private JTextField addCat;
    private JTextField editPrice;
    private JTextField editQty;
    private JTextField pickupSearch;
    private JLabel pickupInfo;
    private JList<PickupPoint> pickupList;
    private DefaultListModel<PickupPoint> pickupListModel;
    private PickupMap map;

    public static void main(String[] args) {
        ShopService.get().load();
        SwingUtilities.invokeLater(() -> {
            StoreApp app = new StoreApp();
            app.setVisible(true);
        });
    }

    public StoreApp() {
        super("TechStore // Desktop");
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(1120, 740);
        setLocationRelativeTo(null);
        getContentPane().setBackground(BG);

        root.setBackground(BG);
        root.add(buildLogin(), "login");
        root.add(buildMain(), "app");
        setContentPane(root);
        showLogin();
    }

    // ───────────── вход ─────────────

    private JPanel buildLogin() {
        JPanel wrap = new JPanel(new GridBagLayout());
        wrap.setBackground(BG);

        JPanel card = new JPanel(new GridLayout(0, 1, 8, 8));
        card.setBackground(PANEL);
        card.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(CYAN, 1),
            BorderFactory.createEmptyBorder(24, 28, 24, 28)));
        card.setPreferredSize(new Dimension(430, 430));

        JLabel title = label("TECHSTORE // LOGIN", 22, CYAN);
        JLabel hint = label("Войдите как покупатель или администратор", 13, MUTED);
        loginField = field();
        passwordField = new JPasswordField();
        styleField(passwordField);
        loginError = label(" ", 13, PINK);
        JButton enter = accentButton("ВОЙТИ");
        JButton register = pinkButton("РЕГИСТРАЦИЯ");
        enter.addActionListener(e -> doLogin());
        register.addActionListener(e -> doRegister());
        passwordField.addActionListener(e -> doLogin());

        card.add(title);
        card.add(hint);
        card.add(label("Логин", 13, MUTED));
        card.add(loginField);
        card.add(label("Пароль", 13, MUTED));
        card.add(passwordField);
        card.add(loginError);
        card.add(enter);
        card.add(register);
        card.add(label("Демо: admin / admin   user / user", 12, MUTED));

        wrap.add(card);
        return wrap;
    }

    private JPanel buildMain() {
        JPanel main = new JPanel(new BorderLayout(0, 12));
        main.setBackground(BG);
        main.setBorder(BorderFactory.createEmptyBorder(16, 16, 16, 16));

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        JLabel brand = label("TECHSTORE // OS", 22, CYAN);
        userLabel = label("", 14, CYAN);
        JButton logout = ghostButton("ВЫХОД");
        logout.addActionListener(e -> showLogin());
        JPanel right = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 0));
        right.setOpaque(false);
        right.add(userLabel);
        right.add(logout);
        header.add(brand, BorderLayout.WEST);
        header.add(right, BorderLayout.EAST);

        tabs = new JTabbedPane();
        tabs.setBackground(PANEL);
        tabs.setForeground(TEXT);
        tabs.addTab("Магазин", buildShopTab());
        tabs.addTab("Корзина", buildCartTab());
        tabs.addTab("Пункты выдачи", buildPickupTab());
        tabs.addTab("Админ-панель", buildAdminTab());

        main.add(header, BorderLayout.NORTH);
        main.add(tabs, BorderLayout.CENTER);
        return main;
    }

    private JPanel buildShopTab() {
        JPanel panel = padded();
        shopSearch = field();
        shopSearch.getDocument().addDocumentListener(new SimpleDoc(this::refreshShop));
        shopModel = readOnlyModel(new Object[]{"ID", "Категория", "Название", "Цена", "На складе"});
        shopTable = table(shopModel);
        JButton add = accentButton("В КОРЗИНУ");
        add.addActionListener(e -> addSelectedToCart());

        JPanel top = new JPanel(new BorderLayout(8, 8));
        top.setOpaque(false);
        top.add(label("Каталог", 16, CYAN), BorderLayout.WEST);
        top.add(shopSearch, BorderLayout.CENTER);
        top.add(add, BorderLayout.EAST);

        panel.add(top, BorderLayout.NORTH);
        panel.add(scroll(shopTable), BorderLayout.CENTER);
        return panel;
    }

    private JPanel buildCartTab() {
        JPanel panel = padded();
        cartModel = readOnlyModel(new Object[]{"ID", "Товар", "Цена", "Кол-во", "Сумма"});
        cartTable = table(cartModel);
        cartTotalLabel = label("Итого: 0 ₽", 18, CYAN);
        JButton minus = ghostButton("-");
        JButton plus = ghostButton("+");
        JButton pay = pinkButton("ОФОРМИТЬ ЗАКАЗ");
        minus.addActionListener(e -> changeCartQty(-1));
        plus.addActionListener(e -> changeCartQty(1));
        pay.addActionListener(e -> checkout());

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setOpaque(false);
        JPanel actions = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        actions.setOpaque(false);
        actions.add(minus);
        actions.add(plus);
        actions.add(pay);
        bottom.add(cartTotalLabel, BorderLayout.WEST);
        bottom.add(actions, BorderLayout.EAST);

        panel.add(label("Корзина", 16, CYAN), BorderLayout.NORTH);
        panel.add(scroll(cartTable), BorderLayout.CENTER);
        panel.add(bottom, BorderLayout.SOUTH);
        return panel;
    }

    private JPanel buildPickupTab() {
        JPanel panel = padded();

        map = new PickupMap();
        map.setOnPick(this::selectPickup);

        pickupSearch = field();
        pickupSearch.addActionListener(e -> refreshPickupList());
        pickupSearch.getDocument().addDocumentListener(new SimpleDoc(this::refreshPickupList));

        pickupListModel = new DefaultListModel<>();
        pickupList = new JList<>(pickupListModel);
        pickupList.setBackground(PANEL);
        pickupList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        pickupList.setCellRenderer(new PickupCell());
        pickupList.addListSelectionListener(e -> {
            if (e.getValueIsAdjusting()) return;
            PickupPoint p = pickupList.getSelectedValue();
            if (p != null) {
                map.setSelected(p);
                pickupInfo.setText(p.getName() + " · " + p.getAddress() + " · " + p.getWorkHours());
            }
        });

        JButton zoomIn = ghostButton("+");
        JButton zoomOut = ghostButton("−");
        JButton fit = ghostButton("ВСЕ ПУНКТЫ");
        zoomIn.addActionListener(e -> map.zoomBy(1.35));
        zoomOut.addActionListener(e -> map.zoomBy(1 / 1.35));
        fit.addActionListener(e -> map.fit());

        JPanel tools = new JPanel(new FlowLayout(FlowLayout.RIGHT, 6, 0));
        tools.setOpaque(false);
        tools.add(zoomOut);
        tools.add(zoomIn);
        tools.add(fit);

        JPanel header = new JPanel(new BorderLayout());
        header.setOpaque(false);
        header.add(label("Карта пунктов выдачи", 16, CYAN), BorderLayout.WEST);
        header.add(tools, BorderLayout.EAST);

        pickupInfo = label("Кликните по маркеру на карте или выберите пункт в списке", 12, MUTED);

        JPanel side = new JPanel(new BorderLayout(0, 8));
        side.setOpaque(false);
        side.setPreferredSize(new Dimension(330, 0));
        side.add(pickupSearch, BorderLayout.NORTH);
        JScrollPane listScroll = scroll(pickupList);
        side.add(listScroll, BorderLayout.CENTER);
        side.add(pickupInfo, BorderLayout.SOUTH);

        JPanel body = new JPanel(new BorderLayout(12, 0));
        body.setOpaque(false);
        body.add(map, BorderLayout.CENTER);
        body.add(side, BorderLayout.EAST);

        panel.add(header, BorderLayout.NORTH);
        panel.add(body, BorderLayout.CENTER);
        return panel;
    }

    private void selectPickup(PickupPoint p) {
        if (p == null) return;
        pickupList.setSelectedValue(p, true);
        pickupInfo.setText(p.getName() + " · " + p.getAddress() + " · " + p.getWorkHours());
    }

    private void refreshPickupList() {
        if (pickupListModel == null) return;
        String q = pickupSearch.getText() == null ? "" : pickupSearch.getText().trim().toLowerCase();
        pickupListModel.clear();
        for (PickupPoint p : sortedPickups(q)) pickupListModel.addElement(p);
        if (map != null) map.setPoints(sortedPickups(q), map.getPointCount() == 0 || q.isEmpty());
    }


    private JPanel buildAdminTab() {
        JPanel panel = padded();

        JPanel stats = new JPanel(new GridLayout(1, 3, 10, 0));
        stats.setOpaque(false);
        statOrders = statBox();
        statItems = statBox();
        statRevenue = statBox();
        stats.add(wrapStat("Заказов", statOrders));
        stats.add(wrapStat("Продано шт.", statItems));
        stats.add(wrapStat("Выручка", statRevenue));

        addName = field();
        addName.setToolTipText("Название");
        addPrice = field();
        addPrice.setToolTipText("Цена");
        addQty = field();
        addQty.setToolTipText("Кол-во");
        addCat = field();
        addCat.setToolTipText("Категория");
        JButton addBtn = accentButton("ДОБАВИТЬ");
        addBtn.addActionListener(e -> addProduct());
        JPanel addRow = new JPanel(new GridLayout(1, 5, 8, 0));
        addRow.setOpaque(false);
        addRow.add(named("Название", addName));
        addRow.add(named("Цена", addPrice));
        addRow.add(named("Кол-во", addQty));
        addRow.add(named("Категория", addCat));
        addRow.add(named(" ", addBtn));

        adminSearch = field();
        adminSearch.getDocument().addDocumentListener(new SimpleDoc(this::refreshAdmin));
        adminModel = readOnlyModel(new Object[]{"ID", "Категория", "Название", "Цена", "Кол-во"});
        adminTable = table(adminModel);
        editPrice = field();
        editQty = field();
        JButton savePrice = ghostButton("Цена ОК");
        JButton saveQty = ghostButton("Кол-во ОК");
        JButton delete = pinkButton("УДАЛИТЬ");
        savePrice.addActionListener(e -> saveEdit("price", editPrice.getText()));
        saveQty.addActionListener(e -> saveEdit("quantity", editQty.getText()));
        delete.addActionListener(e -> deleteSelected());
        JPanel editRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        editRow.setOpaque(false);
        editRow.add(label("Изменить выбранный:", 13, MUTED));
        editRow.add(editPrice);
        editRow.add(savePrice);
        editRow.add(editQty);
        editRow.add(saveQty);
        editRow.add(delete);

        ordersModel = readOnlyModel(new Object[]{"ID", "Дата", "Покупатель", "Состав", "ПВЗ / оплата", "Сумма"});
        JTable ordersTable = table(ordersModel);

        JPanel north = new JPanel();
        north.setLayout(new BoxLayout(north, BoxLayout.Y_AXIS));
        north.setOpaque(false);
        north.add(stats);
        north.add(gap());
        north.add(label("Добавить товар", 16, CYAN));
        north.add(addRow);
        north.add(gap());
        north.add(named("Поиск по складу", adminSearch));
        north.add(gap());
        north.add(editRow);
        north.add(gap());

        JPanel pickupActions = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 0));
        pickupActions.setOpaque(false);
        JButton addPickup = accentButton("ДОБАВИТЬ ПВЗ");
        JButton delPickup = pinkButton("УДАЛИТЬ ПВЗ");
        addPickup.addActionListener(e -> addPickupPoint());
        delPickup.addActionListener(e -> deletePickupPoint());
        pickupActions.add(label("Пункты выдачи:", 13, MUTED));
        pickupActions.add(addPickup);
        pickupActions.add(delPickup);
        north.add(pickupActions);

        JPanel center = new JPanel(new GridLayout(2, 1, 0, 10));
        center.setOpaque(false);
        center.add(scroll(adminTable));
        JPanel ordersWrap = new JPanel(new BorderLayout());
        ordersWrap.setOpaque(false);
        ordersWrap.add(label("История заказов", 16, CYAN), BorderLayout.NORTH);
        ordersWrap.add(scroll(ordersTable), BorderLayout.CENTER);
        center.add(ordersWrap);

        panel.add(north, BorderLayout.NORTH);
        panel.add(center, BorderLayout.CENTER);
        return panel;
    }

    // ───────────── авторизация ─────────────

    private void doLogin() {
        User user = shop.login(loginField.getText(), new String(passwordField.getPassword()));
        if (user == null) {
            loginError.setText("Неверный логин или пароль");
            return;
        }
        enterApp(user);
    }

    private void doRegister() {
        try {
            enterApp(shop.register(loginField.getText(), new String(passwordField.getPassword())));
        } catch (IllegalArgumentException ex) {
            loginError.setText(ex.getMessage());
        }
    }

    private void enterApp(User user) {
        currentUser = user;
        loginError.setText(" ");
        userLabel.setText(user.getUsername() + " · " + (user.isAdmin() ? "АДМИН" : "ПОКУПАТЕЛЬ"));
        int adminIndex = tabs.indexOfTab("Админ-панель");
        if (adminIndex >= 0) tabs.setEnabledAt(adminIndex, user.isAdmin());
        tabs.setSelectedIndex(0);
        refreshAll();
        cards.show(root, "app");
    }

    private void showLogin() {
        currentUser = null;
        loginField.setText("");
        passwordField.setText("");
        loginError.setText(" ");
        cart.clear();
        cards.show(root, "login");
    }

    // ───────────── обновление таблиц ─────────────

    private void refreshAll() {
        refreshShop();
        refreshCart();
        refreshPickups();
        if (currentUser != null && currentUser.isAdmin()) {
            refreshAdmin();
            refreshOrders();
        }
    }

    private void refreshShop() {
        fillProducts(shopModel, shopSearch.getText());
    }

    private void refreshAdmin() {
        fillProducts(adminModel, adminSearch.getText());
        Store.Stats stats = shop.store().getStats();
        statOrders.setText(String.valueOf(stats.ordersCount()));
        statItems.setText(String.valueOf(stats.itemsSold()));
        statRevenue.setText(money(stats.revenue()));
    }

    private void refreshPickups() {
        refreshPickupList();
    }

    private void fillProducts(DefaultTableModel model, String query) {
        model.setRowCount(0);
        for (Product p : shop.store().searchProducts(query)) {
            model.addRow(new Object[]{p.getId(), p.getCategory(), p.getName(), money(p.getPrice()), p.getQuantity()});
        }
    }

    private void refreshCart() {
        cartModel.setRowCount(0);
        double total = 0;
        for (int[] item : cart) {
            Product p = shop.store().findProductById(item[0]);
            if (p == null) continue;
            double sum = p.getPrice() * item[1];
            total += sum;
            cartModel.addRow(new Object[]{p.getId(), p.getName(), money(p.getPrice()), item[1], money(sum)});
        }
        cartTotalLabel.setText("Итого: " + money(total));
    }

    private void refreshOrders() {
        ordersModel.setRowCount(0);
        List<Order> orders = shop.store().getOrders();
        for (int i = orders.size() - 1; i >= 0; i--) {
            Order o = orders.get(i);
            ordersModel.addRow(new Object[]{
                o.getId(), o.getDateText(), o.getCustomer(), o.getItemsText(),
                o.getPickupText() + " · " + o.getPaymentText(), money(o.getTotal())
            });
        }
    }

    // ───────────── корзина ─────────────

    private void addSelectedToCart() {
        int row = shopTable.getSelectedRow();
        if (row < 0) {
            alert("Выберите товар в таблице");
            return;
        }
        int id = (int) shopModel.getValueAt(row, 0);
        Product p = shop.store().findProductById(id);
        if (p == null || p.getQuantity() <= 0) {
            alert("Товара нет в наличии");
            return;
        }
        int[] existing = findCart(id);
        if (existing != null) {
            if (existing[1] >= p.getQuantity()) {
                alert("На складе больше нет");
                return;
            }
            existing[1]++;
        } else {
            cart.add(new int[]{id, 1});
        }
        refreshCart();
        JOptionPane.showMessageDialog(this, "Добавлено: " + p.getName(), "Корзина",
            JOptionPane.INFORMATION_MESSAGE);
    }

    private int[] findCart(int id) {
        for (int[] item : cart) {
            if (item[0] == id) return item;
        }
        return null;
    }

    private void changeCartQty(int delta) {
        int row = cartTable.getSelectedRow();
        if (row < 0 || row >= cart.size()) return;
        int[] item = cart.get(row);
        Product p = shop.store().findProductById(item[0]);
        int next = item[1] + delta;
        if (next <= 0) {
            cart.remove(row);
        } else if (p != null && next <= p.getQuantity()) {
            item[1] = next;
        } else {
            alert("Максимум на складе: " + (p == null ? 0 : p.getQuantity()));
        }
        refreshCart();
    }

    private final List<int[]> cart = new ArrayList<>();

    // ───────────── оформление заказа ─────────────

    private void checkout() {
        if (cart.isEmpty()) {
            alert("Корзина пуста");
            return;
        }
        List<PickupPoint> points = shop.store().getPickupPoints();
        if (points.isEmpty()) {
            alert("Нет доступных пунктов выдачи");
            return;
        }

        JComboBox<PickupPoint> pickupBox = new JComboBox<>(points.toArray(new PickupPoint[0]));
        pickupBox.setRenderer((list, value, index, selected, focus) -> {
            JLabel l = new JLabel(value == null ? "" : value.getName() + " — " + value.getAddress());
            l.setOpaque(true);
            l.setBackground(selected ? new Color(0, 80, 120) : PANEL);
            l.setForeground(TEXT);
            return l;
        });

        JTextField recipient = new JTextField(currentUser.getUsername());
        JTextField phone = new JTextField();
        JComboBox<String> method = new JComboBox<>(new String[]{"Банковская карта", "СБП"});
        JTextField card = new JTextField();
        JTextField expiry = new JTextField();
        JTextField cvc = new JTextField();

        for (JTextField f : new JTextField[]{recipient, phone, card, expiry, cvc}) styleField(f);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.setBackground(PANEL);
        form.add(label("Пункт выдачи", 12, MUTED));
        form.add(pickupBox);
        form.add(label("Получатель", 12, MUTED));
        form.add(recipient);
        form.add(label("Телефон", 12, MUTED));
        form.add(phone);
        form.add(label("Оплата", 12, MUTED));
        form.add(method);
        form.add(label("Номер карты", 12, MUTED));
        form.add(card);
        form.add(label("Срок ММ/ГГ", 12, MUTED));
        form.add(expiry);
        form.add(label("CVC", 12, MUTED));
        form.add(cvc);

        int result = JOptionPane.showConfirmDialog(this, form,
            "Оформление заказа на " + money(cartTotal()), JOptionPane.OK_CANCEL_OPTION,
            JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        PickupPoint point = (PickupPoint) pickupBox.getSelectedItem();
        if (point == null) {
            alert("Выберите пункт выдачи");
            return;
        }

        try {
            boolean isCard = method.getSelectedIndex() == 0;
            PaymentValidator.Result pay = PaymentValidator.validate(
                isCard ? PaymentValidator.METHOD_CARD : PaymentValidator.METHOD_SBP,
                card.getText(), expiry.getText(), cvc.getText(), phone.getText(), recipient.getText());

            Map<Integer, Integer> quantities = new LinkedHashMap<>();
            for (int[] item : cart) quantities.merge(item[0], item[1], Integer::sum);

            Order order = shop.store().checkout(quantities, currentUser.getUsername(),
                point.getId(), pay.describe(), "");
            shop.saveAll();
            cart.clear();
            refreshAll();
            JOptionPane.showMessageDialog(this,
                "Заказ #" + order.getId() + " оформлен\n" +
                    "Сумма: " + money(order.getTotal()) + "\n" +
                    "ПВЗ: " + point.getName() + "\n" +
                    "Оплата: " + pay.describe(),
                "Готово", JOptionPane.INFORMATION_MESSAGE);
        } catch (IllegalArgumentException ex) {
            alert(ex.getMessage());
        }
    }

    private double cartTotal() {
        double total = 0;
        for (int[] item : cart) {
            Product p = shop.store().findProductById(item[0]);
            if (p != null) total += p.getPrice() * item[1];
        }
        return total;
    }

    // ───────────── товары ─────────────

    private void addProduct() {
        try {
            shop.store().addProduct(addName.getText(),
                Double.parseDouble(addPrice.getText().trim().replace(',', '.')),
                Integer.parseInt(addQty.getText().trim()), addCat.getText());
            shop.saveAll();
            addName.setText("");
            addPrice.setText("");
            addQty.setText("");
            addCat.setText("");
            refreshAll();
        } catch (Exception ex) {
            alert("Ошибка: " + ex.getMessage());
        }
    }

    private void saveEdit(String field, String value) {
        int row = adminTable.getSelectedRow();
        if (row < 0) {
            alert("Выберите товар");
            return;
        }
        try {
            int id = (int) adminModel.getValueAt(row, 0);
            shop.store().updateProduct(id, field, value.trim());
            shop.saveAll();
            refreshAll();
        } catch (Exception ex) {
            alert("Ошибка: " + ex.getMessage());
        }
    }

    private void deleteSelected() {
        int row = adminTable.getSelectedRow();
        if (row < 0) {
            alert("Выберите товар");
            return;
        }
        try {
            shop.store().removeProduct((int) adminModel.getValueAt(row, 0));
            shop.saveAll();
            refreshAll();
        } catch (Exception ex) {
            alert("Ошибка: " + ex.getMessage());
        }
    }

    // ───────────── пункты выдачи ─────────────

    private void addPickupPoint() {
        JTextField name = new JTextField();
        JTextField address = new JTextField();
        JTextField hours = new JTextField("10:00 - 21:00");
        JTextField lat = new JTextField("55.7500");
        JTextField lon = new JTextField("37.6100");
        for (JTextField f : new JTextField[]{name, address, hours, lat, lon}) styleField(f);

        JPanel form = new JPanel(new GridLayout(0, 2, 8, 8));
        form.setBackground(PANEL);
        form.add(label("Название", 12, MUTED));
        form.add(name);
        form.add(label("Адрес", 12, MUTED));
        form.add(address);
        form.add(label("Часы работы", 12, MUTED));
        form.add(hours);
        form.add(label("Широта", 12, MUTED));
        form.add(lat);
        form.add(label("Долгота", 12, MUTED));
        form.add(lon);

        int result = JOptionPane.showConfirmDialog(this, form, "Новый пункт выдачи",
            JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE);
        if (result != JOptionPane.OK_OPTION) return;

        try {
            shop.store().addPickupPoint(name.getText(), address.getText(), hours.getText(),
                Double.parseDouble(lat.getText().trim().replace(',', '.')),
                Double.parseDouble(lon.getText().trim().replace(',', '.')));
            shop.saveAll();
            refreshAll();
            alert("Пункт выдачи добавлен");
        } catch (Exception ex) {
            alert("Ошибка: " + ex.getMessage());
        }
    }

    private void deletePickupPoint() {
        int index = tabs.getSelectedIndex();
        if (index < 0) return;
        String title = tabs.getTitleAt(index);
        if (!"Админ-панель".equals(title) && !"Пункты выдачи".equals(title)) {
            alert("Выберите вкладку «Пункты выдачи» или «Админ-панель»");
            return;
        }
        List<PickupPoint> points = shop.store().getPickupPoints();
        if (points.isEmpty()) {
            alert("Пунктов выдачи нет");
            return;
        }
        PickupPoint chosen = (PickupPoint) JOptionPane.showInputDialog(this,
            "Какой пункт удалить?", "Удаление ПВЗ", JOptionPane.QUESTION_MESSAGE, null,
            points.toArray(new PickupPoint[0]), points.get(0));
        if (chosen == null) return;
        try {
            shop.store().removePickupPoint(chosen.getId());
            shop.saveAll();
            refreshAll();
        } catch (IllegalArgumentException ex) {
            alert(ex.getMessage());
        }
    }

    // ───────────── оформление ─────────────

    private String money(double value) {
        return String.format("%,.2f ₽", value).replace(',', ' ');
    }

    private void alert(String text) {
        JOptionPane.showMessageDialog(this, text);
    }

    private JPanel padded() {
        JPanel panel = new JPanel(new BorderLayout(8, 8));
        panel.setBackground(BG);
        panel.setBorder(BorderFactory.createEmptyBorder(10, 4, 4, 4));
        return panel;
    }

    private JLabel label(String text, int size, Color color) {
        JLabel label = new JLabel(text);
        label.setForeground(color);
        label.setFont(new Font("Segoe UI", Font.BOLD, size));
        return label;
    }

    private JTextField field() {
        JTextField field = new JTextField();
        styleField(field);
        return field;
    }

    private void styleField(javax.swing.text.JTextComponent field) {
        field.setBackground(new Color(15, 20, 30));
        field.setForeground(TEXT);
        field.setCaretColor(CYAN);
        field.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(new Color(0, 243, 255, 120)),
            BorderFactory.createEmptyBorder(8, 10, 8, 10)));
        field.setFont(new Font("Segoe UI", Font.PLAIN, 15));
    }

    private JButton accentButton(String text) {
        return coloredButton(text, CYAN, Color.BLACK);
    }

    private JButton pinkButton(String text) {
        return coloredButton(text, PINK, Color.WHITE);
    }

    private JButton ghostButton(String text) {
        JButton button = coloredButton(text, PANEL, CYAN);
        button.setBorder(BorderFactory.createLineBorder(CYAN));
        return button;
    }

    private JButton coloredButton(String text, Color bg, Color fg) {
        JButton button = new JButton(text);
        button.setBackground(bg);
        button.setForeground(fg);
        button.setFocusPainted(false);
        button.setFont(new Font("Segoe UI", Font.BOLD, 12));
        button.setBorder(BorderFactory.createEmptyBorder(10, 16, 10, 16));
        return button;
    }

    private DefaultTableModel readOnlyModel(Object[] columns) {
        return new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int row, int column) { return false; }
        };
    }

    private JTable table(DefaultTableModel model) {
        JTable table = new JTable(model);
        table.setRowHeight(28);
        table.setBackground(PANEL);
        table.setForeground(TEXT);
        table.setGridColor(new Color(40, 50, 70));
        table.setSelectionBackground(new Color(0, 80, 120));
        table.setSelectionForeground(Color.WHITE);
        table.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        table.getTableHeader().setBackground(new Color(12, 16, 24));
        table.getTableHeader().setForeground(CYAN);
        table.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 13));
        table.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        DefaultTableCellRenderer renderer = new DefaultTableCellRenderer();
        renderer.setBackground(PANEL);
        renderer.setForeground(TEXT);
        table.setDefaultRenderer(Object.class, renderer);
        table.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                if (e.getClickCount() == 2 && table == shopTable) addSelectedToCart();
            }
        });
        return table;
    }

    private JScrollPane scroll(Component c) {
        JScrollPane pane = new JScrollPane(c);
        pane.getViewport().setBackground(PANEL);
        pane.setBorder(BorderFactory.createLineBorder(new Color(40, 50, 70)));
        return pane;
    }

    private JPanel wrapStat(String title, JLabel value) {
        JPanel box = new JPanel(new BorderLayout());
        box.setBackground(PANEL);
        box.setBorder(BorderFactory.createCompoundBorder(
            BorderFactory.createLineBorder(PINK),
            BorderFactory.createEmptyBorder(12, 14, 12, 14)));
        box.add(label(title.toUpperCase(), 12, PINK), BorderLayout.NORTH);
        box.add(value, BorderLayout.CENTER);
        return box;
    }

    private JLabel statBox() {
        JLabel value = label("0", 22, TEXT);
        value.setHorizontalAlignment(SwingConstants.LEFT);
        return value;
    }

    private JPanel named(String title, Component field) {
        JPanel p = new JPanel(new BorderLayout(0, 4));
        p.setOpaque(false);
        p.add(label(title, 12, MUTED), BorderLayout.NORTH);
        p.add(field, BorderLayout.CENTER);
        return p;
    }

    private Component gap() {
        return Box.createRigidArea(new Dimension(1, 10));
    }

    private static class SimpleDoc implements javax.swing.event.DocumentListener {
        private final Runnable action;

        SimpleDoc(Runnable action) { this.action = action; }

        @Override public void insertUpdate(javax.swing.event.DocumentEvent e) { action.run(); }
        @Override public void removeUpdate(javax.swing.event.DocumentEvent e) { action.run(); }
        @Override public void changedUpdate(javax.swing.event.DocumentEvent e) { action.run(); }
    }

    static {
        try {
            UIManager.setLookAndFeel(UIManager.getCrossPlatformLookAndFeelClassName());
            UIManager.put("OptionPane.background", PANEL);
            UIManager.put("Panel.background", PANEL);
            UIManager.put("OptionPane.messageForeground", TEXT);
        } catch (Exception ignored) {
            // тёмная тема не критична
        }
    }

    // ───────────── карта пунктов выдачи ─────────────

    /** Простая интерактивная карта: маркеры ПВЗ, зум колесом, перетаскивание, выбор кликом. */
    private final class PickupMap extends JPanel {
        private static final long serialVersionUID = 1L;
        private static final double CENTER_LAT = 55.7522;
        private static final double CENTER_LON = 37.6156;

        private List<PickupPoint> points = new ArrayList<>();
        private double centerLat = CENTER_LAT;
        private double centerLon = CENTER_LON;
        private double pxPerLon = 4000;     // пикселей на 1° долготы
        private PickupPoint selected;
        private PickupPoint hovered;
        private java.util.function.Consumer<PickupPoint> onPick;
        private java.awt.Point pressPoint;
        private double pressLat, pressLon;
        private boolean dragged;

        PickupMap() {
            setBackground(new Color(6, 11, 20));
            setPreferredSize(new Dimension(560, 420));
            setToolTipText("Колесо мыши — масштаб, перетаскивание — сдвиг, клик по маркеру — выбрать пункт");

            MouseAdapter mouse = new MouseAdapter() {
                @Override public void mousePressed(MouseEvent e) {
                    pressPoint = e.getPoint();
                    pressLat = centerLat;
                    pressLon = centerLon;
                    dragged = false;
                }

                @Override public void mouseDragged(MouseEvent e) {
                    if (pressPoint == null) return;
                    int dx = e.getX() - pressPoint.x;
                    int dy = e.getY() - pressPoint.y;
                    if (Math.abs(dx) + Math.abs(dy) > 4) dragged = true;
                    centerLon = pressLon - dx / pxPerLon;
                    centerLat = pressLat + dy / (pxPerLon * latK());
                    repaint();
                }

                @Override public void mouseReleased(MouseEvent e) {
                    if (!dragged) {
                        PickupPoint hit = pointAt(e.getX(), e.getY());
                        if (hit != null && onPick != null) onPick.accept(hit);
                    }
                    pressPoint = null;
                }

                @Override public void mouseMoved(MouseEvent e) {
                    PickupPoint hit = pointAt(e.getX(), e.getY());
                    if (hit != hovered) {
                        hovered = hit;
                        setCursor(java.awt.Cursor.getPredefinedCursor(
                            hit != null ? java.awt.Cursor.HAND_CURSOR : java.awt.Cursor.DEFAULT_CURSOR));
                        repaint();
                    }
                }

                @Override public void mouseWheelMoved(java.awt.event.MouseWheelEvent e) {
                    zoomBy(e.getWheelRotation() < 0 ? 1.25 : 1 / 1.25);
                }
            };
            addMouseListener(mouse);
            addMouseMotionListener(mouse);
            addMouseWheelListener(mouse);
        }

        void setOnPick(java.util.function.Consumer<PickupPoint> callback) {
            this.onPick = callback;
        }

        int getPointCount() { return points.size(); }

        void setPoints(List<PickupPoint> pts, boolean refit) {
            this.points = new ArrayList<>(pts);
            if (selected != null && !points.contains(selected)) selected = null;
            if (refit) fit();
            repaint();
        }

        void setSelected(PickupPoint p) {
            selected = p;
            repaint();
        }

        void zoomBy(double factor) {
            pxPerLon = Math.max(400, Math.min(400000, pxPerLon * factor));
            repaint();
        }

        /** Подгоняет масштаб так, чтобы все пункты были видны. */
        void fit() {
            if (points.isEmpty()) {
                centerLat = CENTER_LAT;
                centerLon = CENTER_LON;
                pxPerLon = 4000;
                repaint();
                return;
            }
            double minLat = 90, maxLat = -90, minLon = 180, maxLon = -180;
            for (PickupPoint p : points) {
                minLat = Math.min(minLat, p.getLat());
                maxLat = Math.max(maxLat, p.getLat());
                minLon = Math.min(minLon, p.getLon());
                maxLon = Math.max(maxLon, p.getLon());
            }
            centerLat = (minLat + maxLat) / 2;
            centerLon = (minLon + maxLon) / 2;
            int w = Math.max(240, getWidth());
            int h = Math.max(200, getHeight());
            double lonSpan = Math.max(0.006, maxLon - minLon);
            double latSpan = Math.max(0.004, maxLat - minLat);
            pxPerLon = Math.min(w * 0.78 / lonSpan, h * 0.78 / (latSpan * latK()));
            repaint();
        }

        private double latK() {
            return 1 / Math.cos(Math.toRadians(centerLat));
        }

        private int sx(double lon) {
            return (int) Math.round(getWidth() / 2.0 + (lon - centerLon) * pxPerLon);
        }

        private int sy(double lat) {
            return (int) Math.round(getHeight() / 2.0 - (lat - centerLat) * pxPerLon * latK());
        }

        private PickupPoint pointAt(int x, int y) {
            PickupPoint best = null;
            double bestDist = 18;
            for (PickupPoint p : points) {
                double d = Math.hypot(sx(p.getLon()) - x, sy(p.getLat()) - y);
                if (d < bestDist) {
                    bestDist = d;
                    best = p;
                }
            }
            return best;
        }

        @Override
        protected void paintComponent(java.awt.Graphics g0) {
            super.paintComponent(g0);
            java.awt.Graphics2D g = (java.awt.Graphics2D) g0;
            g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
            int w = getWidth();
            int h = getHeight();

            java.awt.GradientPaint bgGrad = new java.awt.GradientPaint(0, 0, new Color(11, 20, 34), 0, h, new Color(5, 8, 14));
            g.setPaint(bgGrad);
            g.fillRect(0, 0, w, h);

            // сетка координат
            double step = niceStep();
            g.setStroke(new java.awt.BasicStroke(1f));
            g.setColor(new Color(24, 40, 62));
            double startLon = Math.floor((centerLon - (w / 2.0) / pxPerLon) / step) * step;
            for (double lon = startLon; lon <= centerLon + (w / 2.0) / pxPerLon; lon += step) {
                int x = sx(lon);
                g.drawLine(x, 0, x, h);
            }
            double latHalf = (h / 2.0) / (pxPerLon * latK());
            double startLat = Math.floor((centerLat - latHalf) / step) * step;
            for (double lat = startLat; lat <= centerLat + latHalf; lat += step) {
                int y = sy(lat);
                g.drawLine(0, y, w, y);
            }

            // подписи координат
            g.setFont(getFont().deriveFont(Font.PLAIN, 10f));
            g.setColor(new Color(70, 92, 120));
            g.drawString(String.format("%.2f° с.ш.", centerLat + latHalf - step / 2), 10, 16);
            g.drawString(String.format("%.2f° в.д.", centerLon - (w / 2.0) / pxPerLon + step / 2), 10, h - 10);

            // масштабная линейка
            double kmPerPx = 111.32 * Math.cos(Math.toRadians(centerLat)) / pxPerLon;
            int barPx = 80;
            g.setColor(new Color(120, 150, 185));
            g.drawLine(14, h - 28, 14 + barPx, h - 28);
            g.drawLine(14, h - 32, 14, h - 24);
            g.drawLine(14 + barPx, h - 32, 14 + barPx, h - 24);
            g.drawString(String.format("%.1f км", barPx * kmPerPx), 14, h - 34);

            // маркеры
            for (PickupPoint p : points) {
                int x = sx(p.getLon());
                int y = sy(p.getLat());
                boolean isSelected = p == selected;
                boolean isHovered = p == hovered;
                int r = isSelected ? 10 : 8;

                if (isSelected || isHovered) {
                    g.setColor(new Color(0, 243, 255, 55));
                    g.fillOval(x - r - 9, y - r - 9, (r + 9) * 2, (r + 9) * 2);
                }
                g.setColor(new Color(0, 0, 0, 120));
                g.fillOval(x - r + 1, y - r + 2, r * 2, r * 2);
                g.setColor(isSelected ? Color.WHITE : new Color(0, 243, 255));
                g.fillOval(x - r, y - r, r * 2, r * 2);
                g.setColor(new Color(6, 14, 26));
                g.fillOval(x - 3, y - 3, 6, 6);

                if (isSelected || isHovered) {
                    String name = p.getName();
                    g.setFont(getFont().deriveFont(Font.BOLD, 11f));
                    int tw = g.getFontMetrics().stringWidth(name);
                    int boxX = Math.min(Math.max(6, x - tw / 2 - 8), w - tw - 22);
                    int boxY = y - r - 24;
                    g.setColor(new Color(10, 18, 30, 235));
                    g.fillRoundRect(boxX, boxY, tw + 16, 19, 8, 8);
                    g.setColor(new Color(0, 243, 255, 90));
                    g.drawRoundRect(boxX, boxY, tw + 16, 19, 8, 8);
                    g.setColor(Color.WHITE);
                    g.drawString(name, boxX + 8, boxY + 14);
                }
            }

            if (points.isEmpty()) {
                g.setColor(MUTED);
                g.setFont(getFont().deriveFont(Font.PLAIN, 13f));
                g.drawString("Пункты выдачи не найдены", w / 2 - 80, h / 2);
            }
        }

        /** Шаг сетки, при котором линии не сливаются. */
        private double niceStep() {
            double target = 90 / pxPerLon; // ~90 px между линиями
            double[] steps = {0.002, 0.005, 0.01, 0.02, 0.05, 0.1, 0.2, 0.5, 1, 2, 5};
            for (double s : steps) if (s >= target) return s;
            return 10;
        }
    }

    /** Строка списка ПВЗ: название, адрес, расстояние от центра карты. */
    private final class PickupCell extends JPanel implements javax.swing.ListCellRenderer<PickupPoint> {
        private static final long serialVersionUID = 1L;
        private final JLabel title = label("", 13, TEXT);
        private final JLabel sub = label("", 11, MUTED);
        private final JLabel dist = label("", 11, CYAN);

        PickupCell() {
            setOpaque(true);
            setLayout(new BorderLayout(8, 0));
            setBorder(BorderFactory.createEmptyBorder(7, 10, 7, 10));
            JPanel texts = new JPanel(new GridLayout(0, 1));
            texts.setOpaque(false);
            texts.add(title);
            texts.add(sub);
            add(texts, BorderLayout.CENTER);
            add(dist, BorderLayout.EAST);
        }

        @Override
        public Component getListCellRendererComponent(JList<? extends PickupPoint> list, PickupPoint value,
                                                      int index, boolean isSelected, boolean cellHasFocus) {
            title.setText(value.getName());
            sub.setText(value.getAddress());
            double km = value.distanceKmTo(CENTER_LAT, CENTER_LON);
            dist.setText(String.format("%.1f км", km));
            setBackground(isSelected ? new Color(0, 243, 255, 28) : (index % 2 == 0 ? PANEL : new Color(14, 19, 32)));
            return this;
        }
    }

    private static final double CENTER_LAT = 55.7522;
    private static final double CENTER_LON = 37.6156;

    /** Список ПВЗ с учётом поиска и сортировкой по удалённости от центра города. */
    private List<PickupPoint> sortedPickups(String query) {
        String q = query == null ? "" : query.trim().toLowerCase();
        List<PickupPoint> result = new ArrayList<>();
        for (PickupPoint p : shop.store().getPickupPoints()) {
            String haystack = (p.getName() + " " + p.getAddress() + " " + p.getWorkHours()).toLowerCase();
            if (q.isEmpty() || haystack.contains(q)) result.add(p);
        }
        result.sort((a, b) -> Double.compare(a.distanceKmTo(CENTER_LAT, CENTER_LON), b.distanceKmTo(CENTER_LAT, CENTER_LON)));
        return result;
    }
}

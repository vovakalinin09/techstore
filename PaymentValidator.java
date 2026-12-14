import java.time.YearMonth;

/**
 * Проверка реквизитов оплаты и получателя.
 *
 * Проверяется:
 *  • имя получателя — минимум 2 буквы, без цифр;
 *  • телефон для СБП — 10–11 цифр, приводится к формату +7XXXXXXXXXX;
 *  • номер карты — 16–19 цифр, контрольная сумма Луна, определение платёжной системы;
 *  • срок действия — формат ММ/ГГ, не истёк, не дальше 15 лет вперёд;
 *  • CVC/CVV — ровно 3 цифры.
 *
 * Все сообщения об ошибках готовы к показу пользователю.
 */
public final class PaymentValidator {
    public static final String METHOD_CARD = "CARD";
    public static final String METHOD_SBP = "SBP";

    private PaymentValidator() {}

    /** Итог успешной проверки — то, что можно безопасно записать в заказ. */
    public static final class Result {
        public final String methodCode;
        public final String methodLabel;
        public final String cardMask;
        public final String cardBrand;
        public final String phone;

        Result(String methodCode, String methodLabel, String cardMask, String cardBrand, String phone) {
            this.methodCode = methodCode;
            this.methodLabel = methodLabel;
            this.cardMask = cardMask;
            this.cardBrand = cardBrand;
            this.phone = phone;
        }

        /** «Банковская карта МИР •• 4242» либо «СБП +7 999 123-45-67». */
        public String describe() {
            if (METHOD_CARD.equals(methodCode)) {
                return "Карта " + cardBrand + " " + cardMask;
            }
            return "СБП " + phone;
        }
    }

    public static Result validate(String method, String cardNumber, String expiry,
                                  String cvc, String phone, String recipient) {
        validateRecipient(recipient);
        String normalizedMethod = normalizeMethod(method);

        if (METHOD_SBP.equals(normalizedMethod)) {
            String normalizedPhone = normalizePhone(phone);
            return new Result(METHOD_SBP, "СБП", "", "", normalizedPhone);
        }

        String digits = onlyDigits(cardNumber);
        validateCardNumber(digits);
        validateExpiry(expiry);
        validateCvc(cvc);

        String brand = detectBrand(digits);
        return new Result(METHOD_CARD, "Банковская карта", maskCard(digits), brand, "");
    }

    public static String normalizeMethod(String method) {
        if (method == null) return METHOD_CARD;
        String m = method.trim().toUpperCase();
        if (m.startsWith("SBP") || m.startsWith("СБП") || m.equals("2") || m.equals("QR")) {
            return METHOD_SBP;
        }
        return METHOD_CARD;
    }

    private static void validateRecipient(String recipient) {
        String name = recipient == null ? "" : recipient.trim();
        if (name.length() < 2) {
            throw new IllegalArgumentException("Укажите имя и фамилию получателя");
        }
        if (name.chars().anyMatch(Character::isDigit)) {
            throw new IllegalArgumentException("Имя получателя не должно содержать цифры");
        }
        long letters = name.chars().filter(Character::isLetter).count();
        if (letters < 2) {
            throw new IllegalArgumentException("Имя получателя должно содержать буквы");
        }
    }

    public static String normalizePhone(String phone) {
        String digits = onlyDigits(phone);
        if (digits.length() == 11 && (digits.charAt(0) == '7' || digits.charAt(0) == '8')) {
            digits = digits.substring(1);
        }
        if (digits.length() != 10) {
            throw new IllegalArgumentException("Телефон для СБП должен содержать 10 цифр (например, 9991234567)");
        }
        if (digits.charAt(0) == '0') {
            throw new IllegalArgumentException("Некорректный код оператора в номере телефона");
        }
        return "+7 " + digits.substring(0, 3) + " " + digits.substring(3, 6) + "-"
            + digits.substring(6, 8) + "-" + digits.substring(8, 10);
    }

    private static void validateCardNumber(String digits) {
        if (digits.isEmpty()) {
            throw new IllegalArgumentException("Введите номер карты");
        }
        if (digits.length() < 16 || digits.length() > 19) {
            throw new IllegalArgumentException("Номер карты должен содержать 16–19 цифр");
        }
        if (digits.chars().distinct().count() == 1) {
            throw new IllegalArgumentException("Некорректный номер карты");
        }
        if (!luhnValid(digits)) {
            throw new IllegalArgumentException("Номер карты не проходит проверку контрольной суммы");
        }
    }

    private static void validateExpiry(String expiry) {
        String value = expiry == null ? "" : expiry.trim();
        if (!value.matches("(0[1-9]|1[0-2])/\\d{2}")) {
            throw new IllegalArgumentException("Срок действия должен быть в формате ММ/ГГ");
        }
        int month = Integer.parseInt(value.substring(0, 2));
        int year = 2000 + Integer.parseInt(value.substring(3, 5));
        YearMonth cardMonth = YearMonth.of(year, month);
        YearMonth now = YearMonth.now();
        if (cardMonth.isBefore(now)) {
            throw new IllegalArgumentException("Срок действия карты истёк");
        }
        if (cardMonth.isAfter(now.plusYears(15))) {
            throw new IllegalArgumentException("Слишком далёкий срок действия карты");
        }
    }

    private static void validateCvc(String cvc) {
        String value = cvc == null ? "" : cvc.trim();
        if (!value.matches("\\d{3}")) {
            throw new IllegalArgumentException("CVC/CVV код должен состоять из 3 цифр");
        }
    }

    /** Алгоритм Луна. */
    public static boolean luhnValid(String digits) {
        int sum = 0;
        boolean doubleDigit = false;
        for (int i = digits.length() - 1; i >= 0; i--) {
            int n = digits.charAt(i) - '0';
            if (doubleDigit) {
                n *= 2;
                if (n > 9) n -= 9;
            }
            sum += n;
            doubleDigit = !doubleDigit;
        }
        return sum % 10 == 0;
    }

    public static String detectBrand(String digits) {
        if (digits == null || digits.length() < 4) return "Банковская";
        int prefix4 = Integer.parseInt(digits.substring(0, 4));
        int prefix2 = Integer.parseInt(digits.substring(0, 2));
        if (prefix4 >= 2200 && prefix4 <= 2204) return "МИР";
        if (digits.charAt(0) == '4') return "VISA";
        if ((prefix2 >= 51 && prefix2 <= 55) || (prefix4 >= 2221 && prefix4 <= 2720)) return "Mastercard";
        if (prefix2 == 35) return "JCB";
        if (prefix2 == 62) return "UnionPay";
        return "Банковская";
    }

    /** «•• 4242» — в заказе и в интерфейсе видна только последняя четвёрка. */
    public static String maskCard(String digits) {
        if (digits == null || digits.length() < 4) return "";
        return "•• " + digits.substring(digits.length() - 4);
    }

    /** Группировка номера по 4 цифры для поля ввода. */
    public static String formatCardNumber(String digits) {
        String d = onlyDigits(digits);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < d.length(); i++) {
            if (i > 0 && i % 4 == 0) sb.append(' ');
            sb.append(d.charAt(i));
        }
        return sb.toString();
    }

    public static String onlyDigits(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c >= '0' && c <= '9') sb.append(c);
        }
        return sb.toString();
    }
}

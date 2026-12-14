/**
 * Минималистичный построитель JSON без внешних зависимостей.
 * Убирает ручную склейку строк с экранированием по всему проекту.
 *
 * Пример:
 *   Json.obj().put("ok", true).put("total", 1990.5).endObject().toString();
 */
public final class Json {
    private final StringBuilder sb = new StringBuilder(256);
    private boolean needComma = false;

    public static Json obj() {
        return new Json().openObject();
    }

    private Json openObject() {
        sb.append('{');
        needComma = false;
        return this;
    }

    public Json endObject() {
        sb.append('}');
        needComma = true;
        return this;
    }

    public Json beginArray(String key) {
        key(key);
        sb.append('[');
        needComma = false;
        return this;
    }

    public Json endArray() {
        sb.append(']');
        needComma = true;
        return this;
    }

    /** Открывает объект как элемент массива. */
    public Json entry() {
        if (needComma) sb.append(',');
        sb.append('{');
        needComma = false;
        return this;
    }

    /** Открывает вложенный объект как значение ключа. */
    public Json object(String key) {
        key(key);
        return openObject();
    }

    public Json key(String k) {
        if (needComma) sb.append(',');
        sb.append('"').append(escape(k)).append("\":");
        needComma = false;
        return this;
    }

    public Json put(String key, String value) {
        key(key);
        if (value == null) sb.append("null");
        else sb.append('"').append(escape(value)).append('"');
        needComma = true;
        return this;
    }

    public Json put(String key, double value) {
        key(key);
        sb.append(value);
        needComma = true;
        return this;
    }

    public Json put(String key, long value) {
        key(key);
        sb.append(value);
        needComma = true;
        return this;
    }

    public Json put(String key, int value) {
        key(key);
        sb.append(value);
        needComma = true;
        return this;
    }

    public Json put(String key, boolean value) {
        key(key);
        sb.append(value);
        needComma = true;
        return this;
    }

    /** Денежные значения — всегда два знака после точки, локаль не влияет. */
    public Json putMoney(String key, double value) {
        key(key);
        sb.append(String.format(java.util.Locale.US, "%.2f", value));
        needComma = true;
        return this;
    }

    /** Значение произвольной структуры (уже готовый JSON-фрагмент). */
    public Json raw(String json) {
        if (needComma) sb.append(',');
        sb.append(json == null ? "null" : json);
        needComma = true;
        return this;
    }

    @Override
    public String toString() {
        return sb.toString();
    }

    public static String escape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': out.append("\\\""); break;
                case '\\': out.append("\\\\"); break;
                case '\n': out.append("\\n"); break;
                case '\r': out.append("\\r"); break;
                case '\t': out.append("\\t"); break;
                default:
                    if (c < 0x20) out.append(String.format("\\u%04x", (int) c));
                    else out.append(c);
            }
        }
        return out.toString();
    }

    public static String error(String message) {
        return Json.obj().put("ok", false).put("error", message).endObject().toString();
    }

    public static String ok() {
        return Json.obj().put("ok", true).endObject().toString();
    }
}

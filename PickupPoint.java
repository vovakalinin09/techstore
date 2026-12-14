/**
 * Пункт выдачи заказов (ПВЗ) с координатами для отображения на карте.
 */
public class PickupPoint {
    private final int id;
    private String name;
    private String address;
    private String workHours;
    private double lat;
    private double lon;

    public PickupPoint(int id, String name, String address, String workHours, double lat, double lon) {
        this.id = id;
        this.name = trim(name);
        this.address = trim(address);
        this.workHours = (workHours == null || workHours.isBlank()) ? "10:00 - 21:00" : workHours.trim();
        this.lat = lat;
        this.lon = lon;
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    public int getId() { return id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = trim(name); }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = trim(address); }

    public String getWorkHours() { return workHours; }
    public void setWorkHours(String workHours) {
        this.workHours = (workHours == null || workHours.isBlank()) ? "10:00 - 21:00" : workHours.trim();
    }

    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }

    public double getLon() { return lon; }
    public void setLon(double lon) { this.lon = lon; }

    public boolean hasCoordinates() {
        return lat >= -90 && lat <= 90 && lon >= -180 && lon <= 180 && !(lat == 0 && lon == 0);
    }

    /** Короткое представление для заказа: «Название (адрес)». */
    public String describe() {
        return name + " (" + address + ")";
    }

    /** Расстояние до точки в километрах (формула гаверсинуса). */
    public double distanceKmTo(double otherLat, double otherLon) {
        final double earthRadius = 6371.0;
        double dLat = Math.toRadians(otherLat - lat);
        double dLon = Math.toRadians(otherLon - lon);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
            + Math.cos(Math.toRadians(lat)) * Math.cos(Math.toRadians(otherLat))
            * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return earthRadius * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}

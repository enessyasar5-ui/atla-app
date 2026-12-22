package com.startup.social.dto;

/** Sürücünün canlı konumu — /app/trip/{tripId}/location ile gönderilir, /topic/trip/{tripId}/location ile yayınlanır. */
public class TripLocationDTO {

    private double latitude;
    private double longitude;
    private Double heading;
    private Long tripId;
    /** Sunucu yazar: araç planlanan yoldan ayrıldı. */
    private boolean offRoute;

    public double getLatitude() { return latitude; }
    public void setLatitude(double latitude) { this.latitude = latitude; }

    public double getLongitude() { return longitude; }
    public void setLongitude(double longitude) { this.longitude = longitude; }

    public Double getHeading() { return heading; }
    public void setHeading(Double heading) { this.heading = heading; }

    public boolean isOffRoute() { return offRoute; }
    public void setOffRoute(boolean offRoute) { this.offRoute = offRoute; }

    public Long getTripId() { return tripId; }
    public void setTripId(Long tripId) { this.tripId = tripId; }
}

package com.call91.global.common;

public class GeoUtil {

    private static final double EARTH_RADIUS_KM = 6371.0;

    /**
     * Haversine 공식을 사용하여 두 좌표 간의 거리를 계산합니다.
     *
     * @param lat1 출발지 위도
     * @param lng1 출발지 경도
     * @param lat2 도착지 위도
     * @param lng2 도착지 경도
     * @return 거리 (km)
     */
    public static double calculateDistance(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);

        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);

        double c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));

        return EARTH_RADIUS_KM * c;
    }

    /**
     * 거리(km)와 평균 속도(km/h)를 기반으로 예상 도착 시간(분)을 계산합니다.
     *
     * @param distanceKm 거리 (km)
     * @param averageSpeedKmh 평균 속도 (km/h), 기본값 60km/h (응급차량 평균 속도)
     * @return 예상 도착 시간 (분)
     */
    public static int calculateEta(double distanceKm, double averageSpeedKmh) {
        if (averageSpeedKmh <= 0) {
            averageSpeedKmh = 60.0; // 기본값
        }
        double hours = distanceKm / averageSpeedKmh;
        return (int) Math.ceil(hours * 60);
    }

    /**
     * 거리(km)를 기반으로 예상 도착 시간(분)을 계산합니다. (기본 속도: 60km/h)
     *
     * @param distanceKm 거리 (km)
     * @return 예상 도착 시간 (분)
     */
    public static int calculateEta(double distanceKm) {
        return calculateEta(distanceKm, 60.0);
    }
}

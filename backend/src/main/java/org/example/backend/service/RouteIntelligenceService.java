package org.example.backend.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.example.backend.config.OperationalConfigProperties;
import org.example.backend.dto.RouteAndEcoDtos.*;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class RouteIntelligenceService {

    private final OperationalConfigProperties config;
    private final ObjectMapper objectMapper;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    private static final Map<String, LatLng> KNOWN_CITIES = Map.ofEntries(
            Map.entry("coimbatore", new LatLng(11.0168, 76.9558)),
            Map.entry("chennai", new LatLng(13.0827, 80.2707)),
            Map.entry("bengaluru", new LatLng(12.9716, 77.5946)),
            Map.entry("bangalore", new LatLng(12.9716, 77.5946)),
            Map.entry("salem", new LatLng(11.6643, 78.1460)),
            Map.entry("madurai", new LatLng(9.9252, 78.1198)),
            Map.entry("kochi", new LatLng(9.9312, 76.2673)),
            Map.entry("cochin", new LatLng(9.9312, 76.2673)),
            Map.entry("hyderabad", new LatLng(17.3850, 78.4867)),
            Map.entry("mumbai", new LatLng(19.0760, 72.8777)),
            Map.entry("pune", new LatLng(18.5204, 73.8567)),
            Map.entry("delhi", new LatLng(28.6139, 77.2090)),
            Map.entry("new delhi", new LatLng(28.6139, 77.2090)),
            Map.entry("ahmedabad", new LatLng(23.0225, 72.5714)),
            Map.entry("kolkata", new LatLng(22.5726, 88.3639)),
            Map.entry("trichy", new LatLng(10.7905, 78.7047)),
            Map.entry("tiruchirappalli", new LatLng(10.7905, 78.7047)),
            Map.entry("erode", new LatLng(11.3410, 77.7172)),
            Map.entry("hosur", new LatLng(12.7409, 77.8253)),
            Map.entry("vellore", new LatLng(12.9165, 79.1325)),
            Map.entry("mysuru", new LatLng(12.2958, 76.6394)),
            Map.entry("mysore", new LatLng(12.2958, 76.6394)),
            Map.entry("tiruppur", new LatLng(11.1085, 77.3411)),
            Map.entry("visakhapatnam", new LatLng(17.6868, 83.2185)),
            Map.entry("nagpur", new LatLng(21.1458, 79.0882)),
            Map.entry("jaipur", new LatLng(26.9124, 75.7873)),
            Map.entry("surat", new LatLng(21.1702, 72.8311))
    );

    public RouteEstimateResponse estimateRoute(RouteEstimateRequest request) {
        LatLng src = (request.sourceLat() != null && request.sourceLng() != null)
                ? new LatLng(request.sourceLat(), request.sourceLng())
                : resolveCoordinates(request.source());

        LatLng dst = (request.destLat() != null && request.destLng() != null)
                ? new LatLng(request.destLat(), request.destLng())
                : resolveCoordinates(request.destination());

        if (src != null && dst != null) {
            RouteEstimateResponse osrm = tryOsrmRoute(request.source(), request.destination(), src, dst);
            if (osrm != null) {
                return osrm;
            }
            return buildHaversineFallback(request.source(), request.destination(), src, dst,
                    "External OSRM service unavailable; distance and travel time estimated using geodesic road-factor (1.22x).");
        }

        // Fallback coordinates if neither Nominatim nor gazetteer could resolve an unknown place name
        LatLng safeSrc = src != null ? src : new LatLng(11.0168, 76.9558);
        LatLng safeDst = dst != null ? dst : new LatLng(13.0827, 80.2707);
        return buildHaversineFallback(request.source(), request.destination(), safeSrc, safeDst,
                "Could not geocode one or more locations externally; showing estimated fallback route.");
    }

    public LatLng resolveKnownCityOrNull(String query) {
        if (query == null || query.isBlank()) return null;
        String normalized = query.trim().toLowerCase();
        for (var entry : KNOWN_CITIES.entrySet()) {
            if (normalized.equals(entry.getKey()) || normalized.contains(entry.getKey())) {
                return entry.getValue();
            }
        }
        return null;
    }

    private LatLng resolveCoordinates(String query) {
        LatLng known = resolveKnownCityOrNull(query);
        if (known != null) return known;
        return tryNominatimGeocode(query.trim());
    }

    private LatLng tryNominatimGeocode(String place) {
        try {
            String encoded = URLEncoder.encode(place, StandardCharsets.UTF_8);
            String url = config.getRoutingNominatimBaseUrl() + "/search?format=json&limit=1&q=" + encoded;
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(3))
                    .header("User-Agent", "TransitOps-FleetPlatform/1.0")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                JsonNode arr = objectMapper.readTree(resp.body());
                if (arr.isArray() && !arr.isEmpty()) {
                    double lat = arr.get(0).path("lat").asDouble();
                    double lon = arr.get(0).path("lon").asDouble();
                    return new LatLng(lat, lon);
                }
            }
        } catch (Exception ignored) {
            // Graceful fallback handled by caller
        }
        return null;
    }

    private RouteEstimateResponse tryOsrmRoute(String sourceName, String destName, LatLng src, LatLng dst) {
        try {
            String url = String.format("%s/route/v1/driving/%.6f,%.6f;%.6f,%.6f?alternatives=true&overview=full&geometries=geojson",
                    config.getRoutingOsrmBaseUrl(), src.lng(), src.lat(), dst.lng(), dst.lat());
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(4))
                    .header("User-Agent", "TransitOps-FleetPlatform/1.0")
                    .GET()
                    .build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
            if (resp.statusCode() == 200) {
                JsonNode root = objectMapper.readTree(resp.body());
                JsonNode routes = root.path("routes");
                if (routes.isArray() && !routes.isEmpty()) {
                    List<RouteAlternative> alternatives = new ArrayList<>();
                    int limit = Math.min(3, routes.size());
                    for (int i = 0; i < limit; i++) {
                        JsonNode ri = routes.get(i);
                        double dKm = FleetMetricsHelper.round2(ri.path("distance").asDouble() / 1000.0);
                        double durMin = FleetMetricsHelper.round2(ri.path("duration").asDouble() / 60.0);
                        List<LatLng> pts = extractCoords(ri.path("geometry").path("coordinates"), src, dst);
                        String label = i == 0 ? "Fastest Highway Route" : "Alternate Corridor #" + i;
                        alternatives.add(new RouteAlternative(i + 1, label, dKm, durMin, pts));
                    }

                    RouteAlternative primary = alternatives.get(0);
                    return new RouteEstimateResponse(
                            sourceName, destName,
                            src.lat(), src.lng(), dst.lat(), dst.lng(),
                            primary.distanceKm(), primary.durationMinutes(), primary.pathCoordinates(),
                            alternatives,
                            "OSRM_OPENSTREETMAP", false,
                            alternatives.size() > 1
                                    ? String.format("Found %d live driving corridors via OSRM.", alternatives.size())
                                    : "Live driving route retrieved via OSRM."
                    );
                }
            }
        } catch (Exception ignored) {
            // Graceful fallback
        }
        return null;
    }

    private List<LatLng> extractCoords(JsonNode coordArray, LatLng src, LatLng dst) {
        List<LatLng> coords = new ArrayList<>();
        if (coordArray.isArray()) {
            for (JsonNode pt : coordArray) {
                coords.add(new LatLng(pt.get(1).asDouble(), pt.get(0).asDouble()));
            }
        }
        return coords.isEmpty() ? List.of(src, dst) : coords;
    }

    private RouteEstimateResponse buildHaversineFallback(
            String sourceName,
            String destName,
            LatLng src,
            LatLng dst,
            String notice
    ) {
        double straightKm = haversineKm(src.lat(), src.lng(), dst.lat(), dst.lng());
        double roadKm = FleetMetricsHelper.round2(Math.max(10.0, straightKm * 1.22));
        double altKm = FleetMetricsHelper.round2(Math.max(12.0, straightKm * 1.32));
        // Commercial freight avg speed ~52 km/h including stops
        double durationMin = FleetMetricsHelper.round2((roadKm / 52.0) * 60.0);
        double altDurationMin = FleetMetricsHelper.round2((altKm / 50.0) * 60.0);

        LatLng mid = new LatLng((src.lat() + dst.lat()) / 2.0, (src.lng() + dst.lng()) / 2.0);
        LatLng altMid = new LatLng((src.lat() + dst.lat()) / 2.0 + 0.18, (src.lng() + dst.lng()) / 2.0 - 0.18);
        List<LatLng> mainPath = List.of(src, mid, dst);
        List<LatLng> altPath = List.of(src, altMid, dst);

        List<RouteAlternative> alternatives = List.of(
                new RouteAlternative(1, "Primary Estimated Corridor", roadKm, durationMin, mainPath),
                new RouteAlternative(2, "Alternate Regional Bypass (Est.)", altKm, altDurationMin, altPath)
        );

        return new RouteEstimateResponse(
                sourceName, destName,
                src.lat(), src.lng(), dst.lat(), dst.lng(),
                roadKm, durationMin, mainPath,
                alternatives,
                "LOCAL_HAVERSINE_FALLBACK", true, notice
        );
    }

    private double haversineKm(double lat1, double lon1, double lat2, double lon2) {
        final double R = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return R * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}


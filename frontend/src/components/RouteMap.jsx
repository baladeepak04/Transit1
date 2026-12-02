import { useEffect, useRef } from 'react';
import L from 'leaflet';
import 'leaflet/dist/leaflet.css';
import { useTheme } from '../context/ThemeContext';
import { Chip } from './ui';
import { number } from '../lib/format';

export default function RouteMap({
  route,
  activeAlternativeIndex = 0,
  corridors,
  height = 270,
  onSelectCorridor,
}) {
  const { theme } = useTheme();
  const containerRef = useRef(null);
  const mapRef = useRef(null);
  const tileRef = useRef(null);

  useEffect(() => {
    if (!containerRef.current) return;

    if (!mapRef.current) {
      mapRef.current = L.map(containerRef.current, {
        zoomControl: true,
        scrollWheelZoom: false,
      }).setView([13.0, 78.0], 6);
    }

    const map = mapRef.current;
    if (!tileRef.current) {
      // Esri World Street Map renders clean English labels without requiring any API key
      tileRef.current = L.tileLayer(
        'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}',
        {
          attribution: 'Tiles © Esri · OSRM',
          maxZoom: 18,
        }
      ).addTo(map);
    }

    const layerGroup = L.layerGroup().addTo(map);
    const boundsPoints = [];

    if (route && route.sourceLat && route.destLat) {
      const src = [route.sourceLat, route.sourceLng];
      const dst = [route.destLat, route.destLng];
      boundsPoints.push(src, dst);

      const alts = Array.isArray(route.alternatives) && route.alternatives.length > 0
        ? route.alternatives
        : [{
            index: 1,
            label: 'Primary Route',
            distanceKm: route.distanceKm,
            durationMinutes: route.durationMinutes,
            pathCoordinates: route.pathCoordinates,
          }];

      // Draw unselected alternatives first in subtle dashed slate
      alts.forEach((alt, idx) => {
        if (idx === activeAlternativeIndex) return;
        const pts = Array.isArray(alt.pathCoordinates) && alt.pathCoordinates.length > 1
          ? alt.pathCoordinates.map((p) => [p.lat, p.lng])
          : [src, dst];
        L.polyline(pts, {
          color: '#94A3B8',
          weight: 3,
          opacity: 0.65,
          dashArray: '6 6',
        })
          .bindTooltip(`${alt.label}: ${number(alt.distanceKm, 1)} km`)
          .addTo(layerGroup);
      });

      const selectedAlt = alts[activeAlternativeIndex] || alts[0];
      const coords =
        Array.isArray(selectedAlt.pathCoordinates) && selectedAlt.pathCoordinates.length > 1
          ? selectedAlt.pathCoordinates.map((p) => [p.lat, p.lng])
          : [src, dst];

      const polyline = L.polyline(coords, {
        color: route.isEstimatedFallback ? '#F59E0B' : '#4F46E5',
        weight: 4.5,
        opacity: 0.95,
        dashArray: route.isEstimatedFallback ? '8 6' : undefined,
      }).addTo(layerGroup);

      L.circleMarker(src, {
        radius: 8,
        color: '#FFFFFF',
        weight: 2.5,
        fillColor: '#10B981',
        fillOpacity: 1,
      })
        .bindPopup(`<b>Origin:</b> ${route.source || 'Source'}`)
        .bindTooltip(route.source || 'Origin', { direction: 'top', offset: [0, -6] })
        .addTo(layerGroup);

      L.circleMarker(dst, {
        radius: 8,
        color: '#FFFFFF',
        weight: 2.5,
        fillColor: '#6366F1',
        fillOpacity: 1,
      })
        .bindPopup(`<b>Destination:</b> ${route.destination || 'Destination'}`)
        .bindTooltip(route.destination || 'Destination', { direction: 'top', offset: [0, -6] })
        .addTo(layerGroup);

      map.fitBounds(polyline.getBounds(), { padding: [36, 36] });
      setTimeout(() => map.invalidateSize(), 120);
    } else if (Array.isArray(corridors) && corridors.length > 0) {
      corridors.forEach((c) => {
        const src = [c.sourceLat, c.sourceLng];
        const dst = [c.destLat, c.destLng];
        boundsPoints.push(src, dst);

        const isLive = c.status === 'DISPATCHED';
        const line = L.polyline([src, dst], {
          color: isLive ? '#F59E0B' : c.status === 'COMPLETED' ? '#10B981' : '#6366F1',
          weight: isLive ? 4.5 : 3,
          opacity: isLive ? 0.95 : 0.72,
          dashArray: isLive ? undefined : '6 5',
        }).addTo(layerGroup);

        line.bindPopup(
          `<b>#${c.tripId} ${c.source} → ${c.destination}</b><br/>${c.registrationNumber} (${c.driverName})<br/>${c.status} · ${number(c.distanceKm)} km`
        );
        if (onSelectCorridor) {
          line.on('click', () => onSelectCorridor(c));
        }

        L.circleMarker(src, {
          radius: isLive ? 7 : 5.5,
          color: '#FFFFFF',
          weight: 2,
          fillColor: isLive ? '#F59E0B' : '#10B981',
          fillOpacity: 1,
        })
          .bindTooltip(c.source, { direction: 'top', offset: [0, -6] })
          .addTo(layerGroup);

        L.circleMarker(dst, {
          radius: isLive ? 7 : 5.5,
          color: '#FFFFFF',
          weight: 2,
          fillColor: '#4F46E5',
          fillOpacity: 1,
        })
          .bindTooltip(c.destination, { direction: 'top', offset: [0, -6] })
          .addTo(layerGroup);
      });

      if (boundsPoints.length > 0) {
        map.fitBounds(boundsPoints, { padding: [36, 36] });
        setTimeout(() => map.invalidateSize(), 120);
      }
    }

    return () => {
      layerGroup.remove();
    };
  }, [route, activeAlternativeIndex, corridors, theme, onSelectCorridor]);

  useEffect(() => {
    return () => {
      if (mapRef.current) {
        mapRef.current.remove();
        mapRef.current = null;
      }
      tileRef.current = null;
    };
  }, []);

  const activeAlt = route?.alternatives?.[activeAlternativeIndex];
  const distKm = activeAlt ? activeAlt.distanceKm : route?.distanceKm;
  const durMin = activeAlt ? activeAlt.durationMinutes : route?.durationMinutes;
  const hours = durMin ? Math.floor(durMin / 60) : 0;
  const mins = durMin ? Math.round(durMin % 60) : 0;

  return (
    <div className="route-map-wrap">
      {route && (
        <div className="route-map-meta">
          <div>
            <strong>{route.source} → {route.destination}</strong>
            <span className="mono" style={{ marginLeft: 10 }}>
              {number(distKm, 1)} km · ~{hours}h {mins}m
            </span>
          </div>
          <Chip tone={route.isEstimatedFallback ? 'amber' : 'blue'}>
            {route.isEstimatedFallback ? 'Fallback geodesic estimate' : 'OSRM English Map'}
          </Chip>
        </div>
      )}
      <div
        ref={containerRef}
        className={`osm-map-box ${theme === 'dark' ? 'osm-dark' : ''}`}
        style={{ height, width: '100%', borderRadius: 12, border: '1px solid var(--line)', overflow: 'hidden' }}
      />
      {route?.notice && <div className="row-sub" style={{ marginTop: 4 }}>{route.notice}</div>}
    </div>
  );
}

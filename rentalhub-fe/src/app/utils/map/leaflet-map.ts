import type { DivIcon, LayerGroup, Map as LeafletMap } from 'leaflet';

/**
 * Tile bản đồ dùng Esri World Street Map.
 *
 * Không dùng trực tiếp tile.openstreetmap.org vì tên miền này không phân giải
 * được ở một số mạng; CARTO hiện yêu cầu API key nên tile chỉ hiện watermark.
 */
export const OSM_TILE_URL =
  'https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/{z}/{y}/{x}';
export const OSM_ATTRIBUTION =
  'Tiles &copy; <a href="https://www.esri.com/">Esri</a> &mdash; Esri, DeLorme, NAVTEQ';
/** Thêm lớp tile bản đồ dùng chung cho các bản đồ Leaflet. */
export function addOsmTiles(leaflet: typeof import('leaflet'), map: LeafletMap): void {
  leaflet
    .tileLayer(OSM_TILE_URL, {
      maxZoom: 19,
      attribution: OSM_ATTRIBUTION
    })
    .addTo(map);
}

/** Ghim xanh đánh dấu vị trí nhà trọ. */
export function createHostelPinIcon(leaflet: typeof import('leaflet')): DivIcon {
  return leaflet.divIcon({
    className: '',
    iconSize: [34, 44],
    iconAnchor: [17, 42],
    html: `
      <span style="display:grid;place-items:center;width:34px;height:34px;border:2px solid #fff;border-radius:50% 50% 50% 0;background:#0f766e;box-shadow:0 8px 18px -6px rgba(15,118,110,.65);transform:rotate(-45deg)">
        <svg viewBox="0 0 24 24" width="17" height="17" fill="none" stroke="#fff" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" style="transform:rotate(45deg)">
          <path d="M3 21h18"></path>
          <path d="M5 21V8l7-5 7 5v13"></path>
          <path d="M9 21v-7h6v7"></path>
        </svg>
      </span>
    `
  });
}

/** Chấm xanh dương hiển thị vị trí hiện tại của người dùng. */
export function addUserLocationLayer(
  leaflet: typeof import('leaflet'),
  map: LeafletMap,
  latitude: number,
  longitude: number
): LayerGroup {
  const layer = leaflet.layerGroup().addTo(map);

  leaflet
    .circleMarker([latitude, longitude], {
      radius: 18,
      stroke: false,
      fillColor: '#2563eb',
      fillOpacity: 0.14,
      interactive: false
    })
    .addTo(layer);

  leaflet
    .circleMarker([latitude, longitude], {
      radius: 7,
      color: '#ffffff',
      weight: 2,
      fillColor: '#2563eb',
      fillOpacity: 1
    })
    .addTo(layer)
    .bindTooltip('Vị trí hiện tại của bạn', { direction: 'top', offset: [0, -8] });

  return layer;
}

/** Khoảng cách đường chim bay giữa hai tọa độ, đơn vị km. */
export function distanceKm(
  latitude1: number,
  longitude1: number,
  latitude2: number,
  longitude2: number
): number {
  const earthRadiusKm = 6371;
  const toRadians = (degrees: number) => (degrees * Math.PI) / 180;
  const latitudeDelta = toRadians(latitude2 - latitude1);
  const longitudeDelta = toRadians(longitude2 - longitude1);
  const a =
    Math.sin(latitudeDelta / 2) ** 2 +
    Math.cos(toRadians(latitude1)) *
      Math.cos(toRadians(latitude2)) *
      Math.sin(longitudeDelta / 2) ** 2;

  return earthRadiusKm * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
}

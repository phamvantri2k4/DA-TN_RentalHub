import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  ElementRef,
  EventEmitter,
  Inject,
  Input,
  OnChanges,
  OnDestroy,
  Output,
  PLATFORM_ID,
  SimpleChanges,
  ViewChild,
  signal
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import type { LayerGroup, Map as LeafletMap, Marker } from 'leaflet';

import type { SelectedLocation } from '../../models/location.model';
import {
  addressNamesMatch,
  parseAddress,
  stripAddressUnitPrefix
} from '../../utils/address/address';
import {
  addOsmTiles,
  addUserLocationLayer,
  createHostelPinIcon
} from '../../utils/map/leaflet-map';
import {
  buildLegacyMapQueries,
  resolveLegacyMapArea
} from '../../utils/map/legacy-map-address';
import { searchAddresses, type GeocodeAddress } from '../../utils/map/photon';

type NominatimResult = GeocodeAddress;

const VIETNAM_CENTER: [number, number] = [16.047079, 108.20623];
const GEOCODE_DEBOUNCE_MS = 900;

/**
 * Bản đồ chọn vị trí nhúng trực tiếp trong form tạo nhà trọ.
 * Tự động tìm tọa độ từ địa chỉ đã nhập; người dùng vẫn có thể kéo ghim,
 * bấm trên bản đồ hoặc lấy vị trí hiện tại để chỉnh lại.
 */
@Component({
  selector: 'app-location-map',
  templateUrl: './location-map.html',
  styleUrl: './location-map.css'
})
export class LocationMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() address = '';
  @Input() latitude: number | null = null;
  @Input() longitude: number | null = null;
  @Input() disabled = false;

  @Output() locationChange = new EventEmitter<SelectedLocation | null>();

  @ViewChild('mapContainer', { static: true }) private mapContainer!: ElementRef<HTMLDivElement>;

  readonly mapLoading = signal(true);
  readonly mapError = signal('');
  readonly geocoding = signal(false);
  readonly locating = signal(false);
  readonly hint = signal('Nhập địa chỉ để tự động ghim vị trí nhà trọ.');
  readonly selectionSource = signal<'address' | 'manual' | 'current' | null>(null);

  private leaflet: typeof import('leaflet') | null = null;
  private map: LeafletMap | null = null;
  private marker: Marker | null = null;
  private userLocationLayer: LayerGroup | null = null;
  private geocodeTimer: number | null = null;
  private geocodeController: AbortController | null = null;
  private requestSerial = 0;
  private initialized = false;
  private destroyed = false;
  private resizeObserver: ResizeObserver | null = null;
  private tileLoadFailed = false;

  constructor(
    @Inject(PLATFORM_ID) private platformId: object,
    private cdr: ChangeDetectorRef
  ) {}

  get hasSelection(): boolean {
    return this.latitude !== null && this.longitude !== null;
  }

  get coordinateText(): string {
    if (!this.hasSelection) return '';
    return `${this.latitude!.toFixed(7)}, ${this.longitude!.toFixed(7)}`;
  }

  get mapsUrl(): string {
    if (!this.hasSelection) return '';
    return `https://www.google.com/maps/search/?api=1&query=${this.latitude},${this.longitude}`;
  }

  get selectionLabel(): string {
    switch (this.selectionSource()) {
      case 'address':
        return 'Đã ghim theo địa chỉ';
      case 'current':
        return 'Đã ghim theo vị trí hiện tại';
      default:
        return 'Vị trí đã chọn trên bản đồ';
    }
  }

  async ngAfterViewInit(): Promise<void> {
    if (!isPlatformBrowser(this.platformId)) return;

    try {
      const leaflet = await import('leaflet');
      if (this.destroyed) return;

      this.leaflet = leaflet;
      const initial = this.inputCoordinates() ?? VIETNAM_CENTER;

      this.map = leaflet.map(this.mapContainer.nativeElement, {
        center: initial,
        zoom: this.hasSelection ? 16 : 5,
        zoomControl: true,
        // Cho phép cuộn chuột/chụm touchpad để zoom trực tiếp trên bản đồ.
        // Tăng wheelPxPerZoomLevel để một nấc chuột không nhảy quá nhiều cấp,
        // đồng thời giữ thao tác mượt hơn trên touchpad.
        scrollWheelZoom: true,
        wheelDebounceTime: 50,
        wheelPxPerZoomLevel: 120,
        touchZoom: true
      });

      addOsmTiles(leaflet, this.map);
      this.map.on('tileerror', () => {
        this.tileLoadFailed = true;
        this.hint.set('Không tải được ảnh bản đồ. Kiểm tra kết nối mạng rồi thử tải lại trang.');
        this.cdr.markForCheck();
      });
      this.map.on('tileload', () => {
        if (!this.tileLoadFailed) return;
        this.tileLoadFailed = false;
        if (!this.hasSelection) this.hint.set('Nhập địa chỉ để tự động ghim vị trí nhà trọ.');
        this.cdr.markForCheck();
      });

      this.map.on('click', (event) => {
        if (this.disabled) return;
        this.cancelGeocode();
        this.setPoint(event.latlng.lat, event.latlng.lng, 'manual');
      });

      this.mapLoading.set(false);
      this.resizeObserver = new ResizeObserver(() => this.map?.invalidateSize());
      this.resizeObserver.observe(this.mapContainer.nativeElement);
      // Leaflet cần kích thước thật của vùng chứa sau khi form/grid layout hoàn tất.
      window.requestAnimationFrame(() => this.map?.invalidateSize({ pan: false }));
      window.setTimeout(() => this.map?.invalidateSize({ pan: false }), 250);
      this.initialized = true;
      this.syncMarkerFromInputs();
      this.applyDisabledState();
      this.showInitialUserLocation();

      if (this.address.trim()) {
        this.scheduleGeocode();
      }

      this.cdr.markForCheck();
    } catch {
      this.mapLoading.set(false);
      this.mapError.set('Không thể tải bản đồ. Vui lòng thử lại.');
      this.cdr.markForCheck();
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!this.initialized) return;

    if (changes['address']) {
      this.scheduleGeocode();
    }

    if (changes['latitude'] || changes['longitude']) {
      this.syncMarkerFromInputs();
    }

    if (changes['disabled']) {
      this.applyDisabledState();
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.cancelGeocode();
    this.resizeObserver?.disconnect();
    this.resizeObserver = null;
    this.map?.remove();
    this.map = null;
    this.marker = null;
  }

  useCurrentLocation(): void {
    if (this.disabled || this.locating()) return;

    if (!isPlatformBrowser(this.platformId) || !navigator.geolocation) {
      this.hint.set('Trình duyệt không hỗ trợ định vị. Hãy chọn trực tiếp trên bản đồ.');
      return;
    }

    this.cancelGeocode();
    this.locating.set(true);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        this.locating.set(false);

        if (this.destroyed) return;

        const { latitude, longitude } = position.coords;
        if (!this.validCoordinates(latitude, longitude)) {
          this.hint.set('Không xác định được vị trí hiện tại.');
          this.cdr.markForCheck();
          return;
        }

        this.updateUserLocationLayer(latitude, longitude);
        this.setPoint(latitude, longitude, 'current', 17);
        this.hint.set('Đã ghim theo vị trí hiện tại của bạn.');
        this.cdr.markForCheck();
      },
      () => {
        this.locating.set(false);
        this.hint.set(
          'Không thể lấy vị trí hiện tại. Hãy kiểm tra quyền truy cập vị trí hoặc chọn trên bản đồ.'
        );
        this.cdr.markForCheck();
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 }
    );
  }

  /** Hiển thị chấm vị trí hiện tại; chỉ căn bản đồ khi chưa có địa chỉ/ghim. */
  private showInitialUserLocation(): void {
    if (!isPlatformBrowser(this.platformId) || !navigator.geolocation) return;

    navigator.geolocation.getCurrentPosition(
      (position) => {
        if (this.destroyed || !this.map) return;

        const { latitude, longitude } = position.coords;
        if (!this.validCoordinates(latitude, longitude)) return;

        this.updateUserLocationLayer(latitude, longitude);

        if (!this.hasSelection && !this.address.trim() && !this.geocoding()) {
          this.map.setView([latitude, longitude], 14);
        }

        this.cdr.markForCheck();
      },
      () => {
        // Không có quyền định vị vẫn có thể nhập địa chỉ hoặc chọn trên bản đồ.
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 }
    );
  }

  private updateUserLocationLayer(latitude: number, longitude: number): void {
    if (!this.map || !this.leaflet) return;

    this.userLocationLayer?.remove();
    this.userLocationLayer = addUserLocationLayer(this.leaflet, this.map, latitude, longitude);
  }

  private scheduleGeocode(): void {
    if (!this.initialized) return;

    this.cancelGeocode();
    const query = this.address.trim();

    if (!query) {
      this.clearSelection();
      this.hint.set('Nhập địa chỉ để tự động ghim vị trí nhà trọ.');
      this.cdr.markForCheck();
      return;
    }

    this.clearSelection();
    this.geocoding.set(true);
    this.hint.set('');

    const serial = ++this.requestSerial;
    this.geocodeTimer = window.setTimeout(
      () => this.geocodeAddress(query, serial),
      GEOCODE_DEBOUNCE_MS
    );
    this.cdr.markForCheck();
  }

  private async geocodeAddress(address: string, serial: number): Promise<void> {
    const controller = new AbortController();
    this.geocodeController = controller;

    const parsed = parseAddress(address);
    const street = parsed.street;
    // Dữ liệu cũ có thể chỉ lưu quận/huyện ở trường district.
    const ward = parsed.ward || parsed.district;
    const province = parsed.province;
    // Form/DB giữ địa danh mới; geocoder nhận từ khoá theo địa giới cũ để
    // khớp với dữ liệu bản đồ. Nếu số nhà cụ thể không ra kết quả, thử tiếp
    // theo tên đường + khu vực cũ.
    const legacyArea = resolveLegacyMapArea(ward, province);
    const queries = buildLegacyMapQueries(street, ward, province);

    try {
      let result: NominatimResult | null = null;
      for (const query of queries) {
        const results = await searchAddresses(query, controller.signal, 10);
        if (this.destroyed || controller.signal.aborted || serial !== this.requestSerial) return;

        result = this.bestAddressMatch(results, {
          street,
          ward,
          province,
          legacyArea: legacyArea.area,
          legacyProvince: legacyArea.province
        });
        if (result) break;
      }

      this.geocoding.set(false);

      if (!result) {
        this.hint.set('Chưa xác định được vị trí đủ khớp với địa chỉ. Hãy nhập rõ số nhà/tên đường hoặc chọn ghim trực tiếp trên bản đồ.');
        this.cdr.markForCheck();
        return;
      }

      const latitude = Number(result.lat);
      const longitude = Number(result.lon);
      if (!this.validCoordinates(latitude, longitude)) {
        this.hint.set('Không xác định được tọa độ của địa chỉ này.');
        this.cdr.markForCheck();
        return;
      }

      this.setPoint(latitude, longitude, 'address', this.zoomForAddress(result));
      this.hint.set('');
      this.cdr.markForCheck();
    } catch {
      if (this.destroyed || controller.signal.aborted || serial !== this.requestSerial) return;

      this.geocoding.set(false);
      this.hint.set('Không thể tìm địa chỉ lúc này. Hãy chọn trực tiếp trên bản đồ.');
      this.cdr.markForCheck();
    } finally {
      if (this.geocodeController === controller) {
        this.geocodeController = null;
      }
    }
  }

  private setPoint(
    latitude: number,
    longitude: number,
    source: 'address' | 'manual' | 'current',
    zoom?: number
  ): void {
    if (!this.validCoordinates(latitude, longitude)) return;

    const roundedLatitude = Number(latitude.toFixed(7));
    const roundedLongitude = Number(longitude.toFixed(7));

    if (this.map && this.leaflet) {
      if (!this.marker) {
        this.marker = this.leaflet
          .marker([roundedLatitude, roundedLongitude], { icon: createHostelPinIcon(this.leaflet) })
          .addTo(this.map);

        this.marker.on('dragend', () => {
          const position = this.marker?.getLatLng();
          if (!position) return;
          this.cancelGeocode();
          this.setPoint(position.lat, position.lng, 'manual');
        });
      } else {
        this.marker.setLatLng([roundedLatitude, roundedLongitude]);
      }

      if (zoom) {
        this.map.setView([roundedLatitude, roundedLongitude], zoom, { animate: true });
      }
    }

    this.selectionSource.set(source);
    this.locationChange.emit({
      latitude: roundedLatitude,
      longitude: roundedLongitude,
      source
    });
    this.cdr.markForCheck();
  }

  private syncMarkerFromInputs(): void {
    if (!this.map || !this.leaflet) return;

    const coordinates = this.inputCoordinates();
    if (!coordinates) {
      this.marker?.remove();
      this.marker = null;
      return;
    }

    if (!this.marker) {
      this.marker = this.leaflet
        .marker(coordinates, { icon: createHostelPinIcon(this.leaflet) })
        .addTo(this.map);

      this.marker.on('dragend', () => {
        const position = this.marker?.getLatLng();
        if (!position) return;
        this.cancelGeocode();
        this.setPoint(position.lat, position.lng, 'manual');
      });
    } else {
      this.marker.setLatLng(coordinates);
    }
  }

  private clearSelection(): void {
    this.marker?.remove();
    this.marker = null;
    this.selectionSource.set(null);
    this.locationChange.emit(null);
  }

  private cancelGeocode(): void {
    if (this.geocodeTimer !== null) {
      window.clearTimeout(this.geocodeTimer);
      this.geocodeTimer = null;
    }

    this.geocodeController?.abort();
    this.geocodeController = null;
    this.requestSerial++;
    this.geocoding.set(false);
  }

  private applyDisabledState(): void {
    if (!this.map) return;

    if (this.disabled) {
      this.map.dragging.disable();
      this.map.doubleClickZoom.disable();
    } else {
      this.map.dragging.enable();
      this.map.doubleClickZoom.enable();
    }
  }

  private inputCoordinates(): [number, number] | null {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (latitude === null || longitude === null) return null;
    if (!this.validCoordinates(latitude, longitude)) return null;
    return [latitude, longitude];
  }

  private zoomForAddress(result: NominatimResult): number {
    // Đã xác định được tuyến đường/số nhà: căn bản đồ ở mức 16–17 để thấy rõ
    // vị trí mà vẫn nhìn được khu vực xung quanh.
    return result.address?.['house_number'] || result.address?.['road'] ? 17 : 16;
  }

  private bestAddressMatch(
    results: NominatimResult[],
    query: {
      street: string;
      ward: string;
      province: string;
      legacyArea: string;
      legacyProvince: string;
    }
  ): NominatimResult | null {
    const streetWords = this.addressKeywords(query.street);
    if (!streetWords.length) return null;

    return results
      .filter((result) => this.validCoordinates(Number(result.lat), Number(result.lon)))
      .map((result) => {
        const address = result.address ?? {};
        const road = this.normalizeAddressText(
          [address['road'], address['pedestrian'], address['residential'], address['footway'], address['path']]
            .filter(Boolean)
            .join(' ')
        );
        const resultWard = this.addressFieldText(
          address['ward'],
          address['suburb'],
          address['city_district'],
          address['village'],
          address['town']
        );
        const resultProvince = this.addressFieldText(
          address['state'],
          address['province'],
          address['region'],
          address['city']
        );
        const roadWords = this.addressKeywords(road);
        const roadMatches = streetWords.filter((word) => roadWords.includes(word)).length;
        const roadCoverage = roadMatches / streetWords.length;
        let score = roadCoverage * 100 + Number(result.importance ?? 0);

        if (query.ward) {
          // Kết quả geocode có thể mang tên mới (OSM cập nhật) hoặc tên cũ
          // (dữ liệu bản đồ chưa sáp nhập) — chấp nhận cả hai.
          const areaMatches =
            addressNamesMatch(resultWard, query.ward) ||
            addressNamesMatch(resultWard, query.legacyArea) ||
            addressNamesMatch(resultProvince, query.legacyArea);
          if (areaMatches) score += 20;
          else if (resultWard) score -= 25;
        }
        if (query.province) {
          const provinceMatches =
            addressNamesMatch(resultProvince, query.province) ||
            addressNamesMatch(resultProvince, query.legacyProvince);
          if (provinceMatches) score += 20;
          else if (resultProvince) score -= 40;
        }

        // Exact house-number matches are valuable; do not penalize missing
        // house numbers because OSM often only maps the street itself.
        const requestedNumber = query.street.match(/^\s*(\d+[a-zA-Z]?(?:\/\d+)*)/)?.[1];
        if (requestedNumber && address['house_number'] === requestedNumber) score += 30;
        if (roadWords.length) score += 10;
        return { result, score, roadCoverage, hasRoad: roadWords.length > 0 };
      })
      .filter((candidate) => candidate.hasRoad && candidate.roadCoverage >= 0.6)
      .sort((left, right) => right.score - left.score)[0]?.result ?? null;
  }

  private addressKeywords(value: string): string[] {
    const ignored = new Set(['duong', 'street', 'road', 'pho', 'so', 'number']);
    return this.normalizeAddressText(value)
      .split(' ')
      .filter((word) => word.length > 1 && !ignored.has(word) && !/^\d+[a-z]?$/.test(word));
  }

  /** Ghép các trường địa chỉ không trùng lặp để chấm điểm. */
  private addressFieldText(...values: Array<string | undefined>): string {
    const unique = [
      ...new Set(values.map((value) => value?.trim()).filter((value): value is string => !!value))
    ];
    return this.normalizeAddressText(unique.join(' '));
  }

  private normalizeAddressText(value: string): string {
    return stripAddressUnitPrefix(value)
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .replace(/đ/g, 'd')
      .replace(/[^a-z0-9\s]/g, ' ')
      .replace(/\s+/g, ' ')
      .trim();
  }

  private validCoordinates(latitude: number, longitude: number): boolean {
    return (
      Number.isFinite(latitude) &&
      Number.isFinite(longitude) &&
      latitude >= -90 &&
      latitude <= 90 &&
      longitude >= -180 &&
      longitude <= 180
    );
  }
}

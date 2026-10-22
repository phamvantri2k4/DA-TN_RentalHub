import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  ElementRef,
  Inject,
  Input,
  OnChanges,
  OnDestroy,
  PLATFORM_ID,
  SimpleChanges,
  ViewChild,
  signal
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import type { LayerGroup, Map as LeafletMap, Marker } from 'leaflet';

import {
  addOsmTiles,
  addUserLocationLayer,
  createHostelPinIcon,
  distanceKm
} from '../../utils/map/leaflet-map';

/**
 * Bản đồ thu nhỏ chỉ đọc của nhà trọ.
 *
 * Tự lấy vị trí hiện tại của người dùng (nếu được cấp quyền), hiển thị cả hai
 * điểm trên bản đồ và mở Google Maps chỉ đường từ vị trí người dùng tới nhà trọ.
 */
@Component({
  selector: 'app-hostel-minimap',
  templateUrl: './hostel-minimap.html',
  styleUrl: './hostel-minimap.css'
})
export class HostelMiniMapComponent implements AfterViewInit, OnChanges, OnDestroy {
  @Input() latitude: number | null = null;
  @Input() longitude: number | null = null;
  @Input() hostelName = '';
  @Input() fillHeight = false;

  @ViewChild('mapContainer', { static: true }) private mapContainer!: ElementRef<HTMLDivElement>;

  readonly mapLoading = signal(true);
  readonly mapError = signal('');
  readonly locating = signal(false);
  readonly locationMessage = signal('');
  readonly userLatitude = signal<number | null>(null);
  readonly userLongitude = signal<number | null>(null);

  private leaflet: typeof import('leaflet') | null = null;
  private map: LeafletMap | null = null;
  private hostelMarker: Marker | null = null;
  private userLocationLayer: LayerGroup | null = null;
  private resizeObserver: ResizeObserver | null = null;
  private destroyed = false;

  constructor(
    @Inject(PLATFORM_ID) private platformId: object,
    private cdr: ChangeDetectorRef
  ) {}

  get hasUserLocation(): boolean {
    return this.userLatitude() !== null && this.userLongitude() !== null;
  }

  get distanceText(): string {
    const userLatitude = this.userLatitude();
    const userLongitude = this.userLongitude();
    const latitude = this.latitude;
    const longitude = this.longitude;

    if (userLatitude === null || userLongitude === null || latitude === null || longitude === null) {
      return '';
    }

    const kilometers = distanceKm(userLatitude, userLongitude, latitude, longitude);

    if (kilometers < 1) {
      return `${Math.round(kilometers * 1000)} m`;
    }

    if (kilometers < 100) {
      return `${kilometers.toFixed(1).replace('.', ',')} km`;
    }

    return `${Math.round(kilometers).toLocaleString('vi-VN')} km`;
  }

  get directionsUrl(): string {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (latitude === null || longitude === null) return '';

    const userLatitude = this.userLatitude();
    const userLongitude = this.userLongitude();
    const origin =
      userLatitude !== null && userLongitude !== null
        ? `&origin=${userLatitude},${userLongitude}`
        : '';

    return `https://www.google.com/maps/dir/?api=1${origin}&destination=${latitude},${longitude}&travelmode=driving`;
  }

  get directionsLabel(): string {
    return this.hasUserLocation ? 'Chỉ đường từ vị trí của tôi' : 'Chỉ đường tới nhà trọ';
  }

  async ngAfterViewInit(): Promise<void> {
    if (!isPlatformBrowser(this.platformId)) return;

    const latitude = this.latitude;
    const longitude = this.longitude;
    if (latitude === null || longitude === null) return;
    if (!this.validCoordinates(latitude, longitude)) return;

    try {
      const leaflet = await import('leaflet');
      if (this.destroyed) return;

      this.leaflet = leaflet;
      this.map = leaflet.map(this.mapContainer.nativeElement, {
        center: [latitude, longitude],
        zoom: 16,
        zoomControl: false,
        scrollWheelZoom: false,
        doubleClickZoom: false,
        boxZoom: false
      });

      addOsmTiles(leaflet, this.map);
      this.placeHostelMarker();

      this.mapLoading.set(false);
      window.setTimeout(() => this.map?.invalidateSize(), 80);

      if (typeof ResizeObserver !== 'undefined') {
        this.resizeObserver = new ResizeObserver(() => this.map?.invalidateSize());
        this.resizeObserver.observe(this.mapContainer.nativeElement);
      }

      this.locateUser();
      this.cdr.markForCheck();
    } catch {
      this.mapLoading.set(false);
      this.mapError.set('Không thể tải bản đồ vị trí.');
      this.cdr.markForCheck();
    }
  }

  ngOnChanges(changes: SimpleChanges): void {
    if (!changes['latitude'] && !changes['longitude'] && !changes['hostelName']) return;
    if (!this.map || !this.leaflet) return;

    this.placeHostelMarker();

    if (changes['latitude'] || changes['longitude']) {
      this.fitToHostelAndUser();
    }

    this.cdr.markForCheck();
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.resizeObserver?.disconnect();
    this.resizeObserver = null;
    this.map?.remove();
    this.map = null;
    this.hostelMarker = null;
    this.userLocationLayer = null;
  }

  private locateUser(): void {
    if (!isPlatformBrowser(this.platformId) || !navigator.geolocation) {
      this.locationMessage.set('Trình duyệt không hỗ trợ định vị.');
      return;
    }

    this.locating.set(true);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        this.locating.set(false);

        if (this.destroyed || !this.map || !this.leaflet) return;

        const { latitude, longitude } = position.coords;
        if (!this.validCoordinates(latitude, longitude)) {
          this.locationMessage.set('Không xác định được vị trí của bạn.');
          this.cdr.markForCheck();
          return;
        }

        this.userLatitude.set(latitude);
        this.userLongitude.set(longitude);
        this.locationMessage.set('');
        this.userLocationLayer?.remove();
        this.userLocationLayer = addUserLocationLayer(this.leaflet, this.map, latitude, longitude);
        this.fitToHostelAndUser();
        this.cdr.markForCheck();
      },
      () => {
        this.locating.set(false);
        this.locationMessage.set('Không lấy được vị trí hiện tại của bạn.');
        this.cdr.markForCheck();
      },
      { enableHighAccuracy: false, timeout: 8000, maximumAge: 120000 }
    );
  }

  private placeHostelMarker(): void {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (!this.map || !this.leaflet) return;
    if (latitude === null || longitude === null) return;
    if (!this.validCoordinates(latitude, longitude)) return;

    if (!this.hostelMarker) {
      this.hostelMarker = this.leaflet
        .marker([latitude, longitude], { icon: createHostelPinIcon(this.leaflet) })
        .addTo(this.map);
    } else {
      this.hostelMarker.setLatLng([latitude, longitude]);
    }

    this.hostelMarker.unbindTooltip();
    this.hostelMarker.bindTooltip(this.hostelName || 'Vị trí nhà trọ', {
      direction: 'top',
      offset: [0, -38]
    });
  }

  private fitToHostelAndUser(): void {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (!this.map || !this.leaflet || latitude === null || longitude === null) return;

    const userLatitude = this.userLatitude();
    const userLongitude = this.userLongitude();

    if (userLatitude === null || userLongitude === null) {
      this.map.setView([latitude, longitude], Math.max(this.map.getZoom(), 16), {
        animate: true
      });
      return;
    }

    const bounds = this.leaflet.latLngBounds([
      [latitude, longitude],
      [userLatitude, userLongitude]
    ]);

    this.map.fitBounds(bounds.pad(0.28), { maxZoom: 15, animate: true });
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

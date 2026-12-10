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
import type { Map as LeafletMap, Marker } from 'leaflet';

import { addOsmTiles, createHostelPinIcon } from '../../utils/map/leaflet-map';
import { searchAddresses } from '../../utils/map/photon';

/**
 * Bản đồ thu nhỏ chỉ đọc của nhà trọ.
 *
 * Chỉ hiển thị vị trí nhà trọ để người xem hình dung khu vực; không lấy vị trí
 * hiện tại, không chỉ đường và không yêu cầu quyền truy cập vị trí.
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
  /** Địa chỉ dùng làm phương án dự phòng khi nhà trọ chưa có toạ độ. */
  @Input() address = '';
  @Input() fillHeight = false;

  @ViewChild('mapContainer', { static: true }) private mapContainer!: ElementRef<HTMLDivElement>;

  readonly mapLoading = signal(true);
  readonly mapError = signal('');

  private leaflet: typeof import('leaflet') | null = null;
  private map: LeafletMap | null = null;
  private hostelMarker: Marker | null = null;
  private resizeObserver: ResizeObserver | null = null;
  private destroyed = false;

  constructor(
    @Inject(PLATFORM_ID) private platformId: object,
    private cdr: ChangeDetectorRef
  ) {}

  get mapsUrl(): string {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (latitude !== null && longitude !== null) {
      return `https://www.google.com/maps/search/?api=1&query=${latitude},${longitude}`;
    }

    const address = this.address.trim();
    if (!address) return '';
    return `https://www.google.com/maps/search/?api=1&query=${encodeURIComponent(address)}`;
  }

  async ngAfterViewInit(): Promise<void> {
    if (!isPlatformBrowser(this.platformId)) return;

    let latitude = this.latitude;
    let longitude = this.longitude;

    // Nhà trọ cũ có thể chưa được lưu toạ độ (ví dụ lúc tạo dịch vụ tra địa chỉ
    // gặp lỗi mạng). Khi đó tự tra toạ độ từ địa chỉ để vẫn hiện được khu vực.
    if (!this.validCoordinates(latitude, longitude)) {
      const address = this.address.trim();
      if (!address) {
        this.mapLoading.set(false);
        return;
      }

      try {
        const results = await searchAddresses(address, undefined, 1);
        const first = results[0];
        if (!first) {
          this.mapLoading.set(false);
          this.mapError.set('Chưa xác định được vị trí khu vực nhà trọ.');
          this.cdr.markForCheck();
          return;
        }
        latitude = Number(first.lat);
        longitude = Number(first.lon);
      } catch {
        this.mapLoading.set(false);
        this.mapError.set('Không thể tải bản đồ vị trí.');
        this.cdr.markForCheck();
        return;
      }

      if (this.destroyed) return;
      this.latitude = latitude;
      this.longitude = longitude;
    }

    if (latitude === null || longitude === null || !this.validCoordinates(latitude, longitude)) {
      this.mapLoading.set(false);
      this.mapError.set('Chưa xác định được vị trí khu vực nhà trọ.');
      this.cdr.markForCheck();
      return;
    }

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
      this.fitToHostel();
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

  private fitToHostel(): void {
    const latitude = this.latitude;
    const longitude = this.longitude;
    if (!this.map || latitude === null || longitude === null) return;

    this.map.setView([latitude, longitude], Math.max(this.map.getZoom(), 16), {
      animate: true
    });
  }

  private validCoordinates(latitude: number | null, longitude: number | null): boolean {
    if (latitude === null || longitude === null) return false;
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

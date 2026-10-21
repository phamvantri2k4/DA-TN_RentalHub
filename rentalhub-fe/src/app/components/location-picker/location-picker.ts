import {
  AfterViewInit,
  ChangeDetectorRef,
  Component,
  ElementRef,
  EventEmitter,
  HostListener,
  Inject,
  Input,
  OnDestroy,
  Output,
  PLATFORM_ID,
  ViewChild,
  signal
} from '@angular/core';
import { isPlatformBrowser } from '@angular/common';
import type { LayerGroup, Map as LeafletMap, Marker } from 'leaflet';
import type { SelectedLocation } from '../../models/location.model';
import {
  addOsmTiles,
  addUserLocationLayer,
  createHostelPinIcon
} from '../../utils/map/leaflet-map';

export type { SelectedLocation } from '../../models/location.model';

interface GeocodeResult {
  place_id: number;
  display_name: string;
  lat: string;
  lon: string;
}

/** Tâm Việt Nam, dùng khi nhà trọ chưa có tọa độ. */
const VIETNAM_CENTER: [number, number] = [16.047079, 108.20623];

@Component({
  selector: 'app-location-picker',
  templateUrl: './location-picker.html',
  styleUrl: './location-picker.css'
})
export class LocationPickerComponent implements AfterViewInit, OnDestroy {
  @Input() initialLatitude: number | null = null;
  @Input() initialLongitude: number | null = null;
  @Input() addressHint = '';

  @Output() confirmed = new EventEmitter<SelectedLocation>();
  @Output() closed = new EventEmitter<void>();

  @ViewChild('mapContainer', { static: true }) private mapContainer!: ElementRef<HTMLDivElement>;
  @ViewChild('searchInput') private searchInput?: ElementRef<HTMLInputElement>;

  readonly selectedLatitude = signal<number | null>(null);
  readonly selectedLongitude = signal<number | null>(null);
  readonly searchResults = signal<GeocodeResult[]>([]);
  readonly searching = signal(false);
  readonly locating = signal(false);
  readonly currentLatitude = signal<number | null>(null);
  readonly currentLongitude = signal<number | null>(null);
  readonly mapLoading = signal(true);
  readonly mapError = signal('');

  searchQuery = '';

  private leaflet: typeof import('leaflet') | null = null;
  private map: LeafletMap | null = null;
  private marker: Marker | null = null;
  private userLocationLayer: LayerGroup | null = null;
  private destroyed = false;

  constructor(
    @Inject(PLATFORM_ID) private platformId: object,
    private cdr: ChangeDetectorRef
  ) {}

  get hasSelection(): boolean {
    return this.selectedLatitude() !== null && this.selectedLongitude() !== null;
  }

  get coordinateText(): string {
    const latitude = this.selectedLatitude();
    const longitude = this.selectedLongitude();
    if (latitude === null || longitude === null) return '';
    return `${latitude.toFixed(7)}, ${longitude.toFixed(7)}`;
  }

  get mapsUrl(): string {
    const latitude = this.selectedLatitude();
    const longitude = this.selectedLongitude();
    if (latitude === null || longitude === null) return '';
    return `https://www.google.com/maps/search/?api=1&query=${latitude},${longitude}`;
  }

  async ngAfterViewInit(): Promise<void> {
    if (!isPlatformBrowser(this.platformId)) return;

    this.searchQuery = this.addressHint.trim();
    window.setTimeout(() => this.searchInput?.nativeElement.focus());

    try {
      const leaflet = await import('leaflet');
      if (this.destroyed) return;

      this.leaflet = leaflet;

      const initialCoordinates = this.initialCoordinates();
      const initial = initialCoordinates ?? VIETNAM_CENTER;
      const hasInitial = initialCoordinates !== null;

      this.map = leaflet.map(this.mapContainer.nativeElement, {
        center: initial,
        zoom: hasInitial ? 16 : 5,
        zoomControl: true,
        // Đồng bộ thao tác zoom với bản đồ trong form: cuộn chuột/chụm
        // touchpad vẫn zoom, nhưng không nhảy quá nhiều cấp mỗi lần.
        scrollWheelZoom: true,
        wheelDebounceTime: 50,
        wheelPxPerZoomLevel: 120,
        touchZoom: true
      });

      addOsmTiles(leaflet, this.map);

      this.map.on('click', (event) => {
        this.searchResults.set([]);
        this.setCoordinates(event.latlng.lat, event.latlng.lng, false);
      });

      if (hasInitial) {
        this.setCoordinates(initial[0], initial[1], false);
      }

      this.mapLoading.set(false);
      window.setTimeout(() => this.map?.invalidateSize(), 80);
      this.locateUser(!hasInitial, true);
      this.cdr.markForCheck();
    } catch {
      this.mapLoading.set(false);
      this.mapError.set('Không thể tải bản đồ. Vui lòng thử lại.');
      this.cdr.markForCheck();
    }
  }

  ngOnDestroy(): void {
    this.destroyed = true;
    this.map?.remove();
    this.map = null;
    this.marker = null;
    this.userLocationLayer = null;
  }

  @HostListener('document:keydown.escape')
  close(): void {
    this.closed.emit();
  }

  @HostListener('window:resize')
  onWindowResize(): void {
    this.map?.invalidateSize();
  }

  onSearchInput(event: Event): void {
    this.searchQuery = (event.target as HTMLInputElement).value;
  }

  useCurrentLocation(): void {
    const latitude = this.currentLatitude();
    const longitude = this.currentLongitude();

    if (latitude !== null && longitude !== null) {
      this.map?.setView([latitude, longitude], 16, { animate: true });
      return;
    }

    this.locateUser(true, false);
  }

  private locateUser(centerOnUser: boolean, quiet: boolean): void {
    if (!isPlatformBrowser(this.platformId) || !navigator.geolocation) {
      if (!quiet) {
        this.mapError.set('Trình duyệt không hỗ trợ định vị. Hãy chọn trực tiếp trên bản đồ.');
      }
      return;
    }

    if (this.locating()) return;

    this.locating.set(true);

    navigator.geolocation.getCurrentPosition(
      (position) => {
        this.locating.set(false);

        if (this.destroyed || !this.map || !this.leaflet) return;

        const { latitude, longitude } = position.coords;
        if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;

        this.currentLatitude.set(latitude);
        this.currentLongitude.set(longitude);
        this.userLocationLayer?.remove();
        this.userLocationLayer = addUserLocationLayer(this.leaflet, this.map, latitude, longitude);

        // Không kéo bản đồ khỏi vị trí người dùng vừa chọn nếu định vị trả về muộn.
        if (centerOnUser && !this.hasSelection) {
          this.map.setView([latitude, longitude], 16, { animate: true });
        }

        this.cdr.markForCheck();
      },
      () => {
        this.locating.set(false);
        if (!quiet) {
          this.mapError.set(
            'Không thể lấy vị trí hiện tại. Hãy kiểm tra quyền truy cập vị trí hoặc chọn trên bản đồ.'
          );
        }
        this.cdr.markForCheck();
      },
      { enableHighAccuracy: true, timeout: 10000, maximumAge: 60000 }
    );
  }

  async searchAddress(): Promise<void> {
    const query = this.searchQuery.trim();
    if (!query || this.searching()) return;

    this.searching.set(true);
    this.mapError.set('');
    this.searchResults.set([]);

    const controller = new AbortController();
    const timeout = window.setTimeout(() => controller.abort(), 10000);

    try {
      const url = new URL('https://nominatim.openstreetmap.org/search');
      url.searchParams.set('format', 'jsonv2');
      url.searchParams.set('q', query);
      url.searchParams.set('limit', '5');
      url.searchParams.set('countrycodes', 'vn');
      url.searchParams.set('accept-language', 'vi');

      const response = await fetch(url, {
        headers: { Accept: 'application/json' },
        signal: controller.signal
      });

      if (!response.ok) {
        throw new Error(`Geocoding failed: ${response.status}`);
      }

      const results = (await response.json()) as GeocodeResult[];
      this.searchResults.set(Array.isArray(results) ? results : []);
      if (!this.searchResults().length) {
        this.mapError.set('Không tìm thấy địa chỉ phù hợp. Hãy thử địa chỉ ngắn hơn hoặc chọn trực tiếp trên bản đồ.');
      }
    } catch {
      this.mapError.set('Không thể tìm địa chỉ lúc này. Hãy chọn trực tiếp trên bản đồ.');
    } finally {
      window.clearTimeout(timeout);
      this.searching.set(false);
      this.cdr.markForCheck();
    }
  }

  selectSearchResult(result: GeocodeResult): void {
    const latitude = Number(result.lat);
    const longitude = Number(result.lon);
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;

    this.searchQuery = result.display_name;
    this.searchResults.set([]);
    this.mapError.set('');
    this.setCoordinates(latitude, longitude, true);
  }

  confirm(): void {
    const latitude = this.selectedLatitude();
    const longitude = this.selectedLongitude();
    if (latitude === null || longitude === null) return;

    this.confirmed.emit({ latitude, longitude });
  }

  private initialCoordinates(): [number, number] | null {
    const latitude = this.initialLatitude;
    const longitude = this.initialLongitude;
    if (latitude === null || longitude === null) return null;
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return null;
    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) return null;

    return [latitude, longitude];
  }

  private setCoordinates(latitude: number, longitude: number, pan: boolean): void {
    if (!Number.isFinite(latitude) || !Number.isFinite(longitude)) return;
    if (latitude < -90 || latitude > 90 || longitude < -180 || longitude > 180) return;

    const roundedLatitude = Number(latitude.toFixed(7));
    const roundedLongitude = Number(longitude.toFixed(7));

    this.selectedLatitude.set(roundedLatitude);
    this.selectedLongitude.set(roundedLongitude);

    if (!this.map || !this.leaflet) {
      this.cdr.markForCheck();
      return;
    }

    if (!this.marker) {
      this.marker = this.leaflet
        .marker([roundedLatitude, roundedLongitude], {
          draggable: true,
          icon: createHostelPinIcon(this.leaflet)
        })
        .addTo(this.map);

      this.marker.on('dragend', () => {
        const position = this.marker?.getLatLng();
        if (!position) return;
        this.setCoordinates(position.lat, position.lng, false);
      });
    } else {
      this.marker.setLatLng([roundedLatitude, roundedLongitude]);
    }

    if (pan) {
      this.map.setView([roundedLatitude, roundedLongitude], Math.max(this.map.getZoom(), 16), {
        animate: true
      });
    }

    this.cdr.markForCheck();
  }
}

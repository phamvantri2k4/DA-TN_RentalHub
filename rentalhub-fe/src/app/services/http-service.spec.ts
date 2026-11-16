import { provideHttpClient } from '@angular/common/http';
import { HttpTestingController, provideHttpClientTesting } from '@angular/common/http/testing';
import { TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';

import { HostelRoomSearchQuery, RoomSearchQuery } from '../models/room.model';
import { HttpService } from './http-service';

describe('HttpService room search payloads', () => {
  let service: HttpService;
  let httpMock: HttpTestingController;

  beforeEach(() => {
    TestBed.configureTestingModule({
      providers: [provideHttpClient(), provideHttpClientTesting()]
    });
    service = TestBed.inject(HttpService);
    httpMock = TestBed.inject(HttpTestingController);
  });

  afterEach(() => {
    httpMock.verify();
    TestBed.resetTestingModule();
  });

  it('maps public filters, paging and sorts to the search contract', () => {
    const query: RoomSearchQuery = {
      keyword: ' 101 ',
      province: ' Hồ Chí Minh ',
      minPrice: 1000000,
      maxPrice: 3000000,
      minArea: 15,
      maxArea: 25,
      sort: 'price-asc',
      page: 2,
      size: 9
    };

    service.searchRooms(query).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rooms/search'
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('size')).toBe('9');
    expect(request.request.body).toEqual({
      filters: [
        { field: 'keyword', operation: 'LIKE', value: '101' },
        { field: 'hostel.province', operation: 'LIKE', value: 'Hồ Chí Minh' },
        { field: 'price', operation: 'GTE', value: 1000000 },
        { field: 'price', operation: 'LTE', value: 3000000 },
        { field: 'area', operation: 'GTE', value: 15 },
        { field: 'area', operation: 'LTE', value: 25 }
      ],
      sorts: [
        { field: 'price', direction: 'ASC' },
        { field: 'id', direction: 'DESC' }
      ]
    });

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('omits empty owner filters and sends the hostel scope in the URL', () => {
    const query: HostelRoomSearchQuery = {
      keyword: '   ',
      status: '',
      sort: 'newest',
      page: 0,
      size: 12
    };

    service.searchHostelRooms(5, query).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rooms/hostel/5/search'
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.params.get('page')).toBe('0');
    expect(request.request.params.get('size')).toBe('12');
    expect(request.request.body).toEqual({
      filters: [],
      sorts: [
        { field: 'createdAt', direction: 'DESC' },
        { field: 'id', direction: 'DESC' }
      ]
    });

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('maps owner keyword, status and price sort', () => {
    const query: HostelRoomSearchQuery = {
      keyword: ' 101 ',
      status: 'RENTED',
      sort: 'price-desc',
      page: 1,
      size: 12
    };

    service.searchHostelRooms(5, query).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rooms/hostel/5/search'
    );
    expect(request.request.body).toEqual({
      filters: [
        { field: 'keyword', operation: 'LIKE', value: '101' },
        { field: 'status', operation: 'EQ', value: 'RENTED' }
      ],
      sorts: [
        { field: 'price', direction: 'DESC' },
        { field: 'id', direction: 'DESC' }
      ]
    });

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('loads favorite rooms with paging params', () => {
    service.favoriteRooms(1, 9).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/favorites/rooms'
    );
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('page')).toBe('1');
    expect(request.request.params.get('size')).toBe('9');

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('loads favorite room ids for search-card state', () => {
    service.favoriteRoomIds().subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/favorites/rooms/ids'
    );
    expect(request.request.method).toBe('GET');

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: [9] });
  });

  it('adds and removes a favorite room by id', () => {
    service.addFavoriteRoom(9).subscribe();

    const addRequest = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/favorites/rooms/9'
    );
    expect(addRequest.request.method).toBe('POST');
    addRequest.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });

    service.removeFavoriteRoom(9).subscribe();

    const removeRequest = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/favorites/rooms/9'
    );
    expect(removeRequest.request.method).toBe('DELETE');
    removeRequest.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('creates a rental request with the room, type and note', () => {
    service.createRentalRequest({ roomId: 9, requestType: 'VIEWING', note: 'Xem cuối tuần' }).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rental-requests'
    );
    expect(request.request.method).toBe('POST');
    expect(request.request.body).toEqual({
      roomId: 9,
      requestType: 'VIEWING',
      note: 'Xem cuối tuần'
    });

    request.flush({ status: 201, code: 'CREATED', message: 'OK', data: null });
  });

  it('loads rental requests with paging, a status filter and a type filter', () => {
    service.rentalRequests(1, 9, 'PENDING', null, 'MOVE_OUT').subscribe();

    const request = httpMock.expectOne(
      (req) =>
        req.url === 'http://localhost:8080/api/rental-requests' &&
        req.params.get('page') === '1' &&
        req.params.get('size') === '9' &&
        req.params.get('status') === 'PENDING' &&
        req.params.get('type') === 'MOVE_OUT'
    );
    expect(request.request.method).toBe('GET');

    request.flush({
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { content: [], page: 1, size: 9, totalElements: 0, totalPages: 0 }
    });
  });

  it('loads the per-type request summary for the current scope', () => {
    service.rentalRequestTypeSummary('PENDING', 9).subscribe();

    const request = httpMock.expectOne(
      (req) =>
        req.url === 'http://localhost:8080/api/rental-requests/type-summary' &&
        req.params.get('status') === 'PENDING' &&
        req.params.get('roomId') === '9'
    );
    expect(request.request.method).toBe('GET');

    request.flush({
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { total: 2, rent: 0, viewing: 0, moveOut: 2 }
    });
  });

  it('omits the status filter when viewing all rental requests', () => {
    service.rentalRequests(0, 9, '').subscribe();

    const request = httpMock.expectOne(
      (req) =>
        req.url === 'http://localhost:8080/api/rental-requests' && !req.params.has('status')
    );
    expect(request.request.params.get('page')).toBe('0');

    request.flush({
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { content: [], page: 0, size: 9, totalElements: 0, totalPages: 0 }
    });
  });

  it('updates a rental request status with the owner decision', () => {
    service.updateRentalRequestStatus(11, 'ACCEPTED').subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rental-requests/11/status'
    );
    expect(request.request.method).toBe('PATCH');
    expect(request.request.body).toEqual({ status: 'ACCEPTED' });

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('confirms an accepted viewing request as rented', () => {
    service.confirmRentalRequest(11).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/rental-requests/11/confirm-rental'
    );
    expect(request.request.method).toBe('PATCH');

    request.flush({ status: 200, code: 'SUCCESS', message: 'OK', data: null });
  });

  it('loads the public post feed with paging params', () => {
    service.postFeed({ page: 2, size: 6 }).subscribe();

    const request = httpMock.expectOne(
      (req) => req.url === 'http://localhost:8080/api/posts/feed'
    );
    expect(request.request.method).toBe('GET');
    expect(request.request.params.get('page')).toBe('2');
    expect(request.request.params.get('size')).toBe('6');

    request.flush({
      status: 200,
      code: 'SUCCESS',
      message: 'OK',
      data: { content: [], page: 2, size: 6, totalElements: 0, totalPages: 0 }
    });
  });
});

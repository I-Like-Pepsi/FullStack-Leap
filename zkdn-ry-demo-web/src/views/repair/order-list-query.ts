import { computed } from 'vue';
import type { LocationQuery, LocationQueryRaw } from 'vue-router';
import { useRoute, useRouter } from 'vue-router';
import { defaultRepairPageSize, repairPageSizes } from '@/api/repair';
import type { DeviceType, OrderListFilters, OrderSort } from '@/api/repair/types';
import { deviceLabels, pageFromQuery, statusFromQuery } from './display';

function dateFromQuery(value: unknown) {
  if (typeof value !== 'string' || !/^[1-9]\d{3}-\d{2}-\d{2}$/.test(value)) return undefined;
  const date = new Date(value + 'T00:00:00Z');
  return !Number.isNaN(date.getTime()) && date.toISOString().slice(0, 10) === value ? value : undefined;
}

function filtersFromQuery(query: LocationQuery, operator: boolean): OrderListFilters {
  const status = statusFromQuery(query.status);
  let submittedFrom = dateFromQuery(query.submittedFrom);
  let submittedTo = dateFromQuery(query.submittedTo);
  if (!submittedFrom || !submittedTo || submittedFrom > submittedTo) {
    submittedFrom = undefined;
    submittedTo = undefined;
  }

  const filters = { status, submittedFrom, submittedTo };
  if (operator) {
    const name = typeof query.reporterName === 'string' ? query.reporterName.trim() : '';
    return { ...filters, reporterName: name && [...name].length <= 30 ? name : undefined };
  }
  const device = query.deviceType;
  const deviceType = typeof device === 'string' && Object.prototype.hasOwnProperty.call(deviceLabels, device)
    ? device as DeviceType : undefined;
  return { ...filters, deviceType };
}

function toRouteQuery(filters: OrderListFilters, sort: OrderSort, page: number, pageSize: number): LocationQueryRaw {
  return { ...filters, sort: sort === 'asc' ? sort : undefined, page: page === 1 ? undefined : page,
    pageSize: pageSize === defaultRepairPageSize ? undefined : pageSize };
}

function sizeFromQuery(value: unknown) {
  const size = typeof value === 'string' ? Number(value) : defaultRepairPageSize;
  return repairPageSizes.includes(size) ? size : defaultRepairPageSize;
}

export function orderListReturnQuery(query: LocationQuery, operator: boolean): LocationQueryRaw {
  return toRouteQuery(filtersFromQuery(query, operator), query.sort === 'asc' ? 'asc' : 'desc', pageFromQuery(query.page), sizeFromQuery(query.pageSize));
}

export function useOrderListQuery(operator: boolean) {
  const route = useRoute();
  const router = useRouter();
  const path = operator ? '/repair/ops/orders' : '/repair/mine';
  const filters = computed(() => filtersFromQuery(route.query, operator));
  const sort = computed<OrderSort>(() => route.query.sort === 'asc' ? 'asc' : 'desc');
  const page = computed(() => pageFromQuery(route.query.page));
  const pageSize = computed(() => sizeFromQuery(route.query.pageSize));
  const filtered = computed(() => Object.values(filters.value).some(Boolean));
  const listQuery = computed(() => toRouteQuery(filters.value, sort.value, page.value, pageSize.value));

  function navigate(nextFilters: OrderListFilters, nextSort: OrderSort, nextPage: number, reload?: () => Promise<void>, nextSize = pageSize.value) {
    const target = { path, query: toRouteQuery(nextFilters, nextSort, nextPage, nextSize) };
    return router.resolve(target).fullPath === route.fullPath && reload ? reload() : router.replace(target);
  }

  return {
    path, filters, sort, page, pageSize, filtered, listQuery,
    applyFilters: (values: OrderListFilters, reload: () => Promise<void>) => navigate(values, sort.value, 1, reload),
    clearFilters: (reload: () => Promise<void>) => navigate({}, 'desc', 1, reload),
    changePage: (value: number) => navigate(filters.value, sort.value, value),
    changePageSize: (value: number) => navigate(filters.value, sort.value, 1, undefined, value),
    toggleSort: () => navigate(filters.value, sort.value === 'desc' ? 'asc' : 'desc', 1)
  };
}

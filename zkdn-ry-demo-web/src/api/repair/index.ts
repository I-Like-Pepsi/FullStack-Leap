import request, { StructuredRequestError } from '@/utils/request';
import type {
  DraftDetail, DraftSaveResult, DraftSummary, MineOrderRow, OperatorOrderRow,
  OrderActionResult, OrderDetail, OrderListFilters, OrderSort, OrderSubmitResult, Overview, RepairForm, RepairPage
} from './types';

export { StructuredRequestError as RepairRequestError };

export const repairPageSizes = [20, 50, 100];
export const defaultRepairPageSize = repairPageSizes[0];
const structured = { preserveErrorResponse: true };
const draftPath = (id: string) => '/repair/drafts/' + encodeURIComponent(id);
const orderPath = (number: string) => '/repair/orders/' + encodeURIComponent(number);

function multipart(form: RepairForm, fields: Record<string, string | number> = {}) {
  const data = new FormData();
  data.set('deviceType', form.deviceType);
  data.set('deviceLocation', form.deviceLocation);
  data.set('faultDescription', form.faultDescription);
  data.set('contactPhone', form.contactPhone);
  data.set('photoAction', form.photoAction);
  if (form.photoAction === 'REPLACE' && form.photo) {
    data.set('photo', form.photo);
  }
  for (const [name, value] of Object.entries(fields)) {
    data.set(name, String(value));
  }
  return data;
}

function multipartOptions(key?: string) {
  return {
    ...structured,
    headers: { repeatSubmit: false, ...(key && { 'Idempotency-Key': key }) }
  };
}

async function get<T>(url: string, params?: object): Promise<T> {
  const response = await request.get(url, { ...structured, params });
  return response.data;
}

async function photo(url: string, params?: object): Promise<Blob> {
  const result = await request.get(url, { ...structured, params, responseType: 'blob' });
  if (!(result instanceof Blob) || !['image/jpeg', 'image/png'].includes(result.type)) {
    throw new StructuredRequestError('照片读取失败');
  }
  return result;
}

export const repairApi = {
  drafts: (pageNum: number, pageSize = defaultRepairPageSize) => get<RepairPage<DraftSummary>>('/repair/drafts', { pageNum, pageSize }),
  draft: (id: string) => get<DraftDetail>(draftPath(id)),
  draftPhoto: (id: string, version: number) => photo(draftPath(id) + '/photo', { version }),
  async createDraft(form: RepairForm, key: string): Promise<DraftSaveResult> {
    const response = await request.post('/repair/drafts', multipart(form), multipartOptions(key));
    return response.data;
  },
  async updateDraft(id: string, version: number, form: RepairForm): Promise<DraftSaveResult> {
    const response = await request.put(draftPath(id), multipart(form, { version }), multipartOptions());
    return response.data;
  },
  async deleteDraft(id: string, version: number): Promise<void> {
    await request.delete(draftPath(id), { ...structured, params: { version } });
  },
  async submit(form: RepairForm, source: { key: string } | { draftId: string; draftVersion: number }): Promise<OrderSubmitResult> {
    const data = 'key' in source ? multipart(form) : multipart(form, source);
    const response = await request.post('/repair/orders', data, multipartOptions('key' in source ? source.key : undefined));
    return response.data;
  },
  mine: (pageNum: number, filters: OrderListFilters, sort: OrderSort, pageSize = defaultRepairPageSize) =>
    get<RepairPage<MineOrderRow>>('/repair/orders/mine', { ...filters, sort, pageNum, pageSize }),
  orders: (pageNum: number, filters: OrderListFilters, sort: OrderSort, pageSize = defaultRepairPageSize) =>
    get<RepairPage<OperatorOrderRow>>('/repair/orders', { ...filters, sort, pageNum, pageSize }),
  overview: () => get<Overview>('/repair/overview'),
  order: (number: string) => get<OrderDetail>(orderPath(number)),
  orderPhoto: (number: string) => photo(orderPath(number) + '/photo'),
  async accept(number: string): Promise<OrderActionResult> {
    const response = await request.post(orderPath(number) + '/accept', undefined, structured);
    return response.data;
  },
  async complete(number: string, repairResult: string, repairNote: string): Promise<OrderActionResult> {
    const response = await request.post(orderPath(number) + '/complete', { repairResult, repairNote }, structured);
    return response.data;
  },
  async unrepairable(number: string, unrepairableReason: string): Promise<OrderActionResult> {
    const response = await request.post(orderPath(number) + '/unrepairable', { unrepairableReason }, structured);
    return response.data;
  }
};

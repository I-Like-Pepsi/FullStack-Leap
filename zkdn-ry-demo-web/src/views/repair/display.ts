import type { DeviceType, RepairStatus, TimelineEvent } from '@/api/repair/types';
import { RepairRequestError } from '@/api/repair';

export const deviceLabels: Record<DeviceType, string> = {
  COMPUTER: '电脑',
  MONITOR: '显示器',
  PRINTER: '打印机',
  PROJECTOR: '投影仪',
  OTHER: '其他'
};

export const statusLabels: Record<RepairStatus, string> = {
  PENDING: '待接单',
  REPAIRING: '维修中',
  COMPLETED: '已完成',
  UNREPAIRABLE: '无法修复'
};

export const actionLabels: Record<TimelineEvent['action'], string> = {
  SUBMIT: '提交报修',
  ACCEPT: '接单',
  COMPLETE: '完成维修',
  MARK_UNREPAIRABLE: '判定无法修复'
};

const timeOptions = {
  timeZone: 'Asia/Shanghai',
  year: 'numeric',
  month: '2-digit',
  day: '2-digit',
  hour: '2-digit',
  minute: '2-digit',
  hourCycle: 'h23'
} as const;
const timeFormat = new Intl.DateTimeFormat('zh-CN', timeOptions);
const preciseTimeFormat = new Intl.DateTimeFormat('zh-CN', { ...timeOptions, second: '2-digit' });

export function displayTime(value: string, withSeconds = false) {
  return (withSeconds ? preciseTimeFormat : timeFormat).format(new Date(value)).replaceAll('/', '-');
}

export function pageFromQuery(value: unknown) {
  const page = typeof value === 'string' ? Number(value) : 1;
  return Number.isSafeInteger(page) && page > 0 && page <= 2147483647 ? page : 1;
}

export function statusFromQuery(value: unknown): RepairStatus | undefined {
  return typeof value === 'string' && Object.prototype.hasOwnProperty.call(statusLabels, value)
    ? (value as RepairStatus)
    : undefined;
}

export function fieldErrors(error: unknown): Record<string, string> {
  if (error instanceof RepairRequestError && error.code === 40001) {
    return (error.data as { fieldErrors?: Record<string, string> } | undefined)?.fieldErrors ?? {};
  }
  return {};
}

export function errorCode(error: unknown) {
  return error instanceof RepairRequestError ? error.code : undefined;
}

export function isUncertainOutcome(code: number | undefined) {
  return code === undefined || (code >= 500 && code < 600);
}

export function errorMessage(error: unknown, fallback: string) {
  return error instanceof RepairRequestError && !isUncertainOutcome(error.code)
    ? error.message
    : fallback;
}

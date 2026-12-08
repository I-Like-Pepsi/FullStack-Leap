export type DeviceType = 'COMPUTER' | 'MONITOR' | 'PRINTER' | 'PROJECTOR' | 'OTHER';
export type RepairStatus = 'PENDING' | 'REPAIRING' | 'COMPLETED' | 'UNREPAIRABLE';
export type RepairAction = 'ACCEPT' | 'COMPLETE' | 'MARK_UNREPAIRABLE';

export type OrderSort = 'asc' | 'desc';

export interface OrderListFilters {
  deviceType?: DeviceType;
  status?: RepairStatus;
  reporterName?: string;
  submittedFrom?: string;
  submittedTo?: string;
}

export interface RepairForm {
  deviceType: DeviceType | '';
  /** 设备上发生故障的部件或区域。 */
  deviceLocation: string;
  faultDescription: string;
  contactPhone: string;
  photoAction: 'KEEP' | 'REPLACE' | 'REMOVE';
  photo?: File;
}

export interface PhotoInfo {
  contentType: 'image/jpeg' | 'image/png';
  sizeBytes: number;
  originalFilename?: string | null;
}

export interface RepairPage<T> {
  rows: T[];
  total: number;
}

export interface DraftSaveResult {
  draftId: string;
  version: number;
  savedAt: string;
}

export interface DraftSummary extends DraftSaveResult {
  deviceType: DeviceType | null;
  deviceLocation: string | null;
  faultSummary: string | null;
}

export interface DraftDetail extends DraftSaveResult {
  deviceType: DeviceType | null;
  deviceLocation: string | null;
  faultDescription: string | null;
  contactPhone: string | null;
  photo: PhotoInfo | null;
}

export interface MineOrderRow {
  orderNo: string;
  deviceType: DeviceType;
  submittedAt: string;
  status: RepairStatus;
}

export interface OperatorOrderRow extends MineOrderRow {
  deviceLocation: string;
  reporterName: string;
}

export interface OrderSubmitResult {
  orderNo: string;
  status: RepairStatus;
  submittedAt: string;
  duplicate: boolean;
}

export interface TimelineEvent {
  eventNo: number;
  action: 'SUBMIT' | RepairAction;
  fromStatus: RepairStatus | null;
  toStatus: RepairStatus;
  actorName: string;
  occurredAt: string;
}

export interface OrderDetail extends OperatorOrderRow {
  faultDescription: string;
  contactPhone: string;
  photo: PhotoInfo | null;
  assigneeName: string | null;
  repairResult: string | null;
  repairNote: string | null;
  unrepairableReason: string | null;
  allowedActions: RepairAction[];
  timelineAvailable: boolean;
  timeline: TimelineEvent[];
}

export interface OrderActionResult {
  orderNo: string;
  status: RepairStatus;
  updatedAt: string;
}

export interface Overview {
  businessDate: string;
  timeZone: string;
  todayNew: number;
  pending: number;
  repairing: number;
  completed: number;
  unrepairable: number;
}

<template>
  <main class="repair-page repair-detail">
    <header class="repair-back">
      <el-button link type="primary" :icon="ArrowLeft" @click="goBack">
        {{ operator ? '返回工单列表' : '返回我的报修' }}
      </el-button>
    </header>

    <section v-if="!detail" class="repair-panel">
      <RepairState v-if="loading" heading="正在加载工单详情" loading />
      <RepairState v-else :heading="unavailable ? '工单不可查看' : '工单详情读取失败'" :tone="unavailable ? 'empty' : 'error'">
        <el-button v-if="!unavailable" @click="loadDetail()">重试</el-button>
        <el-button v-else @click="goBack">返回列表</el-button>
      </RepairState>
    </section>

    <template v-else>
      <section class="repair-panel repair-section order-summary">
        <div class="summary-title">
          <h1>{{ detail.orderNo }}</h1>
          <StatusBadge :status="detail.status" />
        </div>
        <p class="repair-muted">提交时间 <time :datetime="detail.submittedAt">{{ displayTime(detail.submittedAt) }}</time></p>
      </section>

      <section class="repair-panel repair-section">
        <h2>报修信息</h2>
        <dl class="info-grid">
          <div><dt>报修人</dt><dd>{{ detail.reporterName }}</dd></div>
          <div><dt>设备类型</dt><dd>{{ deviceLabels[detail.deviceType] }}</dd></div>
          <div><dt>故障部位</dt><dd>{{ detail.deviceLocation }}</dd></div>
          <div><dt>联系电话</dt><dd>{{ detail.contactPhone }}</dd></div>
          <div class="info-wide"><dt>故障描述</dt><dd>{{ detail.faultDescription }}</dd></div>
          <div class="info-wide">
            <dt>现场照片</dt>
            <dd>
              <el-image v-if="preview" class="repair-preview" :src="preview" :preview-src-list="[preview]" preview-teleported fit="contain" alt="工单现场照片" />
              <span v-else-if="!detail.photo" class="repair-muted">未上传照片</span>
              <div v-else-if="photoFailed" class="repair-detail-feedback" role="alert">
                <div class="repair-alert is-error"><el-icon aria-hidden="true"><WarningFilled /></el-icon>现场照片加载失败</div>
                <p class="repair-muted">其余信息照常显示。</p>
                <el-button link type="primary" @click="loadPhoto">重试</el-button>
              </div>
              <span v-else class="repair-muted" role="status">正在加载照片</span>
            </dd>
          </div>
        </dl>
      </section>

      <section class="repair-panel repair-section">
        <h2>状态流转</h2>
        <div v-if="!detail.timelineAvailable || refreshFailed" class="timeline-feedback repair-detail-feedback" role="status">
          <div class="repair-alert"><el-icon aria-hidden="true"><WarningFilled /></el-icon>{{ refreshFailed ? '详情刷新失败，当前显示上次读取的状态。' : '状态流转暂不可用' }}</div>
          <p v-if="!refreshFailed" class="repair-muted">保留已取得的工单状态和接单人。</p>
          <el-button link type="primary" :loading="loading" @click="loadDetail()">重新加载</el-button>
        </div>
        <ol v-if="detail.timelineAvailable" class="timeline" aria-label="工单状态流转">
          <li v-for="(event, index) in detail.timeline" :key="event.eventNo"
            :aria-current="index === detail.timeline.length - 1 ? 'step' : undefined">
            <div class="timeline-row">
              <strong>{{ actionLabels[event.action] }}</strong>
              <StatusBadge :status="event.toStatus" />
              <div class="timeline-meta repair-muted">
                <span>{{ event.actorName }}</span><time :datetime="event.occurredAt">{{ displayTime(event.occurredAt) }}</time>
              </div>
              <span v-if="index === detail.timeline.length - 1" class="current-event">当前状态</span>
            </div>
          </li>
        </ol>
      </section>

      <section class="repair-panel repair-section conclusion">
        <h2>处理结论</h2>
        <dl v-if="detail.status === 'COMPLETED'" class="info-grid">
          <div class="info-wide"><dt>维修结果</dt><dd>{{ detail.repairResult }}</dd></div>
          <div class="info-wide"><dt>备注</dt><dd>{{ detail.repairNote }}</dd></div>
        </dl>
        <dl v-else-if="detail.status === 'UNREPAIRABLE'" class="info-grid">
          <div class="info-wide"><dt>无法修复原因</dt><dd>{{ detail.unrepairableReason }}</dd></div>
        </dl>
        <div v-else class="conclusion-summary">
          <p class="repair-muted">
            {{ detail.status === 'PENDING' ? '等待运维接单' : '维修处理中' }}<span v-if="detail.assigneeName"> · 接单人 {{ detail.assigneeName }}</span>
          </p>
          <div v-if="detail.allowedActions.length && !refreshFailed" class="repair-actions">
            <el-button v-if="can('ACCEPT')" type="primary" :disabled="!!busy" @click="open('ACCEPT')">接单</el-button>
            <el-button v-if="can('MARK_UNREPAIRABLE')" type="danger" plain :disabled="!!busy" @click="open('MARK_UNREPAIRABLE')">无法修复</el-button>
            <el-button v-if="can('COMPLETE')" type="primary" :disabled="!!busy" @click="open('COMPLETE')">完成维修</el-button>
          </div>
        </div>
        <div v-if="feedback && actionConflict" class="repair-detail-feedback repair-action-feedback" role="status">
          <div class="repair-alert"><el-icon aria-hidden="true"><WarningFilled /></el-icon>{{ feedback }}</div>
          <p v-if="feedback === '工单状态已更新'" class="repair-muted">刷新后隐藏失效操作。</p>
          <el-button link type="primary" :loading="loading" @click="loadDetail()">查看最新详情</el-button>
        </div>
        <p v-else-if="feedback" class="repair-action-feedback" role="status">{{ feedback }}</p>
      </section>
    </template>

    <el-dialog v-model="dialogOpen" :title="dialogTitle" :width="selectedAction === 'ACCEPT' ? '470px' : '540px'" modal-class="repair-modal-mask"
      :close-on-click-modal="false" :close-on-press-escape="!busy" :show-close="!busy" @open-auto-focus="focusDialog">
      <div v-if="selectedAction === 'ACCEPT'" class="accept-copy">
        <p>确认接取 {{ detail?.orderNo }}？</p>
        <p class="repair-muted">接单成功后，工单进入维修中。</p>
      </div>
      <el-form v-else label-position="top" @submit.prevent="submitAction">
        <template v-if="selectedAction === 'COMPLETE'">
          <el-form-item label="维修结果" for="repair-result" required :error="errors.repairResult">
            <div class="repair-counted-input">
              <el-input id="repair-result" v-model="result" name="repairResult" type="textarea" :rows="3" :disabled="!!busy"
                placeholder="说明处理方式与验证结果" :aria-invalid="!!errors.repairResult" @input="delete errors.repairResult" />
              <span class="repair-count">{{ [...result].length }} / 500</span>
            </div>
          </el-form-item>
          <el-form-item label="备注" for="repair-note" required :error="errors.repairNote">
            <div class="repair-counted-input">
              <el-input id="repair-note" v-model="note" name="repairNote" type="textarea" :rows="3" :disabled="!!busy"
                placeholder="无补充时可填「无」" :aria-invalid="!!errors.repairNote" @input="delete errors.repairNote" />
              <span class="repair-count">{{ [...note].length }} / 300</span>
            </div>
          </el-form-item>
        </template>
        <el-form-item v-else label="无法修复原因" for="repair-reason" required :error="errors.unrepairableReason">
          <div class="repair-counted-input">
            <el-input id="repair-reason" v-model="reason" name="unrepairableReason" type="textarea" :rows="3" :disabled="!!busy"
              placeholder="请填写无法修复的具体原因" :aria-invalid="!!errors.unrepairableReason" @input="delete errors.unrepairableReason" />
            <span class="repair-count">{{ [...reason].length }} / 500</span>
          </div>
        </el-form-item>
      </el-form>
      <div v-if="dialogError" class="repair-detail-feedback" role="alert">
        <div class="repair-alert is-error"><el-icon aria-hidden="true"><WarningFilled /></el-icon>{{ dialogError }}</div>
        <el-button v-if="can(selectedAction)" link type="primary" :disabled="busy" @click="submitAction">重试</el-button>
      </div>
      <template #footer>
        <el-button id="repair-action-cancel" :disabled="!!busy" @click="dialogOpen = false">取消</el-button>
        <el-button type="primary" :loading="!!busy" :disabled="!can(selectedAction)" @click="submitAction">
          {{ selectedAction === 'ACCEPT' ? '确认接单' : '提交' }}
        </el-button>
      </template>
    </el-dialog>
  </main>
</template>

<script setup lang="ts">
import { ArrowLeft, WarningFilled } from '@element-plus/icons-vue';
import { computed, nextTick, onBeforeUnmount, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { repairApi } from '@/api/repair';
import type { OrderDetail, RepairAction } from '@/api/repair/types';
import { useUserStore } from '@/store/modules/user';
import { getRepairRole } from '@/utils/repair-role';
import RepairState from '../components/RepairState.vue';
import StatusBadge from '../components/StatusBadge.vue';
import { actionLabels, deviceLabels, displayTime, errorCode, errorMessage, fieldErrors, isUncertainOutcome } from '../display';
import { orderListReturnQuery } from '../order-list-query';
import '../repair.scss';

const route = useRoute();
const router = useRouter();
const user = useUserStore();
const operator = computed(() => getRepairRole(user.roles) === 'operator');
const number = computed(() => typeof route.params.orderNo === 'string' ? route.params.orderNo : '');
const detail = ref<OrderDetail>();
const loading = ref(true);
const refreshFailed = ref(false);
const unavailable = ref(false);
const photoFailed = ref(false);
const preview = ref('');
const feedback = ref('');
const actionConflict = ref(false);
const dialogOpen = ref(false);
const selectedAction = ref<RepairAction>('ACCEPT');
const dialogTitle = computed(() => ({
  ACCEPT: '确认接单', COMPLETE: '完成维修', MARK_UNREPAIRABLE: '无法修复'
})[selectedAction.value]);
const busy = ref(false);
const result = ref('');
const note = ref('');
const reason = ref('');
const errors = ref<Record<string, string>>({});
const dialogError = ref('');
let detailRevision = 0;
let photoRevision = 0;

const fieldIds: Record<string, string> = {
  repairResult: 'repair-result',
  repairNote: 'repair-note',
  unrepairableReason: 'repair-reason'
};

function goBack() {
  const path = operator.value ? '/repair/ops/orders' : '/repair/mine';
  return router.push({ path, query: orderListReturnQuery(route.query, operator.value) });
}

function clearPhoto() {
  photoRevision += 1;
  if (preview.value) URL.revokeObjectURL(preview.value);
  preview.value = '';
  photoFailed.value = false;
}

async function loadPhoto() {
  const revision = ++photoRevision;
  photoFailed.value = false;
  try {
    const photo = await repairApi.orderPhoto(number.value);
    if (revision !== photoRevision) return;
    if (preview.value) URL.revokeObjectURL(preview.value);
    preview.value = URL.createObjectURL(photo);
  } catch {
    if (revision === photoRevision) photoFailed.value = true;
  }
}

async function loadDetail() {
  const revision = ++detailRevision;
  loading.value = true;
  try {
    const current = await repairApi.order(number.value);
    if (revision !== detailRevision) return undefined;
    detail.value = current;
    refreshFailed.value = false;
    unavailable.value = false;
    if (current.photo && !preview.value && !photoFailed.value) void loadPhoto();
    return current;
  } catch (error) {
    if (revision !== detailRevision) return undefined;
    const code = errorCode(error);
    unavailable.value = code === 404 || code === 403 || code === 400;
    if (unavailable.value) {
      detail.value = undefined;
      clearPhoto();
    }
    refreshFailed.value = true;
    return undefined;
  } finally {
    if (revision === detailRevision) loading.value = false;
  }
}

watch(number, () => {
  clearPhoto();
  detail.value = undefined;
  feedback.value = '';
  actionConflict.value = false;
  dialogOpen.value = false;
  void loadDetail();
}, { immediate: true });

function can(action: RepairAction) {
  return detail.value?.allowedActions.includes(action) && !refreshFailed.value;
}

function open(action: RepairAction) {
  if (!can(action)) return;
  feedback.value = '';
  actionConflict.value = false;
  selectedAction.value = action;
  result.value = '';
  note.value = '';
  reason.value = '';
  errors.value = {};
  dialogError.value = '';
  dialogOpen.value = true;
}

function focusDialog() {
  const id = selectedAction.value === 'ACCEPT' ? 'repair-action-cancel'
    : selectedAction.value === 'COMPLETE' ? fieldIds.repairResult : fieldIds.unrepairableReason;
  document.getElementById(id)?.focus();
}

async function showErrors(values: Record<string, string>) {
  errors.value = values;
  const first = Object.keys(values)[0];
  if (first) {
    await nextTick();
    document.getElementById(fieldIds[first])?.focus();
  }
}

function validate(action: RepairAction) {
  const values: Record<string, string> = {};
  const check = (key: string, label: string, value: string, limit: number) => {
    const text = value.trim();
    if (!text) values[key] = '请填写' + label;
    else if ([...text].length > limit) values[key] = label + '最多 ' + limit + ' 字';
  };
  if (action === 'COMPLETE') {
    check('repairResult', '维修结果', result.value, 500);
    check('repairNote', '备注', note.value, 300);
  } else if (action === 'MARK_UNREPAIRABLE') {
    check('unrepairableReason', '无法修复原因', reason.value, 500);
  }
  void showErrors(values);
  return !Object.keys(values).length;
}

async function submitAction() {
  const action = selectedAction.value;
  if (busy.value || !can(action) || !validate(action)) return;
  const orderNo = number.value;
  busy.value = true;
  dialogError.value = '';
  try {
    if (action === 'ACCEPT') await repairApi.accept(orderNo);
    else if (action === 'COMPLETE') await repairApi.complete(orderNo, result.value, note.value);
    else await repairApi.unrepairable(orderNo, reason.value);
    if (orderNo !== number.value) return;
    dialogOpen.value = false;
    feedback.value = action === 'ACCEPT' ? '接单成功' : '处理结论已提交';
    await loadDetail();
  } catch (error) {
    if (orderNo !== number.value) return;
    const code = errorCode(error);
    const values = fieldErrors(error);
    if (Object.keys(values).length) {
      void showErrors(values);
      return;
    }
    if (code === 40901 || code === 40902 || code === 403 || code === 404) {
      dialogOpen.value = false;
      actionConflict.value = true;
      feedback.value = code === 40901 ? '工单已被接单' : errorMessage(error, '工单状态已更新');
      await loadDetail();
      return;
    }
    if (isUncertainOutcome(code)) {
      const current = await loadDetail();
      if (current && !current.allowedActions.includes(action)) {
        actionConflict.value = true;
        feedback.value = '工单状态已更新';
        dialogOpen.value = false;
      } else {
        dialogError.value = !current ? '操作结果暂未确认，请关闭此窗口并重新加载详情。'
          : code === undefined ? '操作结果暂未确认，已保留当前输入，可重试。' : '处理结果提交失败，已保留当前输入';
      }
      return;
    }
    dialogError.value = errorMessage(error, '处理失败，请重试');
  } finally {
    busy.value = false;
  }
}

onBeforeUnmount(() => {
  detailRevision += 1;
  clearPhoto();
});
</script>

<style scoped>
.summary-title,
.timeline-row,
.timeline-meta,
.conclusion-summary {
  display: flex;
  align-items: center;
  gap: 10px;
}

.summary-title {
  margin-bottom: 8px;
}

.order-summary time { margin-inline-start: 8px; }

.repair-back {
  margin-bottom: 12px;
}

.summary-title h1 {
  margin: 0;
  font-size: 20px;
  font-weight: 650;
}

.info-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px 24px;
  margin: 0;
}

.info-grid dt {
  margin-bottom: 5px;
  color: var(--el-text-color-secondary);
}

.info-grid dd {
  margin: 0;
  line-height: 1.5;
  white-space: pre-wrap;
  overflow-wrap: anywhere;
}

.info-wide {
  grid-column: 1 / -1;
}

.timeline {
  margin: 0;
  padding: 0;
  list-style: none;
}

.timeline li {
  position: relative;
  margin-left: 5px;
  padding: 0 0 16px 17px;
  border-left: 1px solid var(--el-border-color);
}

.timeline li:last-child {
  padding-bottom: 0;
  border-color: transparent;
}

.timeline li::before {
  position: absolute;
  top: 7px;
  left: -6px;
  width: 11px;
  height: 11px;
  border: 2px solid var(--el-color-primary-light-5);
  border-radius: 50%;
  background: var(--el-bg-color);
  content: '';
}

.timeline li[aria-current]::before {
  border-color: var(--el-color-primary);
  background: var(--el-color-primary);
}

.timeline-row {
  flex-wrap: wrap;
}

.timeline-meta {
  order: 1;
  width: 100%;
}

.timeline-feedback {
  margin-bottom: 12px;
}

.current-event,
.repair-action-feedback {
  color: var(--el-color-primary);
}

.conclusion-summary {
  justify-content: space-between;
  flex-wrap: wrap;
}

.conclusion-summary .repair-actions {
  margin-inline-start: auto;
}

.repair-detail-feedback {
  display: grid;
  gap: 8px;
  justify-items: start;
}

.repair-detail-feedback .repair-alert {
  width: 100%;
}

.repair-action-feedback {
  margin-top: 10px;
}

.accept-copy p:first-child {
  margin: 12px 0;
}

@media (min-width: 993px) {
  .repair-detail .repair-section {
    padding: 12px 18px;
  }

  .repair-detail .repair-section h2 {
    margin-bottom: 10px;
  }

  .repair-detail .repair-section:not(.conclusion) h2 {
    padding-bottom: 8px;
    border-bottom: 1px solid var(--el-border-color-lighter);
  }

  .summary-title {
    margin-bottom: 4px;
    gap: 24px;
  }

  .summary-title h1 { font-size: 24px; font-weight: 600; }

  .info-grid {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    gap: 14px 0;
  }

  .info-grid > div {
    display: grid;
    grid-template-columns: 6rem minmax(0, 1fr);
    align-items: baseline;
  }

  .info-grid dt { margin: 0; }

  .timeline li {
    padding: 0 0 2px 14px;
  }

  .timeline li::before {
    top: 13px;
    left: -5px;
    width: 9px;
    height: 9px;
    background: var(--el-text-color-placeholder);
    border: none;
  }

  .timeline li[aria-current]::before {
    box-shadow: 0 0 0 3px var(--el-color-primary-light-7);
  }

  .timeline-row {
    display: grid;
    grid-template-columns: 128px 76px minmax(0, 1fr) max-content;
    align-items: start;
    min-height: 50px;
    padding: 5px 8px;
    border-radius: 8px;
  }

  .timeline-row .repair-status { justify-self: start; }

  .timeline-meta {
    display: grid;
    grid-template-columns: minmax(70px, max-content) max-content;
    gap: 26px;
    order: 0;
  }

  .timeline-row > strong,
  .timeline-meta,
  .current-event {
    padding-block: 3px;
  }

  .timeline li[aria-current] .timeline-row {
    background: var(--el-color-primary-light-9);
  }

  .current-event { font-weight: 600; }
}
</style>

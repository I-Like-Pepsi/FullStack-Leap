<template>
  <main class="repair-page">
    <header class="repair-header"><h1>提交报修</h1></header>

    <section v-if="submitted" class="repair-panel submission-success" aria-labelledby="submission-result">
      <el-icon class="success-icon" aria-hidden="true"><Check /></el-icon>
      <h2 id="submission-result" ref="successHeading" tabindex="-1">
        {{ submitted.duplicate ? '本次报修已提交' : '报修提交成功' }}
      </h2>
      <div class="success-order">
        <span>报修单号 <strong>{{ submitted.orderNo }}</strong></span>
        <StatusBadge :status="submitted.status" />
      </div>
      <div class="repair-actions">
        <el-button @click="router.push('/repair/mine')">返回我的报修</el-button>
        <el-button type="primary" @click="router.push('/repair/orders/' + submitted.orderNo)">查看工单详情</el-button>
      </div>
    </section>

    <section v-else-if="loading || loadError" class="repair-panel">
      <RepairState v-if="loading" heading="正在加载草稿" loading />
      <RepairState v-else :heading="loadError" tone="error">
        <el-button v-if="loadRetry" @click="loadDraft(draftId)">重试</el-button>
        <el-button @click="returnToDrafts">返回草稿列表</el-button>
      </RepairState>
    </section>

    <el-form v-else class="repair-panel repair-submission-form" :model="form" label-position="top" @submit.prevent="submitOrder">
      <section class="repair-section">
        <h2>设备信息</h2>
        <div class="form-columns">
          <el-form-item label="设备类型" for="repair-device-type" required :error="errors.deviceType">
            <el-select id="repair-device-type" v-model="form.deviceType" name="deviceType" placeholder="请选择设备类型" class="full-control"
              popper-class="repair-device-popper" :show-arrow="!desktop" :offset="desktop ? 4 : 12" placement="bottom-start"
              :disabled="!!busy" :aria-invalid="!!errors.deviceType" @change="clearError('deviceType')">
              <el-option v-for="(label, value) in deviceLabels" :key="value" :label="label" :value="value" />
            </el-select>
          </el-form-item>
          <el-form-item label="故障部位" for="repair-device-location" required :error="errors.deviceLocation">
            <el-input id="repair-device-location" v-model="form.deviceLocation" name="deviceLocation" placeholder="例如：屏幕、键盘、进纸口"
              :disabled="!!busy" :aria-invalid="!!errors.deviceLocation" aria-describedby="repair-location-hint"
              @input="clearError('deviceLocation')" />
            <p id="repair-location-hint" class="repair-form-note">最多 100 字</p>
          </el-form-item>
        </div>
      </section>

      <section class="repair-section">
        <h2>故障与联系方式</h2>
        <el-form-item label="故障描述" for="repair-fault-description" required :error="errors.faultDescription">
          <div class="repair-counted-input">
            <el-input id="repair-fault-description" v-model="form.faultDescription" name="faultDescription" type="textarea" :rows="3"
              placeholder="请描述故障现象及发生时的操作" :disabled="!!busy" :aria-invalid="!!errors.faultDescription"
              aria-describedby="repair-fault-hint" @input="clearError('faultDescription')" />
            <span id="repair-fault-hint" class="repair-count">{{ [...form.faultDescription].length }} / 500</span>
          </div>
        </el-form-item>
        <div class="form-columns">
          <el-form-item label="联系电话" for="repair-contact-phone" required :error="errors.contactPhone">
            <el-input id="repair-contact-phone" v-model="form.contactPhone" name="contactPhone" type="tel" autocomplete="tel" placeholder="请输入手机或座机"
              :disabled="!!busy" :aria-invalid="!!errors.contactPhone" :aria-describedby="errors.contactPhone ? undefined : 'repair-phone-hint'"
              @input="clearError('contactPhone')" />
            <p v-if="!errors.contactPhone" id="repair-phone-hint" class="repair-form-note">支持 6–20 位数字，可含空格或常用分隔符</p>
          </el-form-item>
        </div>
      </section>

      <section class="repair-section photo-section">
        <h2>现场照片 <span class="optional-label">选填</span></h2>
        <input ref="fileInput" type="file" accept="image/jpeg,image/png,.jpeg,.jpg,.png" hidden @change="choosePhoto" />
        <div v-if="preview || hasStoredPhoto && form.photoAction === 'KEEP'" class="photo-row">
          <div v-if="currentPhoto" class="photo-file">
            <el-icon class="photo-icon" aria-hidden="true"><Picture /></el-icon>
            <div class="photo-copy">
              <strong>{{ currentPhoto.originalFilename || (currentPhoto.contentType === 'image/jpeg' ? '现场照片.jpg' : '现场照片.png') }}</strong>
              <small>{{ currentPhoto.contentType === 'image/jpeg' ? 'JPEG' : 'PNG' }} · {{ photoSize(currentPhoto.sizeBytes) }}</small>
            </div>
          </div>
          <div v-if="!preview" class="repair-muted">
            {{ photoError ? '照片读取失败' : '正在加载照片' }}
            <el-button v-if="photoError" link type="primary" @click="retryPhoto">重试</el-button>
          </div>
          <div class="photo-actions">
            <el-button v-if="preview" link type="primary" @click="previewOpen = true">预览照片</el-button>
            <el-button link type="primary" :disabled="!!busy" @click="fileInput?.click()">替换照片</el-button>
            <el-button link type="danger" :disabled="!!busy" @click="removePhoto">移除照片</el-button>
          </div>
        </div>
        <el-button v-else class="upload-placeholder" :disabled="!!busy" @click="fileInput?.click()">
          <el-icon class="photo-icon" aria-hidden="true"><Plus /></el-icon>
          <span class="photo-copy"><strong>添加照片</strong><small>最多 1 张 · JPEG 或 PNG · 最大 5 MiB</small></span>
        </el-button>
        <div v-if="errors.photo" class="repair-form-feedback" role="alert">
          <div class="repair-alert is-error"><el-icon aria-hidden="true"><WarningFilled /></el-icon>{{ errors.photo }}</div>
          <el-button link type="primary" :disabled="!!busy" @click="fileInput?.click()">替换照片</el-button>
        </div>
      </section>

      <div v-if="conflict" class="repair-section form-feedback" role="status">
        <strong>草稿已在其他设备更新</strong>
        <p class="repair-muted">当前输入已保留。核对后可以打开最新草稿。</p>
        <el-button @click="reopenDraft">打开最新草稿</el-button>
      </div>
      <div v-else-if="feedback || errors.form" class="repair-section repair-form-feedback" role="status">
        <div class="repair-alert" :class="{ 'is-error': saveFailed || errors.form }"><el-icon aria-hidden="true"><WarningFilled /></el-icon>{{ errors.form || feedback }}</div>
        <template v-if="removed">
          <el-button link type="primary" @click="returnToDrafts">返回草稿</el-button>
        </template>
        <template v-else-if="unknownSubmission">
          <p v-if="!submitKeyConflict" class="repair-muted">也可前往「我的报修」核对。</p>
          <div class="feedback-actions">
            <el-button v-if="!submitKeyConflict" link type="primary" :disabled="!!busy" @click="submitOrder">重试本次提交</el-button>
            <el-button link type="primary" @click="router.push('/repair/mine')">查看我的报修</el-button>
            <el-button v-if="!savedDraft" link type="primary" @click="startAnother">核对后发起新报修</el-button>
          </div>
        </template>
        <el-button v-else-if="saveFailed" link type="primary" :disabled="!!busy" @click="saveDraft">重试</el-button>
      </div>

      <footer class="repair-section form-footer">
        <div class="repair-muted" :class="{ 'draft-saved': savedDraft && !dirty && !conflict }" role="status">
          <template v-if="savedDraft">{{ conflict ? '最近保存 ·' : !dirty ? '草稿已保存 · 最近保存' : '最近保存' }} {{ displayTime(savedDraft.savedAt, conflict) }}</template>
        </div>
        <div class="repair-actions">
          <el-button :loading="busy === 'save'" :disabled="!!busy || conflict || removed || unknownSubmission || saveFailed" @click="saveDraft">
            保存草稿
          </el-button>
          <el-button type="primary" native-type="submit" :loading="busy === 'submit'" :disabled="!!busy || conflict || removed || !!firstSaveAttempt || unknownSubmission">
            提交报修
          </el-button>
        </div>
      </footer>
    </el-form>
    <el-image-viewer v-if="previewOpen && preview" :url-list="[preview]" teleported @close="previewOpen = false" />
  </main>
</template>

<script setup lang="ts">
import { Check, Picture, Plus, WarningFilled } from '@element-plus/icons-vue';
import { ElMessage, ElMessageBox } from 'element-plus';
import { computed, nextTick, onBeforeUnmount, reactive, ref, watch } from 'vue';
import { onBeforeRouteLeave, onBeforeRouteUpdate, useRoute, useRouter } from 'vue-router';
import { repairApi } from '@/api/repair';
import type { DraftSaveResult, OrderSubmitResult, PhotoInfo, RepairForm } from '@/api/repair/types';
import { useAppStore } from '@/store/modules/app';
import RepairState from '../components/RepairState.vue';
import StatusBadge from '../components/StatusBadge.vue';
import { deviceLabels, displayTime, errorCode, errorMessage, fieldErrors, isUncertainOutcome } from '../display';
import '../repair.scss';

type Source = { key: string } | { draftId: string; draftVersion: number };

const blank = (): RepairForm => ({
  deviceType: '', deviceLocation: '', faultDescription: '', contactPhone: '', photoAction: 'KEEP', photo: undefined
});
const route = useRoute();
const router = useRouter();
const desktop = computed(() => useAppStore().device === 'desktop');
const draftId = computed(() => typeof route.query.draftId === 'string' ? route.query.draftId : '');
const form = reactive(blank());
const baseline = ref(blank());
const dirty = computed(() => (Object.keys(form) as (keyof RepairForm)[]).some(key => form[key] !== baseline.value[key]));
const savedDraft = ref<DraftSaveResult>();
const submitted = ref<OrderSubmitResult>();
const successHeading = ref<HTMLElement>();
const fileInput = ref<HTMLInputElement>();
const preview = ref('');
const previewOpen = ref(false);
const hasStoredPhoto = ref(false);
const storedPhoto = ref<PhotoInfo>();
const currentPhoto = computed(() => form.photo ? localPhotoInfo(form.photo) : storedPhoto.value);
const photoError = ref(false);
const errors = ref<Record<string, string>>({});
const feedback = ref('');
const saveFailed = ref(false);
const conflict = ref(false);
const removed = ref(false);
const busy = ref<'save' | 'submit'>();
const loading = ref(false);
const loadError = ref('');
const loadRetry = ref(false);
const unknownSubmission = ref(false);
const submitKeyConflict = ref(false);
const firstSaveAttempt = ref<{ form: RepairForm; key: string }>();
let submitAttempt: { form: RepairForm; source: Source } | undefined;
let loadRevision = 0;
let photoRevision = 0;

const fieldIds = {
  deviceType: 'repair-device-type',
  deviceLocation: 'repair-device-location',
  faultDescription: 'repair-fault-description',
  contactPhone: 'repair-contact-phone'
};

const photoFormatError = '请选择 JPEG 或 PNG，单张最大 5 MiB';

function localPhotoInfo(file: File): PhotoInfo {
  const jpeg = file.type === 'image/jpeg' || (!file.type && /\.jpe?g$/i.test(file.name));
  return { originalFilename: file.name, sizeBytes: file.size, contentType: jpeg ? 'image/jpeg' : 'image/png' };
}

function photoSize(bytes: number) {
  if (bytes >= 1024 * 1024) return `${(bytes / (1024 * 1024)).toFixed(1)} MiB`;
  if (bytes >= 1024) return `${(bytes / 1024).toFixed(1)} KiB`;
  return `${bytes} B`;
}

function previewPhoto(blob?: Blob) {
  if (preview.value) URL.revokeObjectURL(preview.value);
  previewOpen.value = false;
  preview.value = blob ? URL.createObjectURL(blob) : '';
}

async function loadStoredPhoto(id: string, version: number) {
  const revision = ++photoRevision;
  photoError.value = false;
  try {
    const image = await repairApi.draftPhoto(id, version);
    if (revision === photoRevision) previewPhoto(image);
  } catch (error) {
    if (revision !== photoRevision) return;
    if (errorCode(error) === 40903) conflict.value = true;
    photoError.value = true;
  }
}

async function loadDraft(id: string) {
  const revision = ++loadRevision;
  photoRevision += 1;
  feedback.value = '';
  errors.value = {};
  conflict.value = false;
  removed.value = false;
  hasStoredPhoto.value = false;
  storedPhoto.value = undefined;
  photoError.value = false;
  savedDraft.value = undefined;
  submitted.value = undefined;
  saveFailed.value = false;
  unknownSubmission.value = false;
  submitKeyConflict.value = false;
  firstSaveAttempt.value = undefined;
  submitAttempt = undefined;
  previewPhoto();
  loadError.value = '';
  Object.assign(form, blank());
  baseline.value = { ...form };
  loading.value = !!id;
  if (!id) return;
  try {
    const draft = await repairApi.draft(id);
    if (revision !== loadRevision) return;
    savedDraft.value = draft;
    Object.assign(form, {
      deviceType: draft.deviceType ?? '',
      deviceLocation: draft.deviceLocation ?? '',
      faultDescription: draft.faultDescription ?? '',
      contactPhone: draft.contactPhone ?? ''
    });
    baseline.value = { ...form };
    hasStoredPhoto.value = !!draft.photo;
    storedPhoto.value = draft.photo ?? undefined;
    if (draft.photo) await loadStoredPhoto(draft.draftId, draft.version);
  } catch (error) {
    if (revision !== loadRevision) return;
    loadRetry.value = errorCode(error) !== 404 && errorCode(error) !== 403;
    loadError.value = loadRetry.value ? '草稿读取失败' : '草稿不可查看';
  } finally {
    if (revision === loadRevision) loading.value = false;
  }
}

watch(draftId, (id) => {
  if (!id || id !== savedDraft.value?.draftId) void loadDraft(id);
}, { immediate: true });

function retryPhoto() {
  const draft = savedDraft.value;
  if (draft) return loadStoredPhoto(draft.draftId, draft.version);
}

function choosePhoto(event: Event) {
  const input = event.target as HTMLInputElement;
  const file = input.files?.[0];
  input.value = '';
  if (!file || busy.value) return;
  clearError('photo');
  if (file.size === 0 || file.size > 5 * 1024 * 1024) {
    errors.value.photo = file.size ? photoFormatError : '请选择非空照片';
    return;
  }
  if (file.type && file.type !== 'image/jpeg' && file.type !== 'image/png') {
    errors.value.photo = photoFormatError;
    return;
  }
  photoRevision += 1;
  form.photo = file;
  form.photoAction = 'REPLACE';
  previewPhoto(file);
}

function removePhoto() {
  photoRevision += 1;
  previewPhoto();
  form.photo = undefined;
  form.photoAction = hasStoredPhoto.value ? 'REMOVE' : 'KEEP';
  clearError('photo');
}

function clearError(key: string) {
  delete errors.value[key];
  delete errors.value.form;
}

async function reportErrors(values: Record<string, string>) {
  errors.value = values;
  const first = Object.keys(fieldIds).find(key => !!values[key]) as keyof typeof fieldIds | undefined;
  if (first) {
    await nextTick();
    document.getElementById(fieldIds[first])?.focus();
  }
}

function validate(fields: RepairForm, required: boolean) {
  const next: Record<string, string> = {};
  const faultPart = fields.deviceLocation.trim();
  const description = fields.faultDescription.trim();
  const phone = fields.contactPhone.trim();
  if (required && !fields.deviceType) next.deviceType = '请选择设备类型';
  if (required && !faultPart) next.deviceLocation = '请填写故障部位';
  else if ([...faultPart].length > 100) next.deviceLocation = '故障部位最多 100 字';
  if (required && !description) next.faultDescription = '请填写故障描述';
  else if ([...description].length > 500) next.faultDescription = '故障描述最多 500 字';
  if (required && !phone) next.contactPhone = '请输入联系电话';
  else if ((required ? fields.contactPhone : phone).length > 30) next.contactPhone = '联系电话最多 30 字';
  else if (required && (!/^[0-9 +()-]+$/.test(phone) || !/^\d{6,20}$/.test(phone.replace(/[^0-9]/g, '')))) {
    next.contactPhone = '请输入含 6–20 位数字的手机或座机号码';
  }
  const hasPhoto = fields.photoAction === 'REPLACE' || (hasStoredPhoto.value && fields.photoAction === 'KEEP');
  if (!required && !fields.deviceType && !faultPart && !description && !phone && !hasPhoto) {
    next.form = '请填写至少一项内容或添加现场照片';
  }
  void reportErrors(next);
  return !Object.keys(next).length;
}

function reportFailure(error: unknown, fallback: string) {
  const code = errorCode(error);
  const values = fieldErrors(error);
  if (Object.keys(values).length) {
    void reportErrors(values);
  } else if (code === 40903) {
    conflict.value = true;
  } else if (code === 40904 || code === 404) {
    removed.value = true;
    feedback.value = '这份草稿已提交或已删除';
  } else if (code === 413 || code === 415) {
    errors.value.photo = photoFormatError;
  } else {
    feedback.value = errorMessage(error, fallback);
  }
  return code;
}

async function saveDraft() {
  if (busy.value || conflict.value || removed.value || unknownSubmission.value) return;
  const cached = firstSaveAttempt.value;
  if (!cached && !validate(form, false)) return;
  const current = savedDraft.value;
  const snapshot = cached?.form ?? { ...form };
  feedback.value = '';
  saveFailed.value = false;
  busy.value = 'save';
  try {
    const result = current
      ? await repairApi.updateDraft(current.draftId, current.version, snapshot)
      : await repairApi.createDraft(snapshot, (firstSaveAttempt.value ??= { form: snapshot, key: crypto.randomUUID() }).key);
    firstSaveAttempt.value = undefined;
    savedDraft.value = result;
    if (!current && result.version !== 1) {
      conflict.value = true;
      return;
    }
    hasStoredPhoto.value = snapshot.photoAction === 'KEEP' ? hasStoredPhoto.value : snapshot.photoAction === 'REPLACE';
    if (snapshot.photoAction === 'REPLACE' && snapshot.photo) storedPhoto.value = localPhotoInfo(snapshot.photo);
    if (snapshot.photoAction === 'REMOVE') storedPhoto.value = undefined;
    if (form.photo === snapshot.photo && form.photoAction === snapshot.photoAction) {
      form.photoAction = 'KEEP';
      form.photo = undefined;
    } else if (hasStoredPhoto.value && form.photoAction === 'KEEP' && !preview.value) {
      // 首次保存的重试可能已存下原照片，保留用户在重试前做出的移除操作。
      form.photoAction = 'REMOVE';
    }
    baseline.value = { ...snapshot, photoAction: 'KEEP', photo: undefined };
    ElMessage.success(dirty.value ? '草稿已保存，当前修改尚未保存' : '草稿保存成功');
    if (!draftId.value) {
      await router.replace({ path: route.path, query: { ...route.query, draftId: result.draftId } });
    }
  } catch (error) {
    const code = reportFailure(error, '草稿保存失败，已保留当前输入');
    saveFailed.value = !!feedback.value && !removed.value;
    if (!isUncertainOutcome(code)) firstSaveAttempt.value = undefined;
  } finally {
    busy.value = undefined;
  }
}

async function submitOrder() {
  if (busy.value || conflict.value || removed.value || firstSaveAttempt.value || submitKeyConflict.value) return;
  if (!submitAttempt && !validate(form, true)) return;
  const current = savedDraft.value;
  const attempt = submitAttempt ?? {
    form: { ...form },
    source: current ? { draftId: current.draftId, draftVersion: current.version } : { key: crypto.randomUUID() }
  };
  feedback.value = '';
  saveFailed.value = false;
  busy.value = 'submit';
  try {
    submitted.value = await repairApi.submit(attempt.form, attempt.source);
    baseline.value = { ...form };
    submitAttempt = undefined;
    unknownSubmission.value = false;
    previewPhoto();
    await nextTick();
    successHeading.value?.focus();
  } catch (error) {
    const code = reportFailure(error, '暂未确认提交结果');
    unknownSubmission.value = isUncertainOutcome(code) || code === 40905;
    submitKeyConflict.value = code === 40905;
    submitAttempt = unknownSubmission.value ? attempt : undefined;
  } finally {
    busy.value = undefined;
  }
}

async function startAnother() {
  try {
    await ElMessageBox.confirm('确认已核对原请求，并要提交不同的报修事项？', '发起新报修', {
      confirmButtonText: '确认发起新报修', cancelButtonText: '取消', type: 'warning'
    });
    submitAttempt = undefined;
    unknownSubmission.value = false;
    submitKeyConflict.value = false;
    feedback.value = '';
  } catch {
    // 保留原请求以便继续核对。
  }
}

async function confirmLeave() {
  if (busy.value) return false;
  if (!dirty.value) return true;
  try {
    await ElMessageBox.confirm('离开后，本次未保存的修改将丢失。', '有未保存的修改', {
      customClass: 'repair-message-box', modalClass: 'repair-modal-mask', confirmButtonClass: 'repair-danger-confirm', autofocus: false,
      closeOnClickModal: false, confirmButtonText: '放弃修改', cancelButtonText: '继续编辑'
    });
    return true;
  } catch {
    return false;
  }
}

async function reopenDraft() {
  const id = savedDraft.value?.draftId || draftId.value;
  if (id && await confirmLeave()) await loadDraft(id);
}

function returnToDrafts() {
  return router.push({ path: '/repair/mine', query: { tab: 'drafts', page: route.query.page, pageSize: route.query.pageSize } });
}

function beforeUnload(event: BeforeUnloadEvent) {
  event.preventDefault();
  event.returnValue = true;
}

watch(dirty, (value) => {
  if (value) window.addEventListener('beforeunload', beforeUnload);
  else window.removeEventListener('beforeunload', beforeUnload);
}, { flush: 'sync' });

onBeforeRouteLeave(confirmLeave);
onBeforeRouteUpdate((to, from) => {
  if (to.query.draftId === from.query.draftId || to.query.draftId === savedDraft.value?.draftId) return true;
  return confirmLeave();
});
onBeforeUnmount(() => {
  loadRevision += 1;
  photoRevision += 1;
  previewPhoto();
  window.removeEventListener('beforeunload', beforeUnload);
});
</script>

<style scoped>
.repair-submission-form .repair-section {
  padding-block: 12px;
}

.repair-submission-form h2 {
  margin-bottom: 8px;
}

.repair-submission-form :deep(.el-form-item) {
  margin-bottom: 10px;
}

.repair-submission-form :deep(.el-form-item:last-child) {
  margin-bottom: 0;
}

.repair-submission-form :deep(.el-form-item__error) {
  position: static;
  width: 100%;
}

.form-columns {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 20px;
}

.full-control {
  width: 100%;
}

.optional-label {
  margin-left: 6px;
  font-size: 13px;
  font-weight: normal;
  color: var(--el-text-color-secondary);
}

.upload-placeholder {
  width: 100%;
  height: 64px;
  justify-content: flex-start;
  background: var(--el-fill-color-lighter);
  text-align: left;
}

.upload-placeholder .el-icon {
  margin-right: 8px;
}

.photo-row,
.form-footer {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.photo-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.photo-actions .el-button + .el-button,
.feedback-actions .el-button + .el-button {
  margin-left: 0;
}

.photo-file {
  min-width: 0;
  display: flex;
  align-items: center;
  gap: 12px;
}

.photo-row {
  min-height: 64px;
  padding: 8px 12px;
  flex-wrap: wrap;
  border: 1px solid var(--el-border-color-lighter);
  border-radius: 8px;
  background: var(--el-fill-color-lighter);
}

.photo-icon {
  flex: 0 0 auto;
  width: 36px;
  height: 36px;
  border-radius: 8px;
  font-size: 18px;
  color: var(--el-color-primary-dark-2);
  background: var(--el-color-primary-light-9);
}

.photo-copy {
  display: grid;
  gap: 5px;
  text-align: left;
  overflow-wrap: anywhere;
}

.upload-placeholder strong { color: var(--el-color-primary-dark-2); }

.photo-copy small { color: var(--el-text-color-secondary); }

.draft-saved { color: var(--el-color-success-dark-2); }

.repair-form-feedback {
  display: grid;
  gap: 8px;
  justify-items: start;
}

.repair-form-feedback .repair-alert { width: 100%; }

.repair-submission-form .repair-section > .repair-form-feedback {
  margin-top: 8px;
}

.feedback-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 12px;
}

.form-feedback {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  color: var(--el-color-warning-dark-2);
}

.submission-success {
  display: grid;
  justify-items: center;
  padding: 28px 24px 52px;
}

.success-icon {
  width: 44px;
  height: 44px;
  margin-bottom: 12px;
  border-radius: 50%;
  color: var(--el-color-success-dark-2);
  background: var(--el-color-success-light-9);
  font-size: 23px;
}

.success-order {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  margin-bottom: 24px;
  color: var(--el-text-color-regular);
}

.success-order strong { font-weight: 500; }

#submission-result { font-size: 22px; }

@media (min-width: 993px) {
  .repair-submission-form {
    padding-inline: 23px;
  }

  .repair-submission-form .repair-section {
    padding-inline: 0;
  }

  .repair-submission-form > .repair-section:first-child { padding-block: 14px 7px; }

  .repair-submission-form > .photo-section { padding-bottom: 20px; }

  .repair-submission-form :deep(.el-form-item__label) {
    margin-bottom: 4px;
  }

  .repair-submission-form :deep(.el-textarea__inner) {
    min-height: 90px !important;
  }

  .repair-submission-form .form-footer {
    margin-inline: -23px;
    padding: 6px 23px;
  }
}
</style>

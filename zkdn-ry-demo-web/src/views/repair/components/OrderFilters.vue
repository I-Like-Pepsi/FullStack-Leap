<template>
  <form class="order-filters" :class="{ 'order-filters-operator': operator }" role="search" aria-label="工单查询" @submit.prevent="apply">
    <div v-if="operator" class="order-filter-field">
      <label :for="statusId">当前状态</label>
      <el-select :id="statusId" v-model="status" class="order-filter-select" popper-class="repair-filter-popper" :show-arrow="false">
        <el-option label="全部" value="all" />
        <el-option v-for="(label, value) in statusLabels" :key="value" :label="label" :value="value" />
      </el-select>
    </div>
    <div v-if="operator" class="order-filter-field">
      <label :for="nameId">报修人</label>
      <el-input :id="nameId" v-model="reporterName" class="order-filter-name" placeholder="请输入姓名" maxlength="30" />
    </div>
    <div v-else class="order-filter-field">
      <label :for="deviceId">设备类型</label>
      <el-select :id="deviceId" v-model="deviceType" class="order-filter-select" popper-class="repair-filter-popper" :show-arrow="false">
        <el-option label="全部" value="all" />
        <el-option v-for="(label, value) in deviceLabels" :key="value" :label="label" :value="value" />
      </el-select>
    </div>
    <div class="order-filter-field" role="group" :aria-labelledby="dateLabelId">
      <span :id="dateLabelId">提交时间</span>
      <el-date-picker
        v-model="dates"
        class="order-filter-date"
        type="daterange"
        value-format="YYYY-MM-DD"
        format="YYYY-MM-DD"
        start-placeholder="开始日期"
        end-placeholder="结束日期"
        range-separator="至"
        aria-label="提交日期范围（北京时间）"
        :editable="false"
      />
    </div>
    <div v-if="!operator" class="order-filter-field">
      <label :for="statusId">当前状态</label>
      <el-select :id="statusId" v-model="status" class="order-filter-select" popper-class="repair-filter-popper" :show-arrow="false">
        <el-option label="全部" value="all" />
        <el-option v-for="(label, value) in statusLabels" :key="value" :label="label" :value="value" />
      </el-select>
    </div>

    <div class="order-filter-actions">
      <el-button type="primary" native-type="submit">查询</el-button>
      <el-button @click="clear">清除条件</el-button>
      <el-button :icon="Refresh" :loading="loading" @click="emit('refresh')">刷新列表</el-button>
    </div>
  </form>
</template>

<script setup lang="ts">
import { Refresh } from '@element-plus/icons-vue';
import { ref, useId, watch } from 'vue';
import type { DeviceType, OrderListFilters, RepairStatus } from '@/api/repair/types';
import { deviceLabels, statusLabels } from '../display';

const props = defineProps<{ filters: OrderListFilters; operator?: boolean; loading?: boolean }>();
const emit = defineEmits<{ apply: [filters: OrderListFilters]; clear: []; refresh: [] }>();
const id = useId();
const deviceId = id + '-device';
const statusId = id + '-status';
const nameId = id + '-reporter';
const dateLabelId = id + '-dates';
const deviceType = ref<DeviceType | 'all'>('all');
const status = ref<RepairStatus | 'all'>('all');
const reporterName = ref('');
const dates = ref<[string, string] | null>(null);

watch([
  () => props.filters.deviceType,
  () => props.filters.status,
  () => props.filters.reporterName,
  () => props.filters.submittedFrom,
  () => props.filters.submittedTo
], ([device, state, name, from, to]) => {
  deviceType.value = device ?? 'all';
  status.value = state ?? 'all';
  reporterName.value = name ?? '';
  dates.value = from && to ? [from, to] : null;
}, { immediate: true });

function apply() {
  const common = {
    status: status.value === 'all' ? undefined : status.value,
    submittedFrom: dates.value?.[0] || undefined,
    submittedTo: dates.value?.[1] || undefined
  };
  reporterName.value = reporterName.value.trim();
  emit('apply', props.operator
    ? { ...common, reporterName: reporterName.value || undefined }
    : { ...common, deviceType: deviceType.value === 'all' ? undefined : deviceType.value });
}

function clear() {
  deviceType.value = 'all';
  status.value = 'all';
  reporterName.value = '';
  dates.value = null;
  emit('clear');
}
</script>

<style scoped>
.order-filters,
.order-filter-field,
.order-filter-actions {
  display: flex;
  align-items: center;
}

.order-filters {
  flex-wrap: wrap;
  gap: 12px 18px;
  padding: 16px 20px;
}

.order-filter-field {
  gap: 8px;
  white-space: nowrap;
}

.order-filter-select,
.order-filter-name {
  width: 132px;
}

.order-filter-field :deep(.order-filter-date) {
  width: 224px;
}

.order-filter-actions {
  gap: 8px;
  margin-inline-start: auto;
}

.order-filter-actions :deep(.el-button + .el-button) {
  margin-inline-start: 0;
}

@media (min-width: 993px) {
  .order-filters {
    gap: 12px 18px;
    padding: 5px 18px 24px;
  }

  .order-filters-operator {
    padding: 16px 18px;
  }

  .order-filter-select { width: 148px; }
  .order-filter-name { width: 160px; }
  .order-filters-operator .order-filter-select { width: 210px; }
  .order-filter-field :deep(.order-filter-date) { width: 284px; }
  .order-filters-operator .order-filter-field :deep(.order-filter-date) { width: 208px; }
}
</style>
